package com.mark.nas.service.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.mark.nas.entity.xunleiSubtitles.SubtitleCandidate;
import com.mark.nas.entity.xunleiSubtitles.XunleiSubItem;
import com.mark.nas.entity.xunleiSubtitles.XunleiSubResponse;
import com.mark.nas.service.XunleiSubDownloadService;
import com.mark.nas.util.JsonUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 描述：迅雷 CID 字幕下载服务实现（Hutool HttpRequest + JsonUtil）
 * 根据视频文件计算 CID，查询迅雷字幕候选并统一命名为 <视频主文件名>.zh.<后缀> 保存。
 *
 * @author markvlenvision
 */
@Slf4j
@Service
public class XunleiSubDownloadServiceImpl implements XunleiSubDownloadService {

    /**
     * 60KB 阈值（0xF000 = 61440）：小于该体积直接整文件算 SHA-1，否则按三段 20KB（0x5000）采样
     */
    private static final long FULL_HASH_THRESHOLD_BYTES = 0xF000L;

    /**
     * 每次分段采样的字节数（20KB = 20480）
     */
    private static final int SAMPLE_CHUNK_BYTES = 0x5000;

    /**
     * 支持的外挂字幕后缀集合
     */
    private static final Set<String> SUB_EXTS = Set.of("srt", "templates", "ssa", "vtt", "sub");

    private final int timeoutMs = 15000;

    public static void main(String[] args) {
        // 缺字幕测试样本
        Path videoPath = Paths.get("/Users/zhanghanqing/Downloads/疾速追杀：芭蕾杀姬 (2025)/Ballerina.2025.WEBDL-2160p.mkv");
        Optional<Path> subPath = new XunleiSubDownloadServiceImpl().downloadSubtitle(videoPath);

        if (subPath.isEmpty()) {
            log.info("测试结果: {}", subPath);
        }
    }

    /**
     * 为单个视频下载迅雷字幕并保存为 <视频主文件名>.zh.<后缀>。
     *
     * @param videoPath 视频文件路径
     * @return 成功保存后的字幕文件路径；未找到或失败返回 Optional.empty()
     */
    @Override
    public Optional<Path> downloadSubtitle(Path videoPath) {
        if (videoPath == null || !Files.isRegularFile(videoPath)) {
            return Optional.empty();
        }

        try {
            // 1. 计算视频 CID
            String cid = calcCid(videoPath);
            Path parentDirName = videoPath.getParent().getFileName();
            // 2. 查询并解析字幕候选列表
            List<XunleiSubItem> candidates = querySubtitleList(cid);
            if (candidates == null || candidates.isEmpty()) {
                log.info("迅雷字幕未匹配到: {} -> {} [cid={}]", parentDirName, videoPath.getFileName(), cid);
                return Optional.empty();
            }

            // 3. 挑选最佳候选字幕
            Optional<SubtitleCandidate> bestOpt = selectBestCandidate(candidates);
            if (bestOpt.isEmpty()) {
                return Optional.empty();
            }
            SubtitleCandidate best = bestOpt.get();

            // 4. 下载字幕内容
            byte[] subBytes = downloadBytes(best.getDownloadUrl());
            if (subBytes == null || subBytes.length == 0) {
                log.warn("迅雷字幕下载内容为空: {}", best.getDownloadUrl());
                return Optional.empty();
            }


            // 5. 按规范命名落盘
            Path savedPath = saveSubtitle(videoPath, best.getExtension(), subBytes);
            log.info("迅雷字幕下载成功: {} -> {}  [cid={}]", parentDirName, savedPath.getFileName(), cid);
            return Optional.of(savedPath);
        } catch (Exception e) {
            log.warn("迅雷字幕下载失败: {}", videoPath.getFileName(), e);
            return Optional.empty();
        }
    }

    /**
     * 计算视频文件的迅雷 CID（大写十六进制 SHA-1）。
     */
    public String calcCid(Path videoPath) throws Exception {
        long fileSize = Files.size(videoPath);
        MessageDigest digest = MessageDigest.getInstance("SHA-1");

        try (RandomAccessFile raf = new RandomAccessFile(videoPath.toFile(), "r")) {
            if (fileSize < FULL_HASH_THRESHOLD_BYTES) {
                byte[] allBytes = new byte[(int) fileSize];
                raf.readFully(allBytes);
                digest.update(allBytes);
            } else {
                byte[] buffer = new byte[SAMPLE_CHUNK_BYTES];

                // 头部 20KB
                raf.seek(0);
                raf.readFully(buffer);
                digest.update(buffer);

                // 中部（1/3 处）20KB
                raf.seek(fileSize / 3);
                raf.readFully(buffer);
                digest.update(buffer);

                // 尾部 20KB
                raf.seek(fileSize - SAMPLE_CHUNK_BYTES);
                raf.readFully(buffer);
                digest.update(buffer);
            }
        }

        return HexFormat.of().formatHex(digest.digest()).toUpperCase(Locale.ROOT);
    }

    /**
     * 通过 hutool-http 请求迅雷字幕接口，并用 JsonUtil 解析 sublist 数组。
     */
    private List<XunleiSubItem> querySubtitleList(String cid) {
        String baseUrl = "http://sub.xmp.sandai.net:8000";
        String url = baseUrl + "/subxl/" + cid + ".json";
        HttpResponse response = HttpRequest.get(url)
                .timeout(timeoutMs)
                .setFollowRedirects(true)
                .execute();

        if (!response.isOk()) {
            return List.of();
        }

        String body = response.body();
        if (body == null) {
            return List.of();
        }
        String trimmed = body.trim();
        if (!trimmed.startsWith("{")) {
            return List.of();
        }


        //log.info("body:{}", body);

        XunleiSubResponse resp = JsonUtil.fromJson(trimmed, XunleiSubResponse.class);
        if (resp == null || resp.getSublist() == null || resp.getSublist().isEmpty()) {
            return List.of();
        }

        return resp.getSublist().stream()
                .filter(item -> item != null && item.getSurl() != null && !item.getSurl().isBlank())
                .toList();
    }

    /**
     * 从候选中挑选最优字幕（综合语言字段与文件名中文标识、评分、投票数及 ass/ssa 格式）。
     */
    private Optional<SubtitleCandidate> selectBestCandidate(List<XunleiSubItem> list) {
        if (list == null || list.isEmpty()) {
            return Optional.empty();
        }

        String bestUrl = null;
        String bestExt = null;
        double bestScore = -1.0;

        for (XunleiSubItem item : list) {
            if (item == null) {
                continue;
            }
            String surl = item.getSurl();
            if (surl == null || surl.isBlank()) {
                continue;
            }

            String sname = item.getSname() != null ? item.getSname() : "";
            String ext = normalizeExtension(getExtension(sname));


            //字幕评分
            double rateScore = parseRate(item.getRate());

            //热度
            int vote = item.getSvote() != null ? Math.max(item.getSvote(), 0) : 0;
            double voteBonus = Math.min(Math.log10(vote + 1.0), 3.0);

            boolean zhMatch = hasChineseTag(item.getLanguage()) || hasChineseTag(sname);

            double score = rateScore + voteBonus;
            if (zhMatch) {
                score += 10.0;
            }
            if ("templates".equals(ext) || "ssa".equals(ext)) {
                score += 1.0;
            }

            if (score > bestScore) {
                bestScore = score;
                bestUrl = surl;
                bestExt = ext;
            }
        }

        if (bestUrl == null) {
            return Optional.empty();
        }

        SubtitleCandidate candidate = new SubtitleCandidate();
        candidate.setDownloadUrl(bestUrl);
        candidate.setExtension(bestExt);
        return Optional.of(candidate);
    }

    /**
     * 安全解析评分字符串，失败时返回 0.0。
     */
    private double parseRate(String rateStr) {
        if (rateStr == null || rateStr.isBlank()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(rateStr.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /**
     * 判断文本（语言字段或字幕文件名）是否包含中文相关标识。
     */
    private boolean hasChineseTag(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("chs")
                || lower.contains("cht")
                || lower.contains("zh")
                || lower.contains("chinese")
                || text.contains("简")
                || text.contains("繁")
                || text.contains("中");
    }

    /**
     * 通过 hutool-http 下载字幕原始字节。
     */
    private byte[] downloadBytes(String url) {
        HttpResponse response = HttpRequest.get(url)
                .timeout(timeoutMs)
                .setFollowRedirects(true)
                .execute();

        if (!response.isOk()) {
            return null;
        }
        return response.bodyBytes();
    }

    /**
     * 保存字幕为 <视频主文件名>.xunlei.<后缀>。
     */
    private Path saveSubtitle(Path videoPath, String ext, byte[] content) throws IOException {
        Path parentDir = videoPath.getParent();
        if (parentDir != null) {
            Files.createDirectories(parentDir);
        }
        String videoBaseName = getBaseName(videoPath.getFileName().toString());
        String targetFileName = videoBaseName + ".xunlei." + ext;
        Path targetPath = parentDir != null ? parentDir.resolve(targetFileName) : Path.of(targetFileName);

        Files.write(targetPath, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        return targetPath;
    }

    /**
     * 规范化字幕后缀，无法识别时兜底为 srt。
     */
    private String normalizeExtension(String ext) {
        return SUB_EXTS.contains(ext) ? ext : "srt";
    }

    /**
     * 获取不含最后一个扩展名的主文件名。
     */
    private String getBaseName(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    /**
     * 获取小写扩展名。
     */
    private String getExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }
}