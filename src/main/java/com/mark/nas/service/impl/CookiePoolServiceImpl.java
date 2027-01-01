package com.mark.nas.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpResponse;
import com.mark.nas.service.CookiePoolService;
import com.mark.nas.util.JsonUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 描述：按 host 复用的 Cookie 池
 *
 * @author markvlenvision
 */
@Slf4j
@Service
public class CookiePoolServiceImpl implements CookiePoolService {

    private final Path filePath = Path.of("./data/cookies.json");
    private final ReentrantLock ioLock = new ReentrantLock();
    private final Map<String, String> cookiesByHost = new ConcurrentHashMap<>();
    private volatile boolean loaded = false;

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        ioLock.lock();
        try {
            if (loaded) {
                return;
            }
            if (Files.exists(filePath)) {
                String json = Files.readString(filePath, StandardCharsets.UTF_8);

                Map<String, String> diskMap = JsonUtil.fromJsonToMap(json, String.class, String.class);

                diskMap.forEach((host, header) -> {
                    String normHost = normalizeHost(host);
                    if (StrUtil.isNotBlank(normHost) && StrUtil.isNotBlank(header)) {
                        cookiesByHost.put(normHost, normalizeHeader(header));
                    }
                });
                log.debug("已从文件加载 Cookie：path={}, hosts={}", filePath, cookiesByHost.keySet());
            }
            loaded = true;
        } catch (Exception e) {
            log.warn("读取 Cookie 文件失败，使用空池继续：path={}, msg={}", filePath, e.getMessage());
            loaded = true;
        } finally {
            ioLock.unlock();
        }
    }

    private void persistLocked() {
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                FileUtil.mkdir(parent.toFile());
            }
            Path tmpFile = filePath.resolveSibling(filePath.getFileName() + ".tmp");
            Map<String, String> snapshot = new LinkedHashMap<>(cookiesByHost);
            String json = JsonUtil.toJson(snapshot);

            Files.writeString(tmpFile, json, StandardCharsets.UTF_8);
            try {
                Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, filePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            log.warn("保存 Cookie 文件失败：path={}, msg={}", filePath, e.getMessage());
        }
    }

    @Override
    public void captureFromResponse(String host, HttpResponse resp) {
        String normHost = normalizeHost(host);
        if (StrUtil.isBlank(normHost) || resp == null) {
            return;
        }
        ensureLoaded();
        List<String> setCookies = resp.headerList("Set-Cookie");
        if (setCookies == null || setCookies.isEmpty()) {
            return;
        }

        ioLock.lock();
        try {
            Map<String, String> map = parseHeaderToMap(cookiesByHost.get(normHost));
            boolean changed = false;

            for (String raw : setCookies) {
                String firstPart = raw.split(";", 2)[0].trim();
                int eq = firstPart.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = firstPart.substring(0, eq).trim();
                String value = firstPart.substring(eq + 1).trim();
                if (StrUtil.isBlank(value) || "deleted".equalsIgnoreCase(value)) {
                    if (map.remove(name) != null) {
                        changed = true;
                    }
                } else {
                    String oldValue = map.put(name, value);
                    if (!Objects.equals(oldValue, value)) {
                        changed = true;
                        log.debug("复用池更新 Cookie [{}]：{}={}", normHost, name, value);
                    }
                }
            }

            if (changed) {
                if (map.isEmpty()) {
                    cookiesByHost.remove(normHost);
                } else {
                    cookiesByHost.put(normHost, mapToHeader(map));
                }
                persistLocked();
            }
        } finally {
            ioLock.unlock();
        }
    }





    /**
     * 获取指定 host 下某个 Cookie 参数的值；不存在或为空时返回 null。
     */
    public String getCookieValue(String host, String cookieName) {
        if (StrUtil.isBlank(cookieName)) {
            return null;
        }
        String header = formatHeader(host);
        if (StrUtil.isBlank(header)) {
            return null;
        }
        Map<String, String> map = parseHeaderToMap(header);
        return map.get(cookieName.trim());
    }

    /**
     * 带默认值的获取方式（适合拿验证码/会话令牌等参数）。
     */
    public String getCookieValue(String host, String cookieName, String defaultValue) {
        String value = getCookieValue(host, cookieName);
        return StrUtil.isBlank(value) ? defaultValue : value;
    }

    /**
     * 获取指定 host 的全部 Cookie 参数映射（只读副本，避免外部误改池内状态）。
     */
    @Override
    public Map<String, String> getCookieMap(String host) {
        String header = formatHeader(host);
        if (StrUtil.isBlank(header)) {
            return Map.of();
        }
        return Collections.unmodifiableMap(parseHeaderToMap(header));
    }




    @Override
    public String formatHeader(String host) {
        String normHost = normalizeHost(host);
        if (StrUtil.isBlank(normHost)) {
            return null;
        }
        ensureLoaded();
        String header = cookiesByHost.get(normHost);
        return StrUtil.isBlank(header) ? null : header;
    }

    @Override
    public void markValid(String host) {
        log.debug("Cookie 校验通过 [{}]", normalizeHost(host));
    }

    @Override
    public void markNeedRefresh(String host) {
        log.debug("Cookie 命中挑战，待刷新 [{}]", normalizeHost(host));
    }

    private static String normalizeHost(String host) {
        return host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeHeader(String rawHeader) {
        return mapToHeader(parseHeaderToMap(rawHeader));
    }

    private static Map<String, String> parseHeaderToMap(String rawHeader) {
        Map<String, String> map = new LinkedHashMap<>();
        if (StrUtil.isBlank(rawHeader)) {
            return map;
        }
        for (String part : rawHeader.split(";")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                String name = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                if (StrUtil.isNotBlank(value) && !"deleted".equalsIgnoreCase(value)) {
                    map.put(name, value);
                }
            }
        }
        return map;
    }

    private static String mapToHeader(Map<String, String> map) {
        if (map == null || map.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }
}