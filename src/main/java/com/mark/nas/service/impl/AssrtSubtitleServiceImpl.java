package com.mark.nas.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.*;
import com.mark.nas.entity.Assrt.*;
import com.mark.nas.service.AssrtSubtitleService;
import com.mark.nas.util.FileUtils;
import com.mark.nas.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * - 描述：ASSRT 射手网(伪) 字幕 API 服务实现
 * <p>
 * - @author markvlenvision
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssrtSubtitleServiceImpl implements AssrtSubtitleService {

    private final SysConfigManager sysConfigManager;

    private String baseUrl;

    private String token;

    /**
     * - 一站式方法：为指定视频文件自动匹配并下载同名字幕到同级目录
     * <p>
     * - @param videoPath 本地视频文件完整路径（如 /media/movies/Inception.2010.1080p.mkv）
     */
    @Override
    public Optional<Path> fetchAndSaveForVideo(Path videoPath, String videoName) {

        readConfig();

        if (videoPath == null || !Files.exists(videoPath)) {
            log.warn("视频文件不存在: {}", videoPath);
            return Optional.empty();
        }

        // 1. 前置检查配额（单次完整搜索+下载至少消耗 2 次配额）
        int quota = getRemainingQuota();
        if (quota < 2) {
            log.warn("ASSRT API 剩余配额不足 ({} 次/分钟)，跳过本次任务: {}", quota, videoPath.getFileName());
            return Optional.empty();
        }

        // 2. 搜索最优字幕 ID
        Optional<Integer> bestIdOpt = searchBestSubtitleId(videoName);
        if (bestIdOpt.isEmpty()) {
            log.info("射手字幕未匹配到: {} -> {}", videoPath.getParent().getFileName(), videoPath.getFileName());
            return Optional.empty();
        }

        // 3. 获取详情直链并按视频同名保存（如 Inception.2010.1080p.zh.ass）
        int subId = bestIdOpt.get();
        Path savedPath = downloadAndRename(subId, videoPath);
        log.info("射手字幕下载成功: {} -> {}  [ID={}]", videoPath.getParent().getFileName(), savedPath.getFileName(), subId);

        return Optional.of(savedPath);
    }


    private void readConfig() {
        sysConfigManager.reload();
        SysConf sysConf = sysConfigManager.getConfig();
        if (sysConf == null) {
            throw new IllegalStateException("系统配置读取失败：SysConf 为空");
        }

        Assrt assrt = sysConf.getAssrt();
        if (assrt == null) {
            throw new IllegalStateException("系统配置缺少 assrt 节点");
        }

        String baseUrlStr = assrt.getBaseUrl();
        String tokenStr = assrt.getToken();

        if (isBlank(baseUrlStr)) {
            throw new IllegalArgumentException("配置项 assrt.baseUrl 不能为空");
        }
        if (isBlank(tokenStr)) {
            throw new IllegalArgumentException("配置项 assrt.token 不能为空");
        }

        this.baseUrl = baseUrlStr;
        this.token = tokenStr;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * - 描述: 查询当前每分钟剩余配额 (/v1/user/quota)
     * <p>
     * - @param :
     * - @return int
     * - @Author 你的名字
     * - @Date 2026/12/15 20:10
     */
    @Override
    public int getRemainingQuota() {
        AssrtResponse resp = sendGet("/user/quota", null);
        return Optional.ofNullable(resp.getUser())
                .map(AssrtUserQuota::getQuota)
                .orElse(0);
    }

    /**
     * - 描述: 搜索并按【非机翻 > 双语 > 评分 > 语言 > 格式】策略筛选最优字幕 ID (/v1/sub/search)
     * <p>
     * - @param videoFileName :
     * - @return java.util.Optional<java.lang.Integer>
     * - @Author 你的名字
     * - @Date 2026/12/15 20:04
     */
    @Override
    public Optional<Integer> searchBestSubtitleId(String videoFileName) {
        String nameWithoutExt = FileUtil.mainName(videoFileName);
        if (StrUtil.length(nameWithoutExt) < 3) {
            log.warn("视频文件名过短（<3字符），跳过搜索: {}", videoFileName);
            return Optional.empty();
        }

        String encodedQuery = URLEncoder.encode(nameWithoutExt, StandardCharsets.UTF_8);
        String queryParams = String.format("q=%s&pos=0&cnt=15&no_muxer=1&filelist=1", encodedQuery);

        AssrtResponse resp = sendGet("/sub/search", queryParams);
        List<AssrtSubItem> subs = Optional.ofNullable(resp.getSub())
                .map(AssrtSubData::getSubs)
                .orElse(List.of());

        if (subs.isEmpty()) {
            return Optional.empty();
        }

        AssrtSubItem bestItem = null;
        int bestBilingualPriority = -1;
        int bestVoteScore = -1;
        int bestLangPriority = -1;
        int bestFormatPriority = -1;

        for (AssrtSubItem item : subs) {
            // 1. 排除机翻字幕（vote_machine_translate 字段存在即代表被标记为机翻）
            if (item.getVoteMachineTranslate() != null) {
                continue;
            }

            int bilingualPriority = resolveBilingualFilePriority(item);
            int voteScore = item.getVoteScore() != null ? item.getVoteScore() : 0;
            int langPriority = resolveLanguagePriority(item);
            int formatPriority = resolveFormatPriority(item.getSubtype());

            // 2. 按【filelist含chs&eng/简体&英文 > 评分 > 语言 > 格式】逐级比较选出最优项
            boolean isBetter = false;
            if (bestItem == null) {
                isBetter = true;
            } else if (bilingualPriority != bestBilingualPriority) {
                isBetter = bilingualPriority > bestBilingualPriority;
            } else if (voteScore != bestVoteScore) {
                isBetter = voteScore > bestVoteScore;
            } else if (langPriority != bestLangPriority) {
                isBetter = langPriority > bestLangPriority;
            } else if (formatPriority != bestFormatPriority) {
                isBetter = formatPriority > bestFormatPriority;
            }

            if (isBetter) {
                bestItem = item;
                bestBilingualPriority = bilingualPriority;
                bestVoteScore = voteScore;
                bestLangPriority = langPriority;
                bestFormatPriority = formatPriority;
            }
        }

        if (bestItem == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(bestItem.getId());
    }


    private int resolveBilingualFilePriority(AssrtSubItem item) {
        List<AssrtSubFile> filelist = item.getFilelist();
        if (filelist == null || filelist.isEmpty()) {
            return 0;
        }
        for (AssrtSubFile entry : filelist) {
            if (entry == null || entry.getFileName() == null) {
                continue;
            }
            String f = entry.getFileName().toLowerCase(Locale.ROOT);
            if (f.contains("chs&eng") || f.contains("简体&英文")) {
                return 1;
            }
        }
        return 0;
    }

    /**
     * - 描述: 获取详情直链并保存到视频同级目录，自动按视频基名重命名 (/v1/sub/detail)
     * <p>
     * - @param subId     :
     * - @param videoPath :
     * - @return java.nio.file.Path
     * - @Author 你的名字
     * - @Date 2026/12/15 20:10
     */
    @Override
    public Path downloadAndRename(int subId, Path videoPath) {
        AssrtResponse resp = sendGet("/sub/detail", "id=" + subId);
        List<AssrtSubItem> subs = Optional.ofNullable(resp.getSub())
                .map(AssrtSubData::getSubs)
                .orElse(List.of());

        if (subs.isEmpty()) {
            throw new IllegalStateException("字幕详情为空, id=" + subId);
        }

        AssrtSubItem detail = subs.get(0);
        String downloadUrl = null;
        String remoteFileName = null;

        // 当外层文件不是压缩包时，才从 filelist 提取单文件直链 (onthefly)
        boolean isArchive = FileUtils.isArchiveExtension(FileUtil.extName(detail.getFilename()));
        if (!isArchive && detail.getFilelist() != null) {
            for (AssrtSubFile fileObj : detail.getFilelist()) {
                String fName = fileObj.getFileName();
                String fUrl = fileObj.getUrl();
                if (StrUtil.isBlank(fName) || StrUtil.isBlank(fUrl)) {
                    continue;
                }
                String lowerName = fName.toLowerCase();
                if (lowerName.endsWith(".ass") || lowerName.endsWith(".srt") || lowerName.endsWith(".ssa")) {
                    remoteFileName = fName;
                    downloadUrl = fUrl;
                    if (StrUtil.containsAnyIgnoreCase(lowerName, "chs", "sc", "简体", "双语")) {
                        break;
                    }
                }
            }
        }

        // 若是压缩包或无单文件直链，则直接下载外层文件
        if (StrUtil.isBlank(downloadUrl)) {
            downloadUrl = detail.getUrl();
            remoteFileName = detail.getFilename();
        }

        if (StrUtil.isBlank(downloadUrl)) {
            throw new IllegalStateException("未获取到有效下载直链, id=" + subId);
        }

        String videoBaseName = FileUtil.mainName(videoPath.getFileName().toString());
        String ext = FileUtil.extName(remoteFileName);
        String dotExt = StrUtil.isNotBlank(ext) ? "." + ext : "";
        Path parentDir = videoPath.getParent();

        // 1. 如果是压缩包：先下载到临时文件 -> 解压 -> 提取最优字幕重命名 -> 清理临时文件
        if (FileUtils.isArchiveExtension(ext)) {
            Path tempArchive = parentDir.resolve(videoBaseName + "_tmp_" + subId + dotExt);
            try {
                HttpUtil.downloadFile(downloadUrl, tempArchive.toFile(), 30_000);
                return FileUtils.extractBestSubtitleFromArchive(tempArchive, parentDir, videoBaseName,"assrt");
            } finally {
                FileUtil.del(tempArchive.toFile());
            }
        }

        // 2. 如果是单条字幕文件：直接下载并重命名
        String finalFileName = isSubtitleExtension(dotExt)
                ? videoBaseName + ".assrt" + dotExt
                : videoBaseName + dotExt;
        Path targetPath = parentDir.resolve(finalFileName);

        HttpUtil.downloadFile(downloadUrl, targetPath.toFile(), 30_000);
        return targetPath;
    }



    /**
     - 描述: 统一 GET 请求封装（Hutool HttpRequest + JsonUtil 反序列化 + 30900 限流自动退避）
     *
     - @Author 你的名字
     - @Date 2026/12/15 20:11
     - @param endpoint :
     - @param queryString :
     - @return com.mark.nas.service.impl.AssrtSubtitleServiceImpl.AssrtResponse
     */
    /**
     * - 统一 GET 请求入口：负责限流重试与异常抛出
     */
    private AssrtResponse sendGet(String endpoint, String queryString) {
        String fullUrl = StrUtil.isBlank(queryString) ? baseUrl + endpoint : baseUrl + endpoint + "?" + queryString;
        int maxRetries = 2;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            AssrtResponse resp = executeSingleGet(fullUrl);
            int status = (resp != null && resp.getStatus() != null) ? resp.getStatus() : -1;

            if (status == 0) {
                return resp;
            }

            if (status == 30900 && attempt < maxRetries) {
                log.warn("触发 ASSRT 配额限制 (30900)，第 {}/{} 次重试，等待 60 秒...", attempt + 1, maxRetries);
                try {
                    Thread.sleep(60_000L);
                    continue;
                } catch (InterruptedException e) {
                    log.error("ASSRT API 请求等待被中断", e);
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("ASSRT API 请求等待被中断", e);
                }
            }

            String errMsg = (resp != null && StrUtil.isNotBlank(resp.getErrmsg())) ? resp.getErrmsg() : "未知错误";
            throw new IllegalStateException("ASSRT API 业务错误 [" + status + "]: " + errMsg);
        }

        throw new IllegalStateException("ASSRT API 配额超限且重试失败 (30900)");
    }

    /**
     * - 执行单次 HTTP GET 请求并反序列化响应体
     */
    private AssrtResponse executeSingleGet(String fullUrl) {
        try (HttpResponse response = HttpRequest.get(fullUrl)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .timeout(15_000)
                .execute()) {
            //log.warn(response.body());
            return JsonUtil.fromJson(response.body(), AssrtResponse.class);
        }
    }

    private int resolveLanguagePriority(AssrtSubItem item) {
        Map<String, Boolean> langList = Optional.ofNullable(item.getLang())
                .map(AssrtLangInfo::getLanglist)
                .orElse(Map.of());
        if (Boolean.TRUE.equals(langList.get("langdou"))) return 3; // 双语
        if (Boolean.TRUE.equals(langList.get("langchs"))) return 2; // 简体中文
        if (Boolean.TRUE.equals(langList.get("langcht"))) return 1; // 繁体中文
        return 0;
    }

    private int resolveFormatPriority(String subtype) {
        if (StrUtil.isBlank(subtype)) return 0;
        String upper = subtype.toUpperCase();
        if (upper.contains("ASS") || upper.contains("SSA")) return 2;
        if (upper.contains("SRT") || upper.contains("SUBRIP")) return 1;
        return 0;
    }

    private boolean isSubtitleExtension(String dotExt) {
        return StrUtil.equalsAnyIgnoreCase(dotExt, ".ass", ".srt", ".ssa");
    }

}