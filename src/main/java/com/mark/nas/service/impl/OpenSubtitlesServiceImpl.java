package com.mark.nas.service.impl;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.google.gson.reflect.TypeToken;
import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.OpenSubtitles;
import com.mark.nas.entity.openSubtitles.*;
import com.mark.nas.service.OpenSubtitlesService;
import com.mark.nas.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * 描述：OpenSubtitles API
 *
 * @author markvlenvision
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpenSubtitlesServiceImpl implements OpenSubtitlesService {

    private final SysConfigManager sysConfigManager;

    private static final String DEFAULT_BASE_URL = "https://api.opensubtitles.com/api/v1";
    private static final String DEFAULT_USER_AGENT = "MarkNasMediaScraper v1.0";
    private static final int TIMEOUT_MS = 15000;

    private final ReentrantLock authLock = new ReentrantLock();

    private volatile String cachedToken;
    private volatile String activeBaseUrl;
    private volatile Instant tokenExpireTime;

    @Override
    public LoginResponse login() {
        authLock.lock();
        try {
            OpenSubtitles openSubtitles = getConfig();
            String configBaseUrl = resolveBaseUrl(openSubtitles);
            String url = configBaseUrl + "/login";

            LoginRequest loginRequest = new LoginRequest(openSubtitles.getUsername(), openSubtitles.getPassword());

            HttpRequest request = HttpRequest.post(url)
                    .timeout(TIMEOUT_MS)
                    .contentType("application/json")
                    .body(JsonUtil.toJson(loginRequest));
            setHeaders(request, openSubtitles);

            try (HttpResponse httpResponse = request.execute()) {
                String respBody = httpResponse.body();
                if (!httpResponse.isOk()) {
                    log.error("OpenSubtitles 登录异常, status={}, body={}", httpResponse.getStatus(), respBody);
                    throw new RuntimeException("OpenSubtitles 登录失败, HTTP " + httpResponse.getStatus() + ": " + respBody);
                }

                LoginResponse loginResponse = JsonUtil.fromJson(respBody, LoginResponse.class);
                if (loginResponse == null || StrUtil.isBlank(loginResponse.getToken())) {
                    throw new IllegalStateException("OpenSubtitles 登录失败：未返回有效 Token");
                }

                this.cachedToken = loginResponse.getToken();
                if (StrUtil.isNotBlank(loginResponse.getBaseUrl())) {
                    String host = loginResponse.getBaseUrl().replaceFirst("^https?://", "");
                    this.activeBaseUrl = "https://" + host + "/api/v1";
                } else {
                    this.activeBaseUrl = configBaseUrl;
                }
                this.tokenExpireTime = parseTokenExpireTime(cachedToken);

                User user = loginResponse.getUser();
                log.info("OpenSubtitles 登录成功, userId={}, vip={}, baseUrl={}, 剩余下载配额={}",
                        user != null ? user.getUserId() : null,
                        user != null ? user.getVip() : null,
                        this.activeBaseUrl,
                        user != null ? user.getAllowedDownloads() : null);

                return loginResponse;
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenSubtitles 登录请求异常", e);
            throw new RuntimeException("OpenSubtitles 登录失败: " + e.getMessage(), e);
        } finally {
            authLock.unlock();
        }
    }

    @Override
    public SubtitleSearchResponse searchSubtitles(SubtitleSearchRequest req) {
        OpenSubtitles openSubtitles = getConfig();

        Map<String, String> params = new TreeMap<>();
        putIfPresent(params, "query", req.getQuery());
        putIfPresent(params, "type", req.getType());
        putIfPresent(params, "languages", req.getLanguages());
        putIfPresent(params, "page", req.getPage());
        putIfPresent(params, "imdb_id", req.getImdbId());
        putIfPresent(params, "tmdb_id", req.getTmdbId());
        putIfPresent(params, "moviehash", req.getMoviehash());

        // 仅剧集使用参数
        putIfPresent(params, "parent_imdb_id", req.getParentImdbId());
        putIfPresent(params, "parent_tmdb_id", req.getParentTmdbId());
        putIfPresent(params, "season_number", req.getSeasonNumber());
        putIfPresent(params, "episode_number", req.getEpisodeNumber());

        //官方建议尽量不使用排序
        putIfPresent(params, "order_by", req.getOrderBy());
        putIfPresent(params, "order_direction", req.getOrderDirection());

        String queryString = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + encodeQueryParam(e.getValue()))
                .collect(Collectors.joining("&"));

        String currentBaseUrl = StrUtil.isNotBlank(activeBaseUrl) ? activeBaseUrl : resolveBaseUrl(openSubtitles);
        String url = currentBaseUrl + "/subtitles" + (queryString.isEmpty() ? "" : "?" + queryString);

        HttpRequest request = HttpRequest.get(url).timeout(TIMEOUT_MS);
        setHeaders(request, openSubtitles);
        if (StrUtil.isNotBlank(cachedToken)) {
            request.bearerAuth(cachedToken);
        }

        try (HttpResponse httpResponse = request.execute()) {
            String respBody = httpResponse.body();
            if (!httpResponse.isOk()) {
                log.error("OpenSubtitles 搜索字幕失败, url={}, status={}, body={}",
                        url, httpResponse.getStatus(), respBody);
                throw new RuntimeException("OpenSubtitles 搜索字幕失败, HTTP " + httpResponse.getStatus() + ": " + respBody);
            }
            return JsonUtil.fromJson(respBody, SubtitleSearchResponse.class);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenSubtitles 搜索字幕异常, url={}", url, e);
            throw new RuntimeException("OpenSubtitles 搜索字幕失败: " + e.getMessage(), e);
        }
    }

    @Override
    public DownloadResponse requestDownloadLink(DownloadRequest downloadReq) {
        if (downloadReq == null || downloadReq.getFileId() == null) {
            throw new IllegalArgumentException("file_id 不能为空");
        }

        OpenSubtitles openSubtitles = getConfig();
        ensureAuthenticated(openSubtitles);

        try {
            return executeDownloadRequest(openSubtitles, downloadReq, true);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenSubtitles 获取下载链接异常, fileId={}", downloadReq.getFileId(), e);
            throw new RuntimeException("OpenSubtitles 获取下载链接失败: " + e.getMessage(), e);
        }
    }

    private DownloadResponse executeDownloadRequest(OpenSubtitles openSubtitles, DownloadRequest downloadReq, boolean allowRetry) throws Exception {
        String url = activeBaseUrl + "/download";
        HttpRequest request = HttpRequest.post(url)
                .timeout(TIMEOUT_MS)
                .contentType("application/json")
                .body(JsonUtil.toJson(downloadReq));

        setHeaders(request, openSubtitles);
        if (StrUtil.isNotBlank(cachedToken)) {
            request.bearerAuth(cachedToken);
        }

        try (HttpResponse httpResponse = request.execute()) {
            String respBody = httpResponse.body();
            // Token 失效时自动重新登录并重试一次
            if (httpResponse.getStatus() == 401 && allowRetry) {
                log.warn("OpenSubtitles Token 失效，尝试重新登录...");
                login();
                return executeDownloadRequest(getConfig(), downloadReq, false);
            }

            if (!httpResponse.isOk()) {
                log.error("OpenSubtitles 获取下载链接失败, fileId={}, status={}, body={}",
                        downloadReq.getFileId(), httpResponse.getStatus(), respBody);
                throw new RuntimeException("OpenSubtitles 获取下载链接失败, HTTP " + httpResponse.getStatus() + ": " + respBody);
            }

            DownloadResponse response = JsonUtil.fromJson(respBody, DownloadResponse.class);
            if (response != null) {
                log.info("获取字幕下载链接成功: fileName={}, 本日已用={}, 剩余配额={}, 重置时间={}",
                        response.getFileName(), response.getRequests(),
                        response.getRemaining(), response.getResetTime());
            }
            return response;
        }
    }

    @Override
    public Path downloadSubtitleToFile(Integer fileId, Path targetDir, String saveName) {
        DownloadResponse downloadInfo = requestDownloadLink(DownloadRequest.builder().fileId(fileId).build());

        if (downloadInfo == null || StrUtil.isBlank(downloadInfo.getLink())) {
            throw new IllegalStateException("未获取到有效的字幕下载链接, fileId=" + fileId);
        }

        HttpRequest request = HttpRequest.get(downloadInfo.getLink())
                .timeout(TIMEOUT_MS)
                .header("User-Agent", DEFAULT_USER_AGENT);

        try (HttpResponse httpResponse = request.execute()) {
            if (!httpResponse.isOk()) {
                throw new RuntimeException("下载字幕文件失败, HTTP " + httpResponse.getStatus());
            }
            byte[] content = httpResponse.bodyBytes();
            if (content == null || content.length == 0) {
                throw new IllegalStateException("下载的字幕文件内容为空, link=" + downloadInfo.getLink());
            }

            FileUtil.mkdir(targetDir.toFile());
            String finalFileName = StrUtil.isNotBlank(saveName) ? saveName : downloadInfo.getFileName();

            Path outputPath = targetDir.resolve(finalFileName);
            FileUtil.writeBytes(content, outputPath.toFile());
            log.info("字幕文件下载完成: {}", outputPath.toAbsolutePath());
            return outputPath;
        }
    }

    private OpenSubtitles getConfig() {
        OpenSubtitles config = sysConfigManager.getConfig().getOpenSubtitles();
        if (config == null) {
            throw new IllegalStateException("未配置 OpenSubtitles 参数");
        }
        return config;
    }

    private String resolveBaseUrl(OpenSubtitles config) {
        if (config != null && StrUtil.isNotBlank(config.getBaseUrl())) {
            return StrUtil.removeSuffix(config.getBaseUrl().trim(), "/");
        }
        return DEFAULT_BASE_URL;
    }

    private void ensureAuthenticated(OpenSubtitles openSubtitles) {
        if (isTokenExpired()) {
            if (StrUtil.isNotBlank(openSubtitles.getUsername()) && StrUtil.isNotBlank(openSubtitles.getPassword())) {
                authLock.lock();
                try {
                    // 双重检查，避免多线程并发时重复触发 login()
                    if (isTokenExpired()) {
                        login();
                    }
                } finally {
                    authLock.unlock();
                }
            } else {
                this.activeBaseUrl = resolveBaseUrl(openSubtitles);
            }
        }
    }

    private boolean isTokenExpired() {
        return StrUtil.isBlank(cachedToken) || tokenExpireTime == null || Instant.now().isAfter(tokenExpireTime);
    }

    private void setHeaders(HttpRequest request, OpenSubtitles openSubtitles) {
        request.header("Accept", "application/json");
        request.header("User-Agent", DEFAULT_USER_AGENT);
        if (openSubtitles != null && StrUtil.isNotBlank(openSubtitles.getApiKey())) {
            request.header("Api-Key", openSubtitles.getApiKey());
        }
    }

    private void putIfPresent(Map<String, String> map, String key, Object value) {
        if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
            map.put(key, String.valueOf(value).trim());
        }
    }

    private String encodeQueryParam(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private Instant parseTokenExpireTime(String jwtToken) {
        try {
            String[] parts = jwtToken.split("\\.");
            if (parts.length >= 2) {
                String payloadJson = Base64.decodeStr(parts[1]);
                Map<String, Object> payloadMap = JsonUtil.fromJson(payloadJson, new TypeToken<>() {});

                if (payloadMap != null && payloadMap.containsKey("exp")) {
                    Long expSeconds = Convert.toLong(payloadMap.get("exp"));
                    if (expSeconds != null) {
                        return Instant.ofEpochSecond(expSeconds).minus(5, ChronoUnit.MINUTES);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析 JWT exp 字段失败，回退为默认 23 小时有效期", e);
        }
        return Instant.now().plus(23, ChronoUnit.HOURS);
    }
}