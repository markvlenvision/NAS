package com.mark.nas.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.BaiduOcr.BaiduOcr;
import com.mark.nas.entity.BaiduOcr.OcrResponse;
import com.mark.nas.entity.BaiduOcr.OcrWord;
import com.mark.nas.entity.BaiduOcr.TokenResponse;
import com.mark.nas.entity.SysConf;
import com.mark.nas.service.BaiduOcrService;
import com.mark.nas.util.FileUtils;
import com.mark.nas.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 描述：百度 OCR（高精度版）
 *
 * @author markvlenvision
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BaiduOcrServiceImpl implements BaiduOcrService {

    private final SysConfigManager sysConfigManager;

    private static final String TOKEN_URL = "https://aip.baidubce.com/oauth/2.0/token";

    //通用文字识别（高精度含位置版）
    private static final String ACCURATE_OCR_URL = "https://aip.baidubce.com/rest/2.0/ocr/v1/accurate";
    //通用文字识别（标准版）
    private static final String GENERAL_OCR_URL = "https://aip.baidubce.com/rest/2.0/ocr/v1/general_basic";

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 300_000;

    private static final ReentrantLock TOKEN_LOCK = new ReentrantLock();
    private static volatile String cachedToken;
    private static volatile long tokenExpireAtMs;

    public String apiKey;
    public String secretKey;


    static void main() {
//        String imageUrl = "https://baidu-ai.bj.bcebos.com/ocr/general.png";
//        String result = recognizeByUrl(imageUrl);
//        log.info("OCR result: {}", result);
    }


    private void readConfig() {
        sysConfigManager.reload();
        SysConf sysConf = sysConfigManager.getConfig();

        if (sysConf == null) {
            throw new IllegalStateException("系统配置读取失败：SysConf 为空");
        }

        BaiduOcr baiduOcr = sysConf.getBaiduOcr();
        if (baiduOcr == null) {
            throw new IllegalStateException("系统配置缺少 BaiduOcr 节点");
        }


        if (FileUtils.isBlank(baiduOcr.getApiKey())) {
            throw new IllegalArgumentException("配置项 BaiduOcr.apiKey 不能为空");
        }
        if (FileUtils.isBlank(baiduOcr.getSecretKey())) {
            throw new IllegalArgumentException("配置项 BaiduOcr.secretKey 不能为空");
        }

        this.apiKey = baiduOcr.getApiKey();
        this.secretKey = baiduOcr.getSecretKey();
    }


    /**
     * 通过图片 URL 调用 通用文字识别（高精度含位置版）
     */
    public String recognizeByUrl(String imageUrl) {
        String accessToken = getAccessToken();
        String url = ACCURATE_OCR_URL + "?access_token=" + URLEncoder.encode(accessToken, StandardCharsets.UTF_8);

        String formBody = "url=" + URLEncoder.encode(imageUrl, StandardCharsets.UTF_8)
                + "&detect_direction=false"
                + "&vertexes_location=false"
                + "&paragraph=false"
                + "&probability=false"
                + "&char_probability=false"
                + "&multidirectional_recognize=false";

        try (HttpResponse resp = HttpRequest.post(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .body(formBody)
                .execute()) {

            String body = resp.body();
            if (!resp.isOk()) {
                log.warn("Baidu OCR HTTP status={}, body={}", resp.getStatus(), body);
            }
            return body;
        }
    }

    /**
     * 从 AK/SK 获取 Access Token（带过期提前刷新）
     */
    private String getAccessToken() {


        long now = System.currentTimeMillis();
        if (cachedToken != null && now < tokenExpireAtMs) {
            return cachedToken;
        }

        TOKEN_LOCK.lock();
        try {
            readConfig();

            now = System.currentTimeMillis();
            if (cachedToken != null && now < tokenExpireAtMs) {
                return cachedToken;
            }

            String formBody = "grant_type=client_credentials"
                    + "&client_id=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8)
                    + "&client_secret=" + URLEncoder.encode(secretKey, StandardCharsets.UTF_8);

            try (HttpResponse resp = HttpRequest.post(TOKEN_URL)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                    .setReadTimeout(CONNECT_TIMEOUT_MS)
                    .body(formBody)
                    .execute()) {

                if (!resp.isOk()) {
                    throw new IllegalStateException("获取百度 AccessToken 失败: HTTP " + resp.getStatus() + ", body=" + resp.body());
                }

                TokenResponse tokenResp = JsonUtil.fromJson(resp.body(), TokenResponse.class);
                if (tokenResp == null || StrUtil.isBlank(tokenResp.getAccessToken())) {
                    throw new IllegalStateException("百度 AccessToken 响应异常: " + resp.body());
                }

                long expiresInSec = tokenResp.getExpiresIn() != null ? tokenResp.getExpiresIn() : 2592000L;
                cachedToken = tokenResp.getAccessToken();
                tokenExpireAtMs = System.currentTimeMillis() + Math.max(expiresInSec - 300, 60) * 1000L;
                return cachedToken;
            }
        } finally {
            TOKEN_LOCK.unlock();
        }
    }


    /**
     * 通过 Base64 图片调用百度 OCR，返回拼接后的识别文本（支持 data:image/...;base64, 前缀）
     */
    @Override
    public String recognizeBase64(String base64OrDataUrl) {
        if (StrUtil.isBlank(base64OrDataUrl)) {
            return null;
        }
        String rawBase64 = base64OrDataUrl;
        int commaIdx = base64OrDataUrl.indexOf(',');
        if (base64OrDataUrl.startsWith("data:") && commaIdx >= 0) {
            rawBase64 = base64OrDataUrl.substring(commaIdx + 1);
        }

        String accessToken = getAccessToken();
        String url = GENERAL_OCR_URL + "?access_token=" + URLEncoder.encode(accessToken, StandardCharsets.UTF_8);
        String formBody = "image=" + URLEncoder.encode(rawBase64.trim(), StandardCharsets.UTF_8);

        try (HttpResponse resp = HttpRequest.post(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .body(formBody)
                .execute()) {

            String body = resp.body();
            if (!resp.isOk()) {
                log.warn("Baidu OCR base64 HTTP status={}, body={}", resp.getStatus(), body);
                return null;
            }

            OcrResponse ocrResp = JsonUtil.fromJson(body, OcrResponse.class);
            if (ocrResp == null || ocrResp.getWordsResult() == null || ocrResp.getWordsResult().isEmpty()) {
                log.warn("Baidu OCR base64 empty result: {}", body);
                return null;
            }

            StringBuilder sb = new StringBuilder();
            for (OcrWord item : ocrResp.getWordsResult()) {
                if (item != null && StrUtil.isNotBlank(item.getWords())) {
                    sb.append(item.getWords().trim());
                }
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("Baidu OCR base64 failed: {}", e.getMessage());
            return null;
        }
    }
}