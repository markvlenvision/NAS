package com.mark.nas.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpResponse;
import com.mark.nas.common.SubtitleSourceWeights;
import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.Zimuku.DownloadPayload;
import com.mark.nas.entity.Zimuku.SubtitleItem;
import com.mark.nas.entity.response.VideoInfo;
import com.mark.nas.enums.ChallengeType;
import com.mark.nas.service.BaiduOcrService;
import com.mark.nas.service.CookiePoolService;
import com.mark.nas.service.TemplateCaptchaOcrService;
import com.mark.nas.service.ZimukuService;
import com.mark.nas.util.FileUtils;
import com.mark.nas.util.HttpClientUtil;
import com.mark.nas.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 字幕库服务实现。
 * 候选域名轮询与会话复用、搜索节流、验证码自动识别闭环、搜索结果与 #subtb 表格解析。
 * Cookie 持久化与状态管理委托 {@link CookiePoolService}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ZimukuServiceImpl implements ZimukuService {

    private static final String BMP_BASE64_PREFIX = "data:image/bmp;base64,";
    private static final List<String> BASE_URLS = List.of("https://zimuku.org/", "https://srtku.com/");

    private static final int TIMEOUT_MS = 20_000;
    private static final int MAX_CAPTCHA_RETRIES = 3;
    private static final int MAX_REDIRECTS = 5;
    private static final int FILE_MIN_SIZE = 1024;
    private static final int MAX_DOWNLOAD_CANDIDATES = 6;
    private static final long MIN_SEARCH_INTERVAL_MS = 3_000L;
    private static final long JITTER_MS = 2_500L;

    /**
     * 云锁验证码 security_verify_data 兜底默认值：hex("3840,2160")，即 4K 分辨率。
     */
    private static final String DEFAULT_VERIFY_DATA = "333834302c32313630";

    private static final Pattern QUALITY_SCORE_PATTERN = Pattern.compile("\\d+");
    private static final Pattern DOWNLOAD_PATTERN = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*(亿|万|k|m)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern MD_CN_PATTERN = Pattern.compile("(\\d{1,2})月(\\d{1,2})日");
    private static final Pattern YY_MD_PATTERN = Pattern.compile("(\\d{2})[/-](\\d{1,2})[/-](\\d{1,2})");
    private static final Pattern YYYY_MD_PATTERN = Pattern.compile("(\\d{4})[/-](\\d{1,2})[/-](\\d{1,2})");
    private static final Pattern SECURITY_VERIFY_PATTERN = Pattern.compile("security_verify_data=([0-9a-fA-F]+)");
    private static final Pattern FILENAME_UTF8_PATTERN = Pattern.compile("filename\\*=UTF-8''([^;]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FILENAME_PLAIN_PATTERN = Pattern.compile("filename=[\"']?([^\"';]+)[\"']?", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Pattern URL_ENCODED_PATTERN = Pattern.compile("%[0-9A-Fa-f]{2}");
    /**
     * 最近一次请求成功的站点，优先复用。
     */
    private static volatile String activeBaseUrl = BASE_URLS.getFirst();

    /**
     * 下载文件所需的 Referer（下载列表页 URL），仅在同一次 downloadSubtitles 调用内有效。
     */
    private volatile String lastReferer = "";

    private final CookiePoolService cookiePoolService;
    private final BaiduOcrService baiduOcrService;
    private final TemplateCaptchaOcrService captchaOcrService;
    /**
     * 搜索节流锁：每个 host 独立，串行化搜索间隔等待。
     */
    private final Map<String, ReentrantLock> paceLocks = new ConcurrentHashMap<>();
    /**
     * 验证码提交锁：每个 host 独立，避免并发 OCR + 提交互相干扰。
     */
    private final Map<String, ReentrantLock> captchaLocks = new ConcurrentHashMap<>();
    private final Map<String, Long> lastSearchAtByHost = new ConcurrentHashMap<>();


    // ==================== 对外入口 ====================

    @Override
    public Optional<Path> downloadSubtitles(String keyword, VideoInfo videoInfo, Path targetPath) {
        List<String> links = getDownloadHref(keyword);
        if (links == null || links.isEmpty()) {
            log.warn("字库字幕未匹配到: {} -> {}", videoInfo.getFolderName(), targetPath.getFileName());
            return Optional.empty();
        }

        Path savePath = videoInfo.getSavePath();
        FileUtil.mkdir(savePath.toFile());
        String fileName = targetPath.getFileName().toString().replace(videoInfo.getFileSuffix(), "");

        int limit = Math.min(links.size(), MAX_DOWNLOAD_CANDIDATES);
        for (int i = 0; i < limit; i++) {
            String fullUrl = HttpClientUtil.resolveUrl(activeBaseUrl, links.get(i));
            DownloadPayload payload = downloadSubtitleFile(activeBaseUrl, fullUrl, lastReferer);
            if (payload != null && payload.getData() != null && payload.getData().length > 0) {
                String ext = FileUtil.extName(payload.getFileName());
                String sourceName = resolveSourceFileName(payload, keyword);

                Path targetFile = savePath.resolve(fileName + ".zmk." + ext);
                FileUtil.writeBytes(payload.getData(), targetFile.toFile());

                Path path = targetFile;

                if (FileUtils.isArchiveExtension(ext)) {
                    try {
                        path = FileUtils.extractBestSubtitleFromArchive(targetFile, savePath, fileName, "zmk");
                        //return Optional.of(path);
                    } finally {
                        //删除压缩文件
                        FileUtil.del(targetFile.toFile());
                    }
                }

                log.info("字库字幕下载成功: {} -> {}  size={} bytes", videoInfo.getFolderName(), path.getFileName(), payload.getData().length);
                return Optional.of(path);
            }
        }
        log.warn("所有下载线路均未返回有效文件: keyword={}, tried={}", keyword, limit);
        return Optional.empty();
    }

    /**
     * 若文件名包含 %XX 形态则做一次 URL 解码。
     * '+' 按字面量处理（文件名场景里一般不是空格），避免被 URLDecoder 误转。
     * 解码失败（非法 % 序列）时原样返回。
     */
    private static String urlDecodeIfEncoded(String name) {
        if (StrUtil.isBlank(name) || !name.contains("%")) return name;
        if (!URL_ENCODED_PATTERN.matcher(name).find()) return name;
        try {
            return URLDecoder.decode(name.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return name;
        }
    }

    /**
     * 基于 Content-Disposition 解析出的源文件名，清洗后作为落盘名。
     * 优先使用源文件名（去掉可能携带的路径）；源名缺失或清洗后为空时，回退到 keyword + 魔数扩展名。
     */
    private static String resolveSourceFileName(DownloadPayload payload, String fallbackKeyword) {
        String raw = payload.getFileName();
        if (StrUtil.isBlank(raw)) {
            return fallbackKeyword + extractExtension(null, payload.getData());
        }
        // 1. 先解码（某些站点把中文名整个 URL 编码后塞进 Content-Disposition）
        String decoded = urlDecodeIfEncoded(raw);
        // 2. 再去掉可能的路径前缀
        String name = FileUtil.getName(decoded);
        // 3. 清洗非法字符 / 路径穿越
        name = sanitizeFileName(name);
        if (StrUtil.isBlank(name)) {
            return fallbackKeyword + extractExtension(raw, payload.getData());
        }
        // 4. 缺扩展名时按魔数补全
        if (name.lastIndexOf('.') < 0) {
            name = name + extractExtension(null, payload.getData());
        }
        return name;
    }

    /**
     * 清洗文件名：替换 Windows/Linux 非法字符、去前导点、消除 ".." 路径穿越。
     */
    private static String sanitizeFileName(String name) {
        if (StrUtil.isBlank(name)) return "";
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", "_");
        }
        return cleaned;
    }

    @Override
    public List<String> getDownloadHref(String keyword) {
        ensureSessionCookie(activeBaseUrl);

        String searchHtml = searchSubtitles(keyword);
        if (StrUtil.isBlank(searchHtml)) {
            log.debug("搜索无结果: {}", keyword);
            return List.of();
        }

        String movieLink = findMovieItemHref(Jsoup.parse(searchHtml));
        if (StrUtil.isBlank(movieLink)) {
            log.debug("没有匹配到影视条目: {}", keyword);
            return List.of();
        }

        String listHtml = requestHtml(movieLink, activeBaseUrl);
        if (StrUtil.isBlank(listHtml)) {
            log.debug("字幕列表页请求失败: {}", movieLink);
            return List.of();
        }

        List<SubtitleItem> items = parseSubTable(Jsoup.parse(listHtml));
        Optional<SubtitleItem> best = selectBestSubtitle(items);
        if (best.isEmpty()) {
            log.debug("没有选出最优字幕: {}", keyword);
            return List.of();
        }
        log.debug("最优字幕: {}", JsonUtil.toJson(best.get()));

        String detailHtml = requestHtml(best.get().getHref(), activeBaseUrl);
        if (StrUtil.isBlank(detailHtml)) {
            log.warn("详情页请求失败: {}", best.get().getHref());
            return List.of();
        }

        List<String> downLinks = parseSubDetail(Jsoup.parse(detailHtml, activeBaseUrl));

        return downLinks == null ? List.of() : downLinks;
    }

    @Override
    public String fetchHomeHtml() {
        String host = normalizeHost(activeBaseUrl);
        if (cookiePoolService.getCookieMap(host).isEmpty()) {
            return requestHtml("/", null);
        }
        return null;
    }

    @Override
    public String searchSubtitles(String keyword) {
        if (StrUtil.isBlank(keyword)) {
            return null;
        }

        String encodedQuery = URLEncoder.encode(keyword.trim(), StandardCharsets.UTF_8);

        for (String baseUrl : getOrderedBaseUrls()) {
            String host = normalizeHost(baseUrl);
            paceSearch(host);
            String searchPath = "/search?q=" + encodedQuery + (StrUtil.isNotBlank(host) ? "&chost=" + host : "");
            String searchUrl = HttpClientUtil.resolveUrl(baseUrl, searchPath);

            log.debug("发起字幕搜索：keyword={}, url={}", keyword, searchUrl);
            byte[] body = requestWithCaptcha(baseUrl, searchUrl, baseUrl);
            if (body != null && body.length > 0) {
                activeBaseUrl = baseUrl;
                return new String(body, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    // ==================== 下载 ====================

    /**
     * 手动跟随 301/302（兼容 //s.zimuku.org/...）、同步 Set-Cookie、
     * 命中验证码走根路径提交、按字节头与 Content-Disposition 验真。
     */
    private DownloadPayload downloadSubtitleFile(String baseUrl, String downloadUrl, String referer) {
        String currentUrl = HttpClientUtil.resolveUrl(baseUrl, downloadUrl);
        String currentHost = StrUtil.blankToDefault(normalizeHost(currentUrl), normalizeHost(baseUrl));
        Map<String, String> cookies = new LinkedHashMap<>(cookiePoolService.getCookieMap(currentHost));

        HttpResponse resp = null;
        try {
            resp = executeDownloadGet(currentUrl, referer, cookies);
            byte[] body = resp.bodyBytes();

            // 1. 手动跟随跳转
            for (int r = 0; r < MAX_REDIRECTS && isRedirect(resp.getStatus()); r++) {
                String location = resp.header("Location");
                if (StrUtil.isBlank(location)) break;

                String nextUrl = location.startsWith("//")
                        ? "https:" + location
                        : cn.hutool.core.util.URLUtil.completeUrl(currentUrl, location);
                log.debug("下载跳转 [{}]: {} -> {}", r + 1, currentUrl, nextUrl);

                resp.close();
                currentUrl = nextUrl;
                currentHost = StrUtil.blankToDefault(normalizeHost(currentUrl), currentHost);
                resp = executeDownloadGet(currentUrl, referer, cookies);
                body = resp.bodyBytes();
            }

            // 2. 命中验证码 → 根路径提交后重放
            if (isPage(body)) {
                String html = new String(body, StandardCharsets.UTF_8);
                if (detectChallenge(html) != ChallengeType.NONE) {
                    cookiePoolService.markNeedRefresh(currentHost);
                    if (solveAndSubmitRoot(currentUrl, html, referer, cookies)) {
                        resp.close();
                        resp = executeDownloadGet(currentUrl, referer, cookies);
                        body = resp.bodyBytes();
                    }
                }
            }

            // 3. 最终验真：非空、2xx、非网页、有文件名、>最小阈值
            if (!resp.isOk() || body == null || body.length <= FILE_MIN_SIZE || isPage(body)) {
                log.warn("下载未返回有效文件: url={}, status={}, bytes={}",
                        currentUrl, resp.getStatus(), body == null ? 0 : body.length);
                return null;
            }
            String fileName = extractFileName(resp.header("Content-Disposition"));
            if (StrUtil.isBlank(fileName)) {
                log.warn("缺少 Content-Disposition filename: url={}, status={}", currentUrl, resp.getStatus());
                return null;
            }

            cookiePoolService.markValid(currentHost);
            return new DownloadPayload(fileName, body);
        } catch (Exception e) {
            log.warn("下载异常: url={}, msg={}", currentUrl, e.getMessage());
            return null;
        } finally {
            if (resp != null) resp.close();
        }
    }

    /**
     * 发送下载 GET，写入 pool 并同步更新本地 cookies（供本链路后续跳转使用）。
     */
    private HttpResponse executeDownloadGet(String url, String referer, Map<String, String> cookies) {
        String host = normalizeHost(url);
        HttpResponse resp = cn.hutool.http.HttpRequest.get(url)
                .header("User-Agent", "Mozilla/5.0 (compatible; MSIE 10.0; Windows NT 6.1; Trident/6.0)")
                .header("Accept", "text/html, application/xhtml+xml, */*")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .header("Referer", referer)
                .header("Cookie", formatCookieHeader(cookies))
                .setFollowRedirects(false)
                .timeout(TIMEOUT_MS)
                .execute();

        if (StrUtil.isNotBlank(host)) {
            cookiePoolService.captureFromResponse(host, resp);
        }
        List<String> setCookies = resp.headerList("Set-Cookie");
        if (setCookies != null) {
            for (String sc : setCookies) {
                if (StrUtil.isBlank(sc)) continue;
                String pair = sc.split(";", 2)[0].trim();
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    cookies.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
                }
            }
        }
        return resp;
    }

    // ==================== 验证码 ====================

    /**
     * 通用识别：取 .verifyimg 的 bmp base64 交给 OCR，返回原始字符串（未过滤字符）。
     */

    private String recognizeBmpCode(String html) {
        Element img = Jsoup.parse(html).selectFirst(".verifyimg");
        if (img == null) return "";
        String src = img.attr("src");
        int idx = src.indexOf(BMP_BASE64_PREFIX);
        if (idx < 0) return "";

        System.out.println(src);

        String base64 = src.substring(idx + BMP_BASE64_PREFIX.length());
        String code = "";

        try {
            code = baiduOcrService.recognizeBase64(base64);
        } catch (Exception e) {
            log.error("百度ocr异常: {}", e.getMessage());
            log.info("调用本地验证码识别");
            Path templateDir = Path.of("captcha_templates");
            try {
                captchaOcrService.loadTemplates(templateDir);
                code = captchaOcrService.recognizeBase64(base64);
            } catch (IOException ex) {
                log.error("验证码识别错误: {}", code);
            }

        }

        log.info("识别到的验证码: {}", code);


        return StrUtil.nullToEmpty(code);
    }

    /**
     * 识别验证码并按场景过滤字符。
     *
     * @param digitsOnly true=仅保留数字（下载场景 5 位数字），false=保留字母数字（页面场景）
     */
    private String recognizeCode(String html, boolean digitsOnly) {
        String raw = recognizeBmpCode(html);
        return digitsOnly ? raw.replaceAll("\\D", "") : raw.replaceAll("[^A-Za-z0-9]", "");
    }

    /**
     * 原 URL 追加 security_verify_img 参数提交。
     */
    private boolean solveAndSubmit(String host, String fullUrl, String html, String referer, int timeoutMs) {
        ReentrantLock lock = captchaLocks.computeIfAbsent(host, k -> new ReentrantLock());
        lock.lock();
        try {
            ChallengeType type = detectChallenge(html);
            log.info("进入验证码验证：host={}, type={}, url={}", host, type, fullUrl);
            if (type != ChallengeType.BMP_CAPTCHA) {
                log.warn("非 BMP 验证码挑战，需手动注入 Cookie：host={}", host);
                return false;
            }

            String code = recognizeCode(html, true);
            if (StrUtil.isBlank(code)) return false;

            String verifyUrl = fullUrl + (fullUrl.contains("?") ? "&" : "?")
                    + "security_verify_img=" + toHex(code);
            Map<String, String> headers = headersFor(host, referer);

            log.info("提交验证码 URL: {}", verifyUrl);
            log.info("提交验证码 headers: {}", JsonUtil.toJson(headers));


            try (HttpResponse verifyResp = HttpClientUtil.getRaw(verifyUrl, headers, timeoutMs)) {
                cookiePoolService.captureFromResponse(host, verifyResp);
                if (!verifyResp.isOk() || detectChallenge(verifyResp.body()) == ChallengeType.BMP_CAPTCHA) {
                    log.warn("验证码提交未通过：host={}, status={}", host, verifyResp.getStatus());
                    return false;
                }
                return true;
            } catch (Exception e) {
                log.warn("提交验证码异常：{}", e.getMessage());
                return false;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * 下载场景：写 srcurl + 跳根路径带 security_verify_data 提交。
     */
    private boolean solveAndSubmitRoot(String targetUrl, String html, String referer, Map<String, String> cookies) {
        String code = recognizeCode(html, true);
        if (code.length() != 5) return false;

        URI uri = URI.create(targetUrl);
        Matcher m = SECURITY_VERIFY_PATTERN.matcher(html);
        String verifyData = m.find() ? m.group(1) : DEFAULT_VERIFY_DATA;

        cookies.put("srcurl", toHex(targetUrl));
        String verifyUrl = String.format("%s://%s/?security_verify_data=%s&security_verify_img=%s",
                StrUtil.blankToDefault(uri.getScheme(), "https"), uri.getRawAuthority(), verifyData, toHex(code));

        try (HttpResponse submitResp = executeDownloadGet(verifyUrl, targetUrl, cookies)) {
            return submitResp.getStatus() < 400;
        } catch (Exception e) {
            log.warn("提交根路径验证码异常: {}", e.getMessage());
            return false;
        }
    }

    // ==================== 页面解析 ====================

    /**
     * 解析详情页 #subtb 表格，提取字幕标题、链接、来源、语言、质量分、下载量与格式化日期。
     */
    public List<SubtitleItem> parseSubTable(Document doc) {
        Elements rows = doc.select("table#subtb tbody tr");
        if (rows.isEmpty()) rows = doc.select("table#subtb tr");

        List<SubtitleItem> result = new ArrayList<>(rows.size());
        for (Element row : rows) {
            Elements tds = row.select("> td");
            if (tds.size() < 5) continue;

            Element td1 = tds.getFirst();
            Element link = td1.selectFirst("a");
            String title = link == null ? "" : StrUtil.blankToDefault(link.attr("title"), link.text()).trim();
            String href = link == null ? "" : normalizeHref(link.attr("href"));

            List<String> formats = td1.select("span.label-info").eachText().stream()
                    .map(s -> s.replace('\u00A0', ' ').trim())
                    .filter(StrUtil::isNotBlank)
                    .toList();

            Element lastSpan = td1.select("span").last();
            String source = lastSpan == null ? "" : lastSpan.text().replace("来源：", "").trim();

            List<String> langs = tds.get(1).select("img").stream()
                    .map(img -> img.attr("alt").trim())
                    .filter(StrUtil::isNotBlank)
                    .toList();

            Integer quality = parseQuality(tds.get(2));
            Integer downloads = parseDownloadsToInt(tds.get(3).text());
            String date = parseAndFormatDate(tds.get(4).text());

            result.add(new SubtitleItem(title, href, formats, source, langs, quality, downloads, date));
        }
        return result;
    }

    /**
     * 从搜索结果页提取首个匹配影视详情页链接。
     */
    public String findMovieItemHref(Document doc) {
        Element link = doc.selectFirst("div.container div.box div.item div.title p.tt a");
        if (link == null) return null;
        String href = normalizeHref(link.attr("href"));
        log.debug("匹配的字幕: {} ; link: {}", link.text().trim(), href);
        return href;
    }

    /**
     * 解析详情页 a#down1 → 下载列表页 → 提取所有下载链接。referer 存到 lastReferer 供下载使用。
     */
    private List<String> parseSubDetail(Document doc) {
        Element element = doc.selectFirst("a#down1");
        if (element == null) return null;

        String downlink = element.attr("abs:href");
        // 下载文件时的 Referer 必须是下载列表页
        lastReferer = downlink;

        String dldHtml = requestHtml(downlink, downlink);
        if (StrUtil.isBlank(dldHtml)) return null;

        Document document = Jsoup.parse(dldHtml, downlink);
        return document.select("table div.down ul li a[href]").stream()
                .map(a -> a.attr("abs:href").trim())
                .filter(StrUtil::isNotBlank)
                .toList();
    }

    private Integer parseQuality(Element qualityElement) {
        if (qualityElement == null) return null;
        String raw = qualityElement.attr("data-original-title");
        if (StrUtil.isBlank(raw)) {
            Element tipEl = qualityElement.selectFirst("[data-original-title]");
            raw = tipEl == null ? "" : tipEl.attr("data-original-title");
        }
        Matcher matcher = QUALITY_SCORE_PATTERN.matcher(raw.trim());
        return matcher.find() ? Integer.valueOf(matcher.group()) : null;
    }

    private Integer parseDownloadsToInt(String rawText) {
        if (StrUtil.isBlank(rawText)) return 0;
        String normalized = rawText.replace('\u00A0', ' ').replace(",", "").trim().toLowerCase(Locale.ROOT);
        Matcher matcher = DOWNLOAD_PATTERN.matcher(normalized);
        if (!matcher.find()) return 0;

        BigDecimal multiplier = switch (matcher.group(2) == null ? "" : matcher.group(2)) {
            case "亿" -> new BigDecimal("100000000");
            case "万" -> new BigDecimal("10000");
            case "m" -> new BigDecimal("1000000");
            case "k" -> new BigDecimal("1000");
            default -> BigDecimal.ONE;
        };
        BigDecimal total = new BigDecimal(matcher.group(1)).multiply(multiplier).setScale(0, RoundingMode.HALF_UP);

        BigDecimal maxInt = BigDecimal.valueOf(Integer.MAX_VALUE);
        if (total.compareTo(maxInt) > 0) return Integer.MAX_VALUE;
        return total.intValueExact();
    }

    private static String parseAndFormatDate(String rawText) {
        if (StrUtil.isBlank(rawText)) return "";
        String text = rawText.replace('\u00A0', ' ').trim();

        Matcher yyyy = YYYY_MD_PATTERN.matcher(text);
        if (yyyy.find()) return tryFormatLocalDate(intGroup(yyyy, 1), intGroup(yyyy, 2), intGroup(yyyy, 3));

        Matcher yy = YY_MD_PATTERN.matcher(text);
        if (yy.find()) return tryFormatLocalDate(2000 + intGroup(yy, 1), intGroup(yy, 2), intGroup(yy, 3));

        Matcher md = MD_CN_PATTERN.matcher(text);
        if (md.find()) return tryFormatLocalDate(LocalDate.now().getYear(), intGroup(md, 1), intGroup(md, 2));

        return "";
    }

    private static int intGroup(Matcher matcher, int group) {
        return Integer.parseInt(matcher.group(group));
    }

    private static String tryFormatLocalDate(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day).format(ISO_FORMATTER);
        } catch (DateTimeException e) {
            return "";
        }
    }

    private String normalizeHref(String rawHref) {
        if (StrUtil.isBlank(rawHref)) return "";
        String href = rawHref.trim();
        if (StrUtil.startWith(href, "//")) return "https:" + href;
        if (StrUtil.startWith(href, "/")) return HttpClientUtil.resolveUrl(activeBaseUrl, href);
        return href;
    }

    // ==================== 网络请求 ====================

    private void ensureSessionCookie(String baseUrl) {
        String host = normalizeHost(baseUrl);
        if (StrUtil.isBlank(host)) return;
        if (cookiePoolService.getCookieMap(host).isEmpty()) {
            requestHtml("/", baseUrl);
        }
    }

    public String requestHtml(String pathOrUrl, String referer) {
        for (String baseUrl : getOrderedBaseUrls()) {
            String fullUrl = HttpClientUtil.resolveUrl(baseUrl, pathOrUrl);
            byte[] body = requestWithCaptcha(baseUrl, fullUrl, referer);
            if (body != null && body.length > 0) {
                activeBaseUrl = baseUrl;
                return new String(body, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private List<String> getOrderedBaseUrls() {
        String current = activeBaseUrl;
        if (StrUtil.isBlank(current) || BASE_URLS.getFirst().equals(current)) return BASE_URLS;
        List<String> ordered = new ArrayList<>(BASE_URLS.size());
        ordered.add(current);
        for (String url : BASE_URLS) {
            if (!url.equals(current)) ordered.add(url);
        }
        return ordered;
    }

    private void paceSearch(String host) {
        if (StrUtil.isBlank(host)) return;
        ReentrantLock lock = paceLocks.computeIfAbsent(host, k -> new ReentrantLock());
        lock.lock();
        try {
            long now = System.currentTimeMillis();
            long minInterval = MIN_SEARCH_INTERVAL_MS + ThreadLocalRandom.current().nextLong(JITTER_MS);
            Long lastAt = lastSearchAtByHost.get(host);
            if (lastAt != null) {
                long waitMs = minInterval - (now - lastAt);
                if (waitMs > 0) {
                    log.info("搜索节流等待 {} ms：host={}", waitMs, host);
                    try {
                        Thread.sleep(waitMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
            lastSearchAtByHost.put(host, System.currentTimeMillis());
        } finally {
            lock.unlock();
        }
    }

    private byte[] requestWithCaptcha(String baseUrl, String fullUrl, String referer) {
        String host = StrUtil.blankToDefault(normalizeHost(fullUrl), normalizeHost(baseUrl));

        for (int attempt = 1; attempt <= MAX_CAPTCHA_RETRIES; attempt++) {
            Map<String, String> headers = headersFor(host, referer);
            String cookieHeader = headers.getOrDefault("Cookie", "");
            log.debug("请求 [{}/{}]：{}，cookieKeys={}", attempt, MAX_CAPTCHA_RETRIES, fullUrl,
                    cookieHeader.isEmpty() ? 0 : cookieHeader.split(";").length);

            try (HttpResponse resp = HttpClientUtil.getRaw(fullUrl, headers, TIMEOUT_MS)) {
                cookiePoolService.captureFromResponse(host, resp);

                byte[] body = resp.bodyBytes();
                String html = body == null ? "" : new String(body, StandardCharsets.UTF_8);
                ChallengeType challenge = detectChallenge(html);

                if (resp.isOk() && challenge == ChallengeType.NONE) {
                    cookiePoolService.markValid(host);
                    return body;
                }

                cookiePoolService.markNeedRefresh(host);
                if (challenge == ChallengeType.NONE || attempt == MAX_CAPTCHA_RETRIES) {
                    log.warn("请求未通过：url={}, status={}, challenge={}, attempt={}",
                            fullUrl, resp.getStatus(), challenge, attempt);
                    continue;
                }
                solveAndSubmit(host, fullUrl, html, referer, TIMEOUT_MS);
            } catch (Exception e) {
                log.warn("请求异常：url={}, msg={}", fullUrl, e.getMessage());
            }
        }
        return null;
    }

    /**
     * 统一构建请求头：Referer + Cookie。
     */
    private Map<String, String> headersFor(String host, String referer) {
        return HttpClientUtil.buildHeaders(referer, cookiePoolService.formatHeader(host));
    }

    private static String normalizeHost(String urlOrHost) {
        if (StrUtil.isBlank(urlOrHost)) return "";
        try {
            if (!urlOrHost.contains("://")) return urlOrHost.split("/")[0].trim().toLowerCase(Locale.ROOT);
            String host = URI.create(urlOrHost).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return urlOrHost.trim().toLowerCase(Locale.ROOT);
        }
    }

    private ChallengeType detectChallenge(String html) {
        if (StrUtil.isBlank(html)) return ChallengeType.NONE;
        if (html.contains("verifyimg") || html.contains("security_verify_img")) return ChallengeType.BMP_CAPTCHA;
        if (html.contains("EnterJump()")) return ChallengeType.JS_OR_UNKNOWN;
        return ChallengeType.NONE;
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static boolean isPage(byte[] content) {
        if (content == null || content.length == 0) return false;
        String head = new String(Arrays.copyOf(content, Math.min(content.length, 300)), StandardCharsets.ISO_8859_1)
                .toLowerCase(Locale.ROOT).trim();
        return head.contains("<!doctype") || head.contains("<html") || head.startsWith("{");
    }

    private static String toHex(String s) {
        StringBuilder sb = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) {
            sb.append(String.format(Locale.ROOT, "%02x", (int) s.charAt(i)));
        }
        return sb.toString();
    }

    private static String formatCookieHeader(Map<String, String> cookies) {
        StringBuilder sb = new StringBuilder();
        cookies.forEach((k, v) -> {
            if (!sb.isEmpty()) sb.append("; ");
            sb.append(k).append('=').append(v);
        });
        return sb.toString();
    }

    private static String extractFileName(String contentDisposition) {
        if (StrUtil.isBlank(contentDisposition)) return "";
        Matcher utf8 = FILENAME_UTF8_PATTERN.matcher(contentDisposition);
        if (utf8.find()) return URLDecoder.decode(utf8.group(1).trim(), StandardCharsets.UTF_8);
        Matcher plain = FILENAME_PLAIN_PATTERN.matcher(contentDisposition);
        if (plain.find()) return plain.group(1).trim();
        return "";
    }

    private static String extractExtension(String fileName, byte[] data) {
        if (StrUtil.isNotBlank(fileName)) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0 && dot < fileName.length() - 1) {
                return fileName.substring(dot).toLowerCase(Locale.ROOT);
            }
        }
        if (data != null && data.length >= 4) {
            if (data[0] == 'P' && data[1] == 'K') return ".zip";
            if (data[0] == 'R' && data[1] == 'a' && data[2] == 'r' && data[3] == '!') return ".rar";
            if (data[0] == '7' && data[1] == 'z') return ".7z";
        }
        return ".zip";
    }

    // ==================== 字幕组权重与选优 ====================
    private boolean isBilingual(List<String> langs) {
        return langs != null && langs.stream().anyMatch(lang -> lang != null && lang.contains("双语"));
    }

    /**
     * 按 双语 > source > downloads 选出最优字幕条目；
     * 默认排除 formats 仅含 SUP/PGS 的图形字幕（若全部被排除则回退原列表）。
     */
    public Optional<SubtitleItem> selectBestSubtitle(List<SubtitleItem> items) {
        if (items == null || items.isEmpty()) return Optional.empty();

        List<SubtitleItem> candidates = items.stream()
                .filter(item -> !isOnlySupFormat(item.getFormats()))
                .toList();
        if (candidates.isEmpty()) candidates = items;

        Comparator<SubtitleItem> comparator = Comparator
                .comparingInt((SubtitleItem item) -> isBilingual(item.getLangs()) ? 1 : 0)
                .thenComparingInt(item -> SubtitleSourceWeights.weight(item.getSource()))
                .thenComparingInt(item -> item.getDownloads() == null ? 0 : item.getDownloads());

        return candidates.stream().max(comparator);
    }

    private boolean isOnlySupFormat(List<String> formats) {
        if (formats == null || formats.isEmpty()) return false;
        boolean hasValidFormat = false;
        for (String format : formats) {
            if (StrUtil.isBlank(format)) continue;
            hasValidFormat = true;
            String normalized = format.trim().toUpperCase(Locale.ROOT);
            if (!"SUP".equals(normalized) && !"PGS".equals(normalized)) return false;
        }
        return hasValidFormat;
    }

    @SneakyThrows
    public static void main(String[] args) {
        String nameCn = "地狱尖兵";
        String nameEn = "Лучшие в аду";
        String year = "2022";
        SysConfigManager sysConfigManager = new SysConfigManager();

        ZimukuServiceImpl service = new ZimukuServiceImpl(new CookiePoolServiceImpl(), new BaiduOcrServiceImpl(sysConfigManager), new TemplateCaptchaOcrServiceImpl());
        VideoInfo videoInfo = new VideoInfo();
        videoInfo.setZhTitle(nameCn);
        videoInfo.setEnTitle(nameEn + " (" + year + ")");
        videoInfo.setSavePath(Path.of("/Users/zhanghanqing/Downloads/" + nameCn + " (" + year + ")"));


        String keyword = nameCn + " " + year;
        Path targetPath = Path.of("/Users/zhanghanqing/Downloads/" + nameCn + " (" + year + ")/" + nameEn + " (" + year + ") - 1080p.mkv");
        service.downloadSubtitles(keyword, videoInfo, targetPath);
    }
}