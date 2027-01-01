package com.mark.nas.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HTTP 客户端工具类：封装 Hutool 请求构建、默认浏览器请求头、超时配置与 URL 解析。
 */
@Slf4j
@NoArgsConstructor
public final class HttpClientUtil {

    /** 默认单次请求超时时间（毫秒）。 */
    private static final int DEFAULT_TIMEOUT_MS = 10_000;

    /** 默认浏览器请求头（按 Chrome 导航顺序维护，供组装请求时复用）。 */
    private static final Map<String, String> headers = new LinkedHashMap<>();

    static {
        // 浏览器 Client Hints 与导航特征头
        headers.put("Sec-CH-UA", "\"Chromium\";v=\"160\", \"Google Chrome\";v=\"160\", \"Not)A;Brand\";v=\"99\"");
        headers.put("Sec-CH-UA-Mobile", "?0");
        headers.put("Sec-CH-UA-Platform", "\"macOS\"");
        headers.put("Upgrade-Insecure-Requests", "1");
        headers.put("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/160.0.0.0 Safari/537.36");
        headers.put("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/jxl,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7");
        headers.put("Sec-Fetch-Site", "same-origin");
        headers.put("Sec-Fetch-Mode", "navigate");
        headers.put("Sec-Fetch-User", "?1");
        headers.put("Sec-Fetch-Dest", "document");
        // Referer 与 Cookie 在 buildHeaders 里按需追加到后面
        headers.put("Accept-Encoding", "gzip, deflate, br, zstd");
        headers.put("Accept-Language", "zh-CN,zh;q=0.9");
    }

    /**
     * 发起 GET 请求并返回原始响应（使用指定超时时间）。
     *
     * @param url       请求地址
     * @param headers   额外请求头
     * @param timeoutMs 超时时间（毫秒）
     * @return Hutool 响应对象（调用方需负责关闭）
     */
    public static HttpResponse getRaw(String url, Map<String, String> headers, int timeoutMs) {
        return buildGet(url, headers, timeoutMs).execute();
    }

    /**
     * 发起 GET 请求并返回响应字节数组（使用默认超时时间）。
     *
     * @param url     请求地址
     * @param headers 额外请求头
     * @return 响应字节数组；非 2xx 或异常返回 {@code null}
     */
    public static byte[] getBytes(String url, Map<String, String> headers) {
        return getBytes(url, headers, DEFAULT_TIMEOUT_MS);
    }

    /**
     * 发起 GET 请求并返回响应字节数组；失败时打印状态码、跳转头与响应体便于排查。
     *
     * @param url       请求地址
     * @param headers   额外请求头
     * @param timeoutMs 超时时间（毫秒）
     * @return 响应字节数组；非 2xx 或异常返回 {@code null}
     */
    public static byte[] getBytes(String url, Map<String, String> headers, int timeoutMs) {
        try (HttpResponse resp = buildGet(url, headers, timeoutMs).execute()) {
            if (resp.isOk()) {
                return resp.bodyBytes();
            }
            String rawBody = StrUtil.str(resp.bodyBytes(), StandardCharsets.UTF_8);

            log.warn("HTTP GET {} -> status={}, location={}, headers={}, body={}",
                    url,
                    resp.getStatus(),
                    resp.header("Location"),
                    resp.headers(),
                    rawBody);
            return null;
        } catch (Exception e) {
            log.warn("HTTP GET {} failed: {}", url, e.getMessage());
            return null;
        }
    }

    /**
     * 发起 GET 请求并返回 UTF-8 字符串（无额外请求头、默认超时）。
     *
     * @param url 请求地址
     * @return 响应文本；失败返回 {@code null}
     */
    public static String getString(String url) {
        return getString(url, null, DEFAULT_TIMEOUT_MS);
    }

    /**
     * 发起 GET 请求并返回 UTF-8 字符串（默认超时）。
     *
     * @param url     请求地址
     * @param headers 额外请求头
     * @return 响应文本；失败返回 {@code null}
     */
    public static String getString(String url, Map<String, String> headers) {
        return getString(url, headers, DEFAULT_TIMEOUT_MS);
    }

    /**
     * 发起 GET 请求并返回 UTF-8 字符串。
     *
     * @param url       请求地址
     * @param headers   额外请求头
     * @param timeoutMs 超时时间（毫秒）
     * @return 响应文本；失败返回 {@code null}
     */
    public static String getString(String url, Map<String, String> headers, int timeoutMs) {
        byte[] bytes = getBytes(url, headers, timeoutMs);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    /**
     * 发起 GET 请求并返回原始响应（使用默认超时时间）。
     *
     * @param url     请求地址
     * @param headers 额外请求头
     * @return Hutool 响应对象（调用方需负责关闭）
     */
    public static HttpResponse getRaw(String url, Map<String, String> headers) {
        return buildGet(url, headers, DEFAULT_TIMEOUT_MS).execute();
    }

    /**
     * 将相对路径解析为完整 URL；若 {@code path} 为空则返回 {@code baseUrl}，若已是绝对 URL 则原样返回。
     *
     * @param baseUrl 站点根地址
     * @param path    相对路径或完整 URL
     * @return 解析后的完整 URL
     */
    public static String resolveUrl(String baseUrl, String path) {
        if (StrUtil.isBlank(path)) {
            return baseUrl;
        }
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        return URI.create(baseUrl).resolve(path).toString();
    }

    /**
     * 构建 GET 请求对象：统一设置超时、自动重定向与请求头。
     */
    private static HttpRequest buildGet(String url, Map<String, String> headers, int timeoutMs) {
        HttpRequest req = HttpRequest.get(url)
                .timeout(timeoutMs)
                .setFollowRedirects(true)
                .addHeaders(headers);
        // 兜底补充非空请求头（注意：若外部传 null，Hutool addHeaders 行为需留意）
        if (headers != null && !headers.isEmpty()) {
            req.addHeaders(headers);
        }
        return req;
    }

    /**
     * 通用请求头组装：按需附带 Referer 与 Cookie。
     * <p>注意：当前直接修改静态 {@code headers} Map，多线程并发调用时会互相覆盖 Referer/Cookie，
     * 后续若改并发建议改为每次拷贝一份 {@code new LinkedHashMap<>(headers)}。</p>
     *
     * @param referer 来源页地址（可为空）
     * @param cookie  Cookie 请求头字符串（可为空）
     * @return 请求头 Map
     */
    public static Map<String, String> buildHeaders(String referer, String cookie) {
        if (StrUtil.isNotBlank(referer)) {
            headers.put("Referer", referer);
        }
        if (StrUtil.isNotBlank(cookie)) {
            headers.put("Cookie", cookie);
        }
        return headers;
    }
}