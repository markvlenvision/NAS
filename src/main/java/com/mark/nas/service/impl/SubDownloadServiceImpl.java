package com.mark.nas.service.impl;

import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.SysConf;
import com.mark.nas.service.SubDownloadService;
import com.mark.nas.service.XunleiSubDownloadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Stream;

/**
 * 描述：字幕下载服务
 *
 * @author markvlenvision
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubDownloadServiceImpl implements SubDownloadService {

    private final SysConfigManager sysConfigManager;

    private final XunleiSubDownloadService xunleiService;


    /**
     * 支持扫描的视频文件后缀集合（小写）
     */
    private static final Set<String> VIDEO_EXTS = Set.of("mp4", "mkv", "avi", "ts", "mov", "wmv", "flv");

    /**
     * 支持识别的外挂字幕文件后缀集合（小写）
     */
    private static final Set<String> SUB_EXTS = Set.of("srt", "templates", "ssa", "vtt", "sub");

    /**
     * 需要跳过的系统目录或非媒体目录关键字（如群晖缩略图目录、回收站）
     */
    private static final Set<String> IGNORE_DIR_KEYWORDS = Set.of("@eaDir", "#recycle", ".DS_Store", "extrathumbs");

    /**
     * 最小正片体积阈值（50MB），用于过滤预告片、样片等小体积干扰文件
     */
    private static final long MIN_VIDEO_SIZE_BYTES = 0L * 1024 * 1024;


    @Override
    public void downloadSubtitle() throws IOException, InterruptedException {

        SysConf config = sysConfigManager.getConfig();
        String movieDir = config.getAppSettings().getMovieDir();
        String tvDir = config.getAppSettings().getTvDir();

        List<Path> movieResult = scanMissingSubtitleVideos(movieDir);
        for (Path path : movieResult) {
            Optional<Path> subPath = xunleiService.downloadSubtitle(path);
            Thread.sleep(3000);
        }

        List<Path> tvResult = scanMissingSubtitleVideos(tvDir);
        for (Path path : tvResult) {
            Optional<Path> subPath = xunleiService.downloadSubtitle(path);
            Thread.sleep(3000);
        }

    }


    /**
     * 扫描指定根目录及子目录，返回所有缺少外挂字幕的视频路径。
     */
    public List<Path> scanMissingSubtitleVideos(String rootDir) throws IOException {

        Path path = Paths.get(rootDir);

        if (!Files.isDirectory(path)) {
            return List.of();
        }

        // 按父目录分组存放：视频列表、已有字幕文件名集合
        Map<Path, List<Path>> dirVideosMap = new LinkedHashMap<>();
        Map<Path, Set<String>> dirSubNamesMap = new HashMap<>();

        // 1. 流式遍历并按目录收集视频与字幕
        collectFilesByDirectory(path, dirVideosMap, dirSubNamesMap);

        // 2. 逐目录比对，筛出没有匹配字幕的视频
        List<Path> missingSubtitleVideos = new ArrayList<>();
        for (Map.Entry<Path, List<Path>> entry : dirVideosMap.entrySet()) {
            Path dir = entry.getKey();
            Set<String> existingSubs = dirSubNamesMap.getOrDefault(dir, Set.of());

            entry.getValue().stream()
                    .filter(video -> !hasMatchingSubtitle(video, existingSubs))
                    .forEach(missingSubtitleVideos::add);
        }

        return missingSubtitleVideos;
    }

    /**
     * 使用 Files.walk 遍历目录，过滤系统目录与隐藏文件，并按父目录归类视频与字幕。
     */
    private void collectFilesByDirectory(Path path,
                                         Map<Path, List<Path>> dirVideosMap,
                                         Map<Path, Set<String>> dirSubNamesMap) throws IOException {
        try (Stream<Path> walkStream = Files.walk(path)) {
            walkStream
                    .filter(Files::isRegularFile)
                    .filter(this::isNotInIgnoredOrHiddenPath)
                    .forEach(file -> classifyFile(file, dirVideosMap, dirSubNamesMap));
        }
    }

    /**
     * 判断路径中是否包含隐藏目录/文件，或群晖等系统保留目录。
     */
    private boolean isNotInIgnoredOrHiddenPath(Path file) {
        for (Path part : file) {
            String name = part.getFileName() != null ? part.getFileName().toString() : "";
            if (name.startsWith(".") || IGNORE_DIR_KEYWORDS.contains(name)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 将普通文件归类为“待检正片视频”或“已有字幕文件名”。
     */
    private void classifyFile(Path file,
                              Map<Path, List<Path>> dirVideosMap,
                              Map<Path, Set<String>> dirSubNamesMap) {
        Path parentDir = file.getParent();
        if (parentDir == null) {
            return;
        }

        String fileName = file.getFileName().toString();
        String ext = getExtension(fileName);

        try {
            if (VIDEO_EXTS.contains(ext) && Files.size(file) >= MIN_VIDEO_SIZE_BYTES) {
                dirVideosMap.computeIfAbsent(parentDir, k -> new ArrayList<>()).add(file);
            } else if (SUB_EXTS.contains(ext)) {
                dirSubNamesMap.computeIfAbsent(parentDir, k -> new HashSet<>())
                        .add(fileName.toLowerCase(Locale.ROOT));
            }
        } catch (IOException ignored) {
            // 单个文件读取大小失败时跳过，不影响整体扫描
        }
    }

    /**
     * 判断当前视频在同级目录下是否已有匹配字幕。
     * 兼容“完全同名（电影.ass）”与“带语言标签（电影.zh.ass / 电影.chs.srt）”两种命名。
     */
    private boolean hasMatchingSubtitle(Path videoPath, Set<String> existingSubNames) {
        if (existingSubNames.isEmpty()) {
            return false;
        }
        String videoBaseLower = getBaseName(videoPath.getFileName().toString()).toLowerCase(Locale.ROOT);

        return existingSubNames.stream()
                .map(this::getBaseName)
                .anyMatch(subBaseLower ->
                        subBaseLower.equals(videoBaseLower) || subBaseLower.startsWith(videoBaseLower + "."));
    }

    /**
     * 获取文件名中最后一个点号之前的主文件名部分。
     */
    private String getBaseName(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    /**
     * 提取小写文件扩展名；若无扩展名或以点号结尾则返回空字符串。
     */
    private String getExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }
}