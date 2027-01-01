package com.mark.nas.service.impl;

import com.mark.nas.enums.Resolution;
import com.mark.nas.service.SrtToAssService;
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

/**
 * SRT 字幕转 ASS 字幕服务实现。
 * <p>按分辨率模板组装 ASS 头部，解析 SRT 时间轴与多行文本，并将中英双语合并为同一条 Dialogue。</p>
 */
@Slf4j
@Service
public class SrtToAssServiceImpl implements SrtToAssService {

    // 按常见中文与通用字符集顺序探测解码，优先保证 UTF-8，再回退 GB18030 / Big5
    private static final List<Charset> CANDIDATE_CHARSETS = List.of(
            StandardCharsets.UTF_8,
            Charset.forName("GB18030"),
            Charset.forName("Big5")
    );

    // 匹配 SRT 时间轴（支持 1~2 位时/分/秒、1~3 位毫秒及逗号/句点分隔，如 00:01:02,345 --> 00:01:05.678）
    private static final Pattern TIME_RE = Pattern.compile(
            "(\\d{1,2}):(\\d{1,2}):(\\d{1,2})[,.](\\d{1,3})\\s*-+>\\s*(\\d{1,2}):(\\d{1,2}):(\\d{1,2})[,.](\\d{1,3})"
    );
    private static final Pattern CJK_RE = Pattern.compile("[\\u3400-\\u9fff\\uf900-\\ufaff]");
    private static final Pattern HTML_TAG_RE = Pattern.compile("<[^>]+>");
    private static final Pattern ASS_TAG_RE = Pattern.compile("\\{[^}]*\\}");
    // 行首（或紧跟 {...} ASS 标签）的 "- " 视为对话短横线前缀，直接去掉
    private static final Pattern LEAD_DASH_RE = Pattern.compile("^((?:\\{[^}]*\\})*)\\s*-\\s+");
    // 行中非行首位置的 "- " 改为空格，避免粘连相邻词
    private static final Pattern MID_DASH_RE = Pattern.compile("(?<!^)-\\s+");
    // 中英常见标点集合（保留省略号 … 与连续句点 ...），用于在中文行开启标点清洗时替换为空格
    private static final Pattern ZH_PUNCT_RE = Pattern.compile(
            "(?!\\.{2,})[，。！？；：、‘’“”（）【】《》〈〉「」『』〔〕—–−～·,.!?;:'\"()\\[\\]<>~\\\\/@#$%^&*_=+|]+"
    );
    private static final Pattern MULTI_SPACE_RE = Pattern.compile("[ \\t]{2,}");

    // 缓存已加载并规范化换行的 ASS 模板头部，避免每次转换重复读取类路径资源
    private final Map<Resolution, String> headerCache = new ConcurrentHashMap<>();

    public static void main(String[] args) throws IOException {
        Path srtPath = Path.of("/Users/zhanghanqing/Downloads/Ballerina (2025) WEBDL-2160p.zh.srt");
        String fileName = srtPath.getFileName().toString();

        int dot = fileName.lastIndexOf('.');
        String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
        Path assPath = srtPath.getParent() != null
                ? srtPath.getParent().resolve(baseName + ".ass")
                : Path.of(baseName + ".ass");

        new SrtToAssServiceImpl().convert(srtPath, assPath, fileName);
    }

    @Override
    public void convert(Path srtPath, Path assPath) throws IOException {
        convert(srtPath, assPath, Resolution.P1080);
    }

    @Override
    public void convert(Path srtPath, Path assPath, Resolution resolution) throws IOException {
        if (!Files.isRegularFile(srtPath)) {
            throw new IOException("SRT 文件不存在: " + srtPath);
        }
        String assText = convertToAssContent(Files.readAllBytes(srtPath), resolution);
        // 若目标父目录尚未创建（如嵌套输出路径），先补齐目录
        if (assPath.getParent() != null) {
            Files.createDirectories(assPath.getParent());
        }
        Files.writeString(assPath, assText, StandardCharsets.UTF_8);
        log.info("字幕已转换成功: {}",assPath.getFileName());
    }

    @Override
    public void convert(Path srtPath, Path assPath, int videoHeight) throws IOException {
        convert(srtPath, assPath, Resolution.fromHeight(videoHeight));
    }

    @Override
    public void convert(Path srtPath, Path assPath, String hint) throws IOException {
        convert(srtPath, assPath, Resolution.fromHint(hint));
    }

    @Override
    public String convertToAssContent(byte[] srtBytes, Resolution resolution) throws IOException {
        Resolution target = resolution == null ? Resolution.P1080 : resolution;
        // 统一换行符为 \n，便于按空行切分字幕块与逐行处理
        String text = decodeSrt(srtBytes).replace("\r\n", "\n").replace("\r", "\n");

        List<String> dialogues = new ArrayList<>();
        for (String block : text.split("\\n\\s*\\n")) {
            String dialogue = parseBlock(block);
            if (dialogue != null) {
                dialogues.add(dialogue);
            }
        }

        String header = loadHeader(target);
        String body = String.join("\n", dialogues);
        // 写入 UTF-8 BOM 与规范化后的 ASS 头部，再拼接有效 Dialogue 行
        return "\uFEFF" + header + (body.isEmpty() ? "" : body + "\n");
    }

    @Override
    public String convertToAssContent(byte[] srtBytes, int videoHeight) throws IOException {
        return convertToAssContent(srtBytes, Resolution.fromHeight(videoHeight));
    }

    @Override
    public String convertToAssContent(byte[] srtBytes, String hint) throws IOException {
        return convertToAssContent(srtBytes, Resolution.fromHint(hint));
    }

    /**
     * 解析单个 SRT 字幕块并生成对应的 ASS Dialogue 行；无效或无有效文本的块返回 null。
     */
    private String parseBlock(String block) {
        List<String> lines = nonBlankLines(block);
        if (lines.size() < 2) {
            return null;
        }

        Matcher timeMatcher = findTimeMatcher(lines);
        if (timeMatcher == null) {
            return null;
        }

        String start = toAssTime(
                timeMatcher.group(1), timeMatcher.group(2), timeMatcher.group(3), timeMatcher.group(4)
        );
        String end = toAssTime(
                timeMatcher.group(5), timeMatcher.group(6), timeMatcher.group(7), timeMatcher.group(8)
        );

        // 将字幕正文按主语言归类，后续再合并为同一条 ASS 事件
        List<String> zhLines = new ArrayList<>();
        List<String> enLines = new ArrayList<>();
        List<String> otherLines = new ArrayList<>();

        int startIdx = findTimeLineIndex(lines) + 1;
        for (int i = startIdx; i < lines.size(); i++) {
            String raw = lines.get(i);
            String lang = detectLang(raw);
            // 仅对中文行清洗标点（保留 …），英文行保留原有标点与格式
            String cleaned = cleanLine(raw, "zh".equals(lang));
            if (cleaned.isEmpty() || ("other".equals(lang) && isOnlyPunctuation(cleaned))) {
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

        // 双语同时存在时默认走 Default 样式，英文部分通过 {\rEng} 切回 Eng 样式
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

        return "Dialogue: 0," + start + "," + end + "," + style + ",,0,0,0,," + payload;
    }

    /**
     * 过滤掉字幕块中的空白行。
     */
    private List<String> nonBlankLines(String block) {
        List<String> result = new ArrayList<>();
        for (String line : block.split("\n")) {
            if (!line.isBlank()) {
                result.add(line);
            }
        }
        return result;
    }

    /**
     * 在块的前三行内查找时间轴所在行索引（兼容部分块省略序号或前置空行的情况）。
     */
    private int findTimeLineIndex(List<String> lines) {
        int limit = Math.min(lines.size(), 3);
        for (int i = 0; i < limit; i++) {
            if (TIME_RE.matcher(lines.get(i)).find()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 获取时间轴正则匹配器，未匹配到则返回 null。
     */
    private Matcher findTimeMatcher(List<String> lines) {
        int idx = findTimeLineIndex(lines);
        if (idx < 0) {
            return null;
        }
        Matcher matcher = TIME_RE.matcher(lines.get(idx));
        return matcher.find() ? matcher : null;
    }

    /**
     * 将 SRT 时间戳转换为 ASS 的 {@code H:MM:SS.cs}（厘秒）格式，并正确处理四舍五入进位。
     */
    private String toAssTime(String h, String m, String s, String ms) {
        // 不足 3 位的毫秒右侧补 0，超过 3 位截断前 3 位
        int ms3 = Integer.parseInt((ms + "000").substring(0, 3));
        // 先折算为总厘秒并四舍五入，再统一拆分，避免 995ms 进位溢出到 100 厘秒
        long totalCs = (Long.parseLong(h) * 3600L + Long.parseLong(m) * 60L + Long.parseLong(s)) * 100L
                + Math.round(ms3 / 10.0f);

        long cs = totalCs % 100L;
        long totalSec = totalCs / 100L;
        long sec = totalSec % 60L;
        long totalMin = totalSec / 60L;
        long min = totalMin % 60L;
        long hour = totalMin / 60L;

        return String.format(Locale.ROOT, "%d:%02d:%02d.%02d", hour, min, sec, cs);
    }

    /**
     * 清洗单行字幕文本：剔除控制字符、转换 HTML 样式标签、处理短横线，并按需清洗中文标点（保留 …）。
     */
    private String cleanLine(String line, boolean cleanZhPunct) {
        String s = stripControlChars(line).trim();
        s = convertHtmlFormattingTags(s);
        s = LEAD_DASH_RE.matcher(s).replaceAll("$1");
        s = MID_DASH_RE.matcher(s).replaceAll(" ");

        if (cleanZhPunct) {
            s = MULTI_SPACE_RE.matcher(ZH_PUNCT_RE.matcher(s).replaceAll(" ")).replaceAll(" ");
            // 清理因标点替换留下的多余空格，但保留紧挨省略号的排版（如 "呃 ……" -> "呃……"）
            s = s.replaceAll("\\s+(?=…)", "");
        }
        return s.trim();
    }

    /**
     * 将 SRT 中常见的 {@code <b>/<i>/<u>} 标签转为 ASS 覆盖标签，并移除其余 HTML 标签。
     */
    private String convertHtmlFormattingTags(String s) {
        String out = s
                .replaceAll("(?i)<\\s*b\\s*>", Matcher.quoteReplacement("{\\b1}"))
                .replaceAll("(?i)<\\s*/\\s*b\\s*>", Matcher.quoteReplacement("{\\b0}"))
                .replaceAll("(?i)<\\s*i\\s*>", Matcher.quoteReplacement("{\\i1}"))
                .replaceAll("(?i)<\\s*/\\s*i\\s*>", Matcher.quoteReplacement("{\\i0}"))
                .replaceAll("(?i)<\\s*u\\s*>", Matcher.quoteReplacement("{\\u1}"))
                .replaceAll("(?i)<\\s*/\\s*u\\s*>", Matcher.quoteReplacement("{\\u0}"));
        return HTML_TAG_RE.matcher(out).replaceAll("");
    }

    /**
     * 只要包含 CJK 字符就优先判为中文（"zh"），避免中英混排/缩写导致整条误切为 Eng。
     */
    private String detectLang(String line) {
        String plain = ASS_TAG_RE.matcher(HTML_TAG_RE.matcher(line).replaceAll("")).replaceAll("").trim();
        if (plain.isEmpty()) {
            return "empty";
        }
        if (CJK_RE.matcher(plain).find()) {
            return "zh";
        }
        if (plain.chars().anyMatch(Character::isLetter)) {
            return "en";
        }
        return "other";
    }

    private boolean isOnlyPunctuation(String s) {
        String stripped = ZH_PUNCT_RE.matcher(s).replaceAll("").replace("…", "").trim();
        return stripped.isEmpty();
    }

    /**
     * 智能探测 SRT 字节流编码：优先识别 UTF-8 / UTF-16 BOM 与无 BOM 的 UTF-16，
     * 再使用严格解码器依次尝试 UTF-8、GB18030、Big5。
     */
    private String decodeSrt(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }

        // 1. 优先识别 BOM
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

        // 2. 无 BOM 时检查是否包含大量 0x00（常见于无 BOM 的 UTF-16LE / UTF-16BE）
        if (looksLikeUtf16Le(bytes)) {
            return new String(bytes, StandardCharsets.UTF_16LE).replace("\uFEFF", "");
        }
        if (looksLikeUtf16Be(bytes)) {
            return new String(bytes, StandardCharsets.UTF_16BE).replace("\uFEFF", "");
        }

        // 3. 使用严格解码器按顺序尝试（遇到非法字节直接抛异常进入下一个编码）
        for (Charset cs : CANDIDATE_CHARSETS) {
            try {
                CharsetDecoder decoder = cs.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
                return decoder.decode(ByteBuffer.wrap(bytes)).toString().replace("\uFEFF", "");
            } catch (Exception ignored) {
                // 尝试下一种候选字符集
            }
        }

        // 4. 最终兜底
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

    /**
     * 加载指定分辨率的 ASS 模板文件，统一换行符并确保末尾保留单个换行，便于紧接事件列表。
     */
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

    /**
     * 移除 ASCII 控制字符与 C1 控制区字符（保留制表符 {@code \t}）。
     */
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
}