package com.mark.nas.service.impl;

import com.mark.nas.enums.Resolution;
import com.mark.nas.service.AssFormatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class AssFormatServiceImpl implements AssFormatService {

    private static final List<Charset> CANDIDATE_CHARSETS = List.of(
            StandardCharsets.UTF_8,
            Charset.forName("GB18030"),
            Charset.forName("Big5")
    );

    // ASS 时间轴：0:01:22.54（兼容 3 位小数）
    private static final Pattern ASS_TIME_RE = Pattern.compile(
            "(\\d{1,2}):(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})"
    );
    private static final Pattern CJK_RE = Pattern.compile("[\\u3400-\\u9fff\\uf900-\\ufaff]");
    private static final Pattern ENG_RE = Pattern.compile("[A-Za-z]");
    private static final Pattern HTML_ITALIC_OPEN_RE = Pattern.compile("(?i)<i\\b[^>]*>");
    private static final Pattern HTML_ITALIC_CLOSE_RE = Pattern.compile("(?i)</i\\s*>");
    private static final Pattern HTML_TAG_RE = Pattern.compile("<[^>]+>");
    private static final Pattern ASS_TAG_RE = Pattern.compile("\\{[^}]*\\}");
    // 定位/位移类特效（常见于制作组顶部水印或屏幕注释字）
    private static final Pattern POS_EFFECT_RE = Pattern.compile("\\\\(?:pos|move|org|clip|iclip)\\s*\\(");
    // 仅保留基础加粗/斜体/下划线，其余字体、字号、颜色覆盖指令一律剥离
    private static final Pattern KEEP_ASS_CMD_RE = Pattern.compile("\\\\(?:b[01]|i[01]|u[01])(?![A-Za-z0-9])");

    private static final Pattern LEAD_DASH_RE = Pattern.compile("^((?:\\{[^}]*\\})*)\\s*-\\s+");
    private static final Pattern MID_DASH_RE = Pattern.compile("(?<!^)-\\s+");
    private static final Pattern ZH_PUNCT_RE = Pattern.compile(
            "[，。！？；：、‘’“”（）【】《》〈〉「」『』〔〕—–−…～·,.!?;:'\"()\\[\\]<>~\\\\/@#$%^&*_=+|]+"
    );
    private static final Pattern MULTI_SPACE_RE = Pattern.compile("[ \\t]{2,}");

    private final Map<Resolution, String> headerCache = new ConcurrentHashMap<>();

    /**
     * - 单条 ASS 事件的中间表示。
     */
    private record AssEvent(long startCs, long endCs, List<String> lines) {
    }

    @Override
    public void format(Path sourceAssPath, Path targetAssPath) throws IOException {
        format(sourceAssPath, targetAssPath, Resolution.P1080);
    }

    @Override
    public void format(Path sourceAssPath, Path targetAssPath, Resolution resolution) throws IOException {
        if (!Files.isRegularFile(sourceAssPath)) {
            throw new IOException("ASS 文件不存在: " + sourceAssPath);
        }
        String formatted = formatAssContent(Files.readAllBytes(sourceAssPath), resolution);
        if (targetAssPath.getParent() != null) {
            Files.createDirectories(targetAssPath.getParent());
        }
        Files.writeString(targetAssPath, formatted, StandardCharsets.UTF_8);
        log.info("字幕格式化成功: {}", targetAssPath.getFileName());
    }

    @Override
    public void format(Path sourceAssPath, Path targetAssPath, int videoHeight) throws IOException {
        format(sourceAssPath, targetAssPath, Resolution.fromHeight(videoHeight));
    }

    @Override
    public void format(Path sourceAssPath, Path targetAssPath, String hint) throws IOException {
        format(sourceAssPath, targetAssPath, Resolution.fromHint(hint));
    }

    @Override
    public String formatAssContent(byte[] assBytes, Resolution resolution) throws IOException {
        Resolution target = resolution == null ? Resolution.P1080 : resolution;
        String text = decodeSubtitle(assBytes).replace("\r\n", "\n").replace("\r", "\n");

        // 1. 提取 [Events] 下的所有有效 Dialogue
        List<AssEvent> rawEvents = parseAssEvents(text);
        // 2. 合并同时间轴相邻事件（兼容中英文分两条 Dialogue 写的双语 ASS）
        List<AssEvent> mergedEvents = mergeSameTimeEvents(rawEvents);

        // 3. 按统一模板样式重新组装 Dialogue 行
        List<String> dialogues = new ArrayList<>(mergedEvents.size());
        for (AssEvent event : mergedEvents) {
            String line = buildDialogueLine(event);
            if (line != null) {
                dialogues.add(line);
            }
        }

        String header = loadHeader(target);
        String body = String.join("\n", dialogues);
        return "\uFEFF" + header + (body.isEmpty() ? "" : body + "\n");
    }

    @Override
    public String formatAssContent(byte[] assBytes, int videoHeight) throws IOException {
        return formatAssContent(assBytes, Resolution.fromHeight(videoHeight));
    }

    @Override
    public String formatAssContent(byte[] assBytes, String hint) throws IOException {
        return formatAssContent(assBytes, Resolution.fromHint(hint));
    }

    /**
     * - 解析 [Events] 段落，按 Format 列定义提取起止时间与文本。
     */
    private List<AssEvent> parseAssEvents(String text) {
        List<AssEvent> events = new ArrayList<>();
        boolean inEvents = false;

        int colCount = 10;
        int startIdx = 1;
        int endIdx = 2;
        int styleIdx = 3;
        int effectIdx = 8;
        int textIdx = 9;

        for (String rawLine : text.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith(";")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                inEvents = "[Events]".equalsIgnoreCase(line);
                continue;
            }
            if (!inEvents) {
                continue;
            }

            if (line.regionMatches(true, 0, "Format:", 0, 7)) {
                String[] cols = line.substring(7).split(",");
                colCount = cols.length;
                for (int i = 0; i < cols.length; i++) {
                    switch (cols[i].trim().toLowerCase(Locale.ROOT)) {
                        case "start" -> startIdx = i;
                        case "end" -> endIdx = i;
                        case "style" -> styleIdx = i;
                        case "effect" -> effectIdx = i;
                        case "text" -> textIdx = i;
                        default -> {
                        }
                    }
                }
                continue;
            }

            if (!line.regionMatches(true, 0, "Dialogue:", 0, 9)) {
                continue;
            }

            String payload = line.substring(9).trim();
            String[] parts = payload.split(",", colCount);
            if (parts.length <= Math.max(Math.max(startIdx, endIdx), textIdx)) {
                continue;
            }

            String effect = effectIdx < parts.length ? parts[effectIdx].trim() : "";
            String styleName = styleIdx < parts.length ? parts[styleIdx].trim() : "";
            String rawText = parts[textIdx];

            // 仅过滤卡拉OK/滚动特效、指定水印样式及带定位坐标(\pos/\move)的屏幕字，放行老式 SSA 的 "!Effect" 占位符
            if (isIgnoredEffect(effect) || isIgnoredStyle(styleName) || POS_EFFECT_RE.matcher(rawText).find()) {
                continue;
            }

            long startCs = parseAssTimeToCs(parts[startIdx].trim());
            long endCs = parseAssTimeToCs(parts[endIdx].trim());
            if (startCs < 0 || endCs <= startCs) {
                continue;
            }

            List<String> subLines = new ArrayList<>();
            for (String seg : rawText.split("\\\\[Nn]")) {
                String sanitized = sanitizeAssInlineTags(seg);
                if (!sanitized.isBlank()) {
                    subLines.add(sanitized);
                }
            }
            if (!subLines.isEmpty()) {
                events.add(new AssEvent(startCs, endCs, subLines));
            }
        }
        return events;
    }

    private boolean isIgnoredStyle(String style) {
        if (style.isEmpty()) {
            return false;
        }
        String lower = style.toLowerCase(Locale.ROOT);
        return lower.contains("staff")
                || lower.contains("logo")
                || lower.contains("watermark")
                || lower.equals("op")
                || lower.equals("ed");
    }


    private boolean isIgnoredEffect(String effect) {
        if (effect.isEmpty() || "!effect".equalsIgnoreCase(effect)) {
            return false;
        }
        String lower = effect.toLowerCase(Locale.ROOT);
        return lower.contains("karaoke") || lower.contains("scroll") || lower.contains("banner");
    }

    /**
     * - 剥离原 ASS 的字体、字号、颜色、坐标覆盖标签，仅保留 \b1/\b0/\i1/\i0/u1/u0。
     */
    private String sanitizeAssInlineTags(String text) {
        Matcher m = ASS_TAG_RE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Matcher cmdMatcher = KEEP_ASS_CMD_RE.matcher(m.group());
            StringBuilder kept = new StringBuilder();
            while (cmdMatcher.find()) {
                kept.append(cmdMatcher.group());
            }
            String replacement = kept.isEmpty() ? "" : "{" + kept + "}";
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * - 合并起止时间一致（误差 <= 2 厘秒）的相邻事件。
     */
    private List<AssEvent> mergeSameTimeEvents(List<AssEvent> events) {
        if (events.size() <= 1) {
            return events;
        }
        List<AssEvent> merged = new ArrayList<>(events.size());
        AssEvent current = events.get(0);

        for (int i = 1; i < events.size(); i++) {
            AssEvent next = events.get(i);
            if (Math.abs(current.startCs - next.startCs) <= 2 && Math.abs(current.endCs - next.endCs) <= 2) {
                List<String> combined = new ArrayList<>(current.lines.size() + next.lines.size());
                combined.addAll(current.lines);
                combined.addAll(next.lines);
                current = new AssEvent(current.startCs, current.endCs, combined);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private String buildDialogueLine(AssEvent event) {
        List<String> zhLines = new ArrayList<>();
        List<String> enLines = new ArrayList<>();
        List<String> otherLines = new ArrayList<>();

        for (String raw : event.lines) {
            String lang = detectLang(raw);
            String cleaned = cleanLine(raw, "zh".equals(lang));
            if (cleaned.isEmpty()) {
                continue;
            }
            if ("zh".equals(lang)) {
                zhLines.add(cleaned);
            } else if ("en".equals(lang)) {
                enLines.add(cleaned);
            } else {
                otherLines.add(cleaned);
            }
        }

        if (zhLines.isEmpty() && enLines.isEmpty() && otherLines.isEmpty()) {
            return null;
        }

        String zh = String.join("\\N", zhLines);
        String en = String.join("\\N", enLines);
        String other = String.join("\\N", otherLines);

        String style;
        String payload;
        if (!zh.isEmpty() && !en.isEmpty()) {
            style = "Default";
            payload = zh + "\\N{\\rEng}" + en;
        } else if (!zh.isEmpty()) {
            style = "Default";
            payload = zh;
        } else if (!en.isEmpty()) {
            style = "Eng";
            payload = en;
        } else {
            style = "Default";
            payload = other;
        }

        return "Dialogue: 0," + formatAssTime(event.startCs) + "," + formatAssTime(event.endCs)
                + "," + style + ",,0,0,0,," + payload;
    }

    private long parseAssTimeToCs(String timeStr) {
        Matcher m = ASS_TIME_RE.matcher(timeStr);
        if (!m.find()) {
            return -1;
        }
        String frac = m.group(4);
        long cs = frac.length() >= 3
                ? Math.round(Integer.parseInt(frac.substring(0, 3)) / 10.0f)
                : Integer.parseInt((frac + "00").substring(0, 2));

        return (Long.parseLong(m.group(1)) * 3600L
                + Long.parseLong(m.group(2)) * 60L
                + Long.parseLong(m.group(3))) * 100L + cs;
    }

    private String formatAssTime(long totalCs) {
        long cs = totalCs % 100L;
        long totalSec = totalCs / 100L;
        long sec = totalSec % 60L;
        long totalMin = totalSec / 60L;
        long min = totalMin % 60L;
        long hour = totalMin / 60L;
        return String.format(Locale.ROOT, "%d:%02d:%02d.%02d", hour, min, sec, cs);
    }

    private String cleanLine(String line, boolean cleanZhPunct) {
        String s = stripControlChars(line).trim();
        s = HTML_ITALIC_OPEN_RE.matcher(s).replaceAll("{\\\\i1}");
        s = HTML_ITALIC_CLOSE_RE.matcher(s).replaceAll("{\\\\i0}");
        s = HTML_TAG_RE.matcher(s).replaceAll("");
        s = LEAD_DASH_RE.matcher(s).replaceAll("$1");
        s = MID_DASH_RE.matcher(s).replaceAll(" ");

        if (cleanZhPunct) {
            s = MULTI_SPACE_RE.matcher(ZH_PUNCT_RE.matcher(s).replaceAll(" ")).replaceAll(" ");
        }
        return s.trim();
    }

    private String detectLang(String line) {
        String plain = ASS_TAG_RE.matcher(HTML_TAG_RE.matcher(line).replaceAll("")).replaceAll("").trim();
        if (plain.isEmpty()) {
            return "empty";
        }
        int cjk = count(CJK_RE, plain);
        int eng = count(ENG_RE, plain);
        if (cjk > 0 && cjk >= eng) {
            return "zh";
        }
        if (eng > 0 && eng > cjk) {
            return "en";
        }
        return "other";
    }

    private String decodeSubtitle(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            if (b0 == 0xFF && b1 == 0xFE) {
                return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
            }
        }
        if (looksLikeUtf16Le(bytes)) {
            return new String(bytes, StandardCharsets.UTF_16LE).replace("\uFEFF", "");
        }
        if (looksLikeUtf16Be(bytes)) {
            return new String(bytes, StandardCharsets.UTF_16BE).replace("\uFEFF", "");
        }

        for (Charset cs : CANDIDATE_CHARSETS) {
            try {
                CharsetDecoder decoder = cs.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
                return decoder.decode(ByteBuffer.wrap(bytes)).toString().replace("\uFEFF", "");
            } catch (Exception ignored) {
            }
        }
        return new String(bytes, StandardCharsets.UTF_8).replace("\uFEFF", "");
    }

    private boolean looksLikeUtf16Le(byte[] bytes) {
        int sampleLen = Math.min(bytes.length, 200);
        int oddZeros = 0;
        for (int i = 1; i < sampleLen; i += 2) {
            if (bytes[i] == 0) {
                oddZeros++;
            }
        }
        return sampleLen >= 4 && oddZeros >= sampleLen / 4;
    }

    private boolean looksLikeUtf16Be(byte[] bytes) {
        int sampleLen = Math.min(bytes.length, 200);
        int evenZeros = 0;
        for (int i = 0; i < sampleLen; i += 2) {
            if (bytes[i] == 0) {
                evenZeros++;
            }
        }
        return sampleLen >= 4 && evenZeros >= sampleLen / 4;
    }

    private String loadHeader(Resolution resolution) throws IOException {
        String cached = headerCache.get(resolution);
        if (cached != null) {
            return cached;
        }
        try (InputStream in = getClass().getResourceAsStream(resolution.templatePath())) {
            if (in == null) {
                throw new IOException("缺少模板文件: " + resolution.templatePath());
            }
            String normalized = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("\uFEFF", "")
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .replaceAll("\\n+$", "\n");
            headerCache.put(resolution, normalized);
            return normalized;
        }
    }

    private String stripControlChars(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\t' || (c >= 0x20 && !(c >= 0x7F && c <= 0x9F))) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private int count(Pattern p, String s) {
        Matcher m = p.matcher(s);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

}