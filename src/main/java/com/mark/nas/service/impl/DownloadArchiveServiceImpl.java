package com.mark.nas.service.impl;

import com.mark.nas.config.SysConfigManager;
import com.mark.nas.entity.SysConf;
import com.mark.nas.entity.AppSettings;
import com.mark.nas.entity.Tmdb;
import com.mark.nas.entity.response.VideoInfo;
import com.mark.nas.service.*;
import com.mark.nas.util.EnTime;
import com.mark.nas.util.FileUtils;
import com.mark.nas.util.JsonUtil;
import com.sun.management.OperatingSystemMXBean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import uk.co.conoregan.themoviedbapi.TmdbApi;
import uk.co.conoregan.themoviedbapi.TmdbSearch;
import uk.co.conoregan.themoviedbapi.model.core.MovieResultsPage;
import uk.co.conoregan.themoviedbapi.model.core.TvSeriesResultsPage;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.mark.nas.util.ConstantUtil.DEV;
import static com.mark.nas.util.ConstantUtil.PROD;

/**
 * 描述：
 *
 * @author markvlenvision
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DownloadArchiveServiceImpl implements DownloadArchiveService {

    @Value("${spring.profiles.active}")
    private String active;

    private final XunleiSubDownloadService xunleiService;
    private final AssrtSubtitleService assrtService;
    private final SrtToAssService srtToAssService;
    private final AssFormatService assFormatService;
    private final ZimukuService zimukuService;

    private final SysConfigManager sysConfigManager;


    private final Map<String, EnTime> pathMap = new HashMap<>(16);

    private static final Pattern HIDE_FILE = Pattern.compile("^\\.(.)*(.xml|.torrent|.js|DS_Store)$");

    private List<String> deleteTextList;

    private String tmdbApiToken;
    private String downloadDir;

    private String tvDir;
    private String movieDir;

    private Double cpuUsage;
    private Double cpuUsageValue;

    private boolean firstStart = true;

    private static final OperatingSystemMXBean OS_BEAN =
            (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();


    @Override
    public void startTask(String triggerSource) {
        //获取系统cpu使用率
        cpuUsage = OS_BEAN.getCpuLoad();

        //firstStart 为了防止无意义且频繁的读取 sys.prod.conf 配置文件,cpuUsage首次读取为:0
        //首次启动读取一次，之后cpu使用率触发后才读取。
        if (firstStart) {
            scanDownloadDirectory(triggerSource);
        } else {
            if (cpuUsage >= cpuUsageValue && cpuUsage <= 0.95) {
                scanDownloadDirectory(triggerSource);
            }
        }

        firstStart = false;
    }


    public void scanDownloadDirectory(String triggerSource) {

        log.info("");
        log.info("---------------------------[{}开始]---------------------------", triggerSource);

        //读区配置文件
        readConfig();

        double cpuUsagePercent = Math.round(cpuUsage * 10000.0) / 100.0;
        double cpuUsageValuePercent = Math.round(cpuUsageValue * 10000.0) / 100.0;


        if (firstStart) {
            log.info("启动首次扫描任务，CPU使用率:{}%", cpuUsagePercent);
        } else {
            log.info("CPU使用率:{}% >= {}%，触发扫描任务", cpuUsagePercent, cpuUsageValuePercent);
        }


        List<File> videoFileList = new ArrayList<>();

        //扫描视频文件
        scanVideoFiles(downloadDir, videoFileList);
        if (CollectionUtils.isEmpty(videoFileList)) {
            log.info("下载目录暂无文件，任务结束");
        }

        for (File file : videoFileList) {
            log.info("");

            //文件名称
            String fileName = file.getName();

            //去除多余字符
            fileName = removeUnwantedText(fileName);

            VideoInfo videoInfo = new VideoInfo(fileName);

            TmdbSearch tmdbSearch = createTmdbSearch(tmdbApiToken);

            if (videoInfo.getEnTitle() != null && !videoInfo.getEnTitle().isBlank()) {
                if (videoInfo.getIsMovie() && videoInfo.getYear() != null && !videoInfo.getYear().isBlank()) {
                    MovieResultsPage movies = null;
                    try {
                        movies = tmdbSearch.searchMovie(videoInfo.getEnTitle(), true, "zh-CN", videoInfo.getYear(), 1, "CN", videoInfo.getYear());
                    } catch (Exception e) {
                        log.error("TMDB searchMovie ERROR:", e);
                        throw new RuntimeException(e);
                    }

                    if (movies.getTotalResults() > 0) {
                        String zhTitle = movies.getResults().getFirst().getTitle();

                        videoInfo.setZhTitle(zhTitle);
                        videoInfo.setFolderName(formatWithYear(zhTitle, videoInfo.getYear()));

                        String strip = videoInfo.getTitle().replace(zhTitle, "").strip();
                        if (!strip.isEmpty()) {
                            videoInfo.setTitle(strip);
                        }
                    }

                } else {
                    TvSeriesResultsPage tvSeries = null;
                    try {
                        tvSeries = tmdbSearch.searchTv(videoInfo.getEnTitle(), null, true, "zh-CN", 1, null);
                    } catch (Exception e) {
                        log.error("TMDB searchTv ERROR:", e);
                        throw new RuntimeException(e);
                    }
                    if (tvSeries.getTotalResults() > 0) {
                        String zhTitle = tvSeries.getResults().getFirst().getName();

                        videoInfo.setZhTitle(zhTitle);
                        videoInfo.setFolderName(formatWithYear(zhTitle, videoInfo.getYear()));
                    }
                }
            }

            //log.info("videoInfo:{}", JsonUtil.toJson(videoInfo));

            if ("".equals(videoInfo.getTitle()) && "".equals(videoInfo.getFolderName())) {
                log.error("影片出错：{}", JsonUtil.toJson(videoInfo));
                continue;
            }

            Optional<Path> targetPath = moveAndRenameVideo(videoInfo, file);

            //移动成功就下载字幕
            if (targetPath.isPresent()) {
                videoInfo.setSavePath(targetPath.get().getParent());
                downloadSub(videoInfo, targetPath.get());
            }
        }
        deleteFolder();

        log.info("---------------------------[{}完成]---------------------------", triggerSource);
        log.info("");
    }

    protected TmdbSearch createTmdbSearch(String token) {
        return new TmdbApi(token).getSearch();
    }


    private String formatWithYear(String baseName, String year) {
        return baseName + (year == null ? "" : " (" + year + ")");
    }


    private void readConfig() {
        sysConfigManager.reload();
        SysConf sysConf = sysConfigManager.getConfig();
        if (sysConf == null) {
            throw new IllegalStateException("系统配置读取失败：SysConf 为空");
        }

        AppSettings appSettings = sysConf.getAppSettings();
        if (appSettings == null) {
            throw new IllegalStateException("系统配置缺少 appSettings 节点");
        }

        Tmdb tmdb = sysConf.getTmdb();
        if (tmdb == null) {
            throw new IllegalStateException("系统配置缺少 tmdb 节点");
        }

        Double cpuThreshold = appSettings.getCpuUsageValue();
        List<String> deleteTexts = appSettings.getDeleteText();
        String token = tmdb.getToken();
        String downloadPath = appSettings.getDownloadDir();
        String tvPath = appSettings.getTvDir();
        String moviePath = appSettings.getMovieDir();

        if (cpuThreshold == null) {
            throw new IllegalArgumentException("配置项 appSettings.cpuUsageValue 不能为空");
        }
        if (deleteTexts == null || deleteTexts.isEmpty()) {
            throw new IllegalArgumentException("配置项 appSettings.deleteText 不能为空");
        }
        if (FileUtils.isBlank(token)) {
            throw new IllegalArgumentException("配置项 tmdb.token 不能为空");
        }
        if (FileUtils.isBlank(downloadPath)) {
            throw new IllegalArgumentException("配置项 appSettings.downloadDir 不能为空");
        }
        if (FileUtils.isBlank(tvPath)) {
            throw new IllegalArgumentException("配置项 appSettings.tvDir 不能为空");
        }
        if (FileUtils.isBlank(moviePath)) {
            throw new IllegalArgumentException("配置项 appSettings.movieDir 不能为空");
        }

        this.cpuUsageValue = cpuThreshold;
        this.deleteTextList = deleteTexts;
        this.tmdbApiToken = token.trim();
        this.downloadDir = downloadPath.trim();
        this.tvDir = tvPath.trim();
        this.movieDir = moviePath.trim();
    }


    private void deleteFolder() {
        if (CollectionUtils.isEmpty(pathMap)) {
            return;
        }

        if (DEV.equals(active)) {
            log.warn("测试环境，不删除文件夹");
            return;
        }

        EnTime enTime = new EnTime();
        for (Map.Entry<String, EnTime> entry : pathMap.entrySet()) {
            String path = entry.getKey();
            File[] files = new File(path).listFiles();

            if (null == files || files.length == 0) {
                EnTime downloadTime = entry.getValue();
                int second = Math.toIntExact(enTime.minus(downloadTime.getTimestamp()).getTimestamp()) / 1000;
                if (second > 300) {
                    if (new File(path).delete()) {
                        pathMap.remove(path);
                        log.info("删除文件夹:{}", path);
                    }
                }
            } else {
                for (File file : files) {
                    String fileName = file.getName();
                    Matcher matcher = HIDE_FILE.matcher(fileName);
                    if (matcher.find()) {
                        file.delete();
                    }
                }
            }
        }
    }

    /**
     * 移动并重命名视频文件。
     *
     * @return 移动成功返回目标文件路径；DEV 环境下跳过操作返回 {@link Optional#empty()}
     */
    private Optional<Path> moveAndRenameVideo(VideoInfo videoInfo, File file) {


        boolean isTv = Boolean.TRUE.equals(videoInfo.getIsTv());
        Path targetDir = isTv
                ? Path.of(tvDir, videoInfo.getFolderName(), "Season " + videoInfo.getSeason())
                : Path.of(movieDir, videoInfo.getFolderName());

        Path source = file.toPath();
        Path target = targetDir.resolve(isTv ? videoInfo.getTvName() : videoInfo.getMovieName());

        try {
            Files.createDirectories(targetDir);

            if (PROD.equals(active)) {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
                log.info("移动成功: {}", target);
            }

            try {
                Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rwxrw-rw-"));
            } catch (UnsupportedOperationException | IOException e) {
                log.warn("设置文件权限失败: {}", target);
            }

            Path parent = source.getParent();
            Path downloadRoot = Path.of(downloadDir).toAbsolutePath().normalize();
            if (parent != null && !parent.toAbsolutePath().normalize().equals(downloadRoot)) {
                pathMap.put(parent.toString(), new EnTime());
            }

            return Optional.of(target);
        } catch (IOException e) {
            log.error("移动视频失败: {} -> {}", source, target, e);
            throw new UncheckedIOException("移动视频失败: " + source, e);
        }
    }


    private void downloadSub(VideoInfo videoInfo, Path targetPath) {

        String videoName = StringUtils.hasLength(videoInfo.getZhTitle()) ? videoInfo.getZhTitle() : videoInfo.getTitle();

        // 1. 迅雷、射手网都尝试下载，收集所有有效字幕文件（去重）
        List<Path> downloadedSubs = new ArrayList<>();


        //迅雷字幕
        try {
            xunleiService.downloadSubtitle(targetPath).ifPresent(downloadedSubs::add);
        } catch (Exception e) {
            log.error("迅雷下载字幕失败：videoPath={}, videoName={}", targetPath, videoName, e);
        }

        //射手字幕
        try {
            assrtService.fetchAndSaveForVideo(targetPath, videoName).ifPresent(downloadedSubs::add);
        } catch (Exception e) {
            log.error("射手下载字幕失败：videoPath={}, videoName={}", targetPath, videoName, e);
        }


        //字幕库
        try {
            if (videoInfo.getIsMovie()) {
                String keywords = videoInfo.getFolderName().replace("(", "").replace(")", "");
                zimukuService.downloadSubtitles(keywords, videoInfo, targetPath).ifPresent(downloadedSubs::add);
            }
        } catch (Exception e) {
            log.error("字幕库下载字幕失败：videoPath={}, videoName={}", targetPath, videoName, e);
        }

        // 2. 对下载到的每个字幕文件逐一处理：SRT 转 ASS，ASS 统一格式
        for (Path subFile : downloadedSubs) {
            if (!Files.isRegularFile(subFile)) {
                continue;
            }

            String fileName = subFile.getFileName().toString();
            String lowerName = fileName.toLowerCase(Locale.ROOT);
            int dot = fileName.lastIndexOf('.');
            String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
            Path parentDir = subFile.getParent();

            if (lowerName.endsWith(".srt")) {
                Path assPath = parentDir != null
                        ? parentDir.resolve(baseName + ".ass")
                        : Path.of(baseName + ".ass");
                try {
                    srtToAssService.convert(subFile, assPath, baseName);
                    Files.deleteIfExists(subFile);
                } catch (Exception e) {
                    log.error("转换字幕失败：{}", subFile, e);
                }
            } else if (lowerName.endsWith(".ass") || lowerName.endsWith(".ssa")) {
                try {
                    assFormatService.format(subFile, subFile, fileName);
                    //Files.deleteIfExists(subFile);
                } catch (Exception e) {
                    log.error("ass字幕格式化失败：{}", subFile, e);
                }
            }
        }
    }


    private String removeUnwantedText(String fileName) {
        if (fileName == null || CollectionUtils.isEmpty(deleteTextList)) {
            return fileName;
        }
        String result = fileName;
        for (String textToRemove : deleteTextList) {
            if (StringUtils.hasLength(textToRemove)) {
                result = result.replace(textToRemove, "");
            }
        }
        return result;
    }


    public void scanVideoFiles(String directory, List<File> videoFileList) {
        List<File> subFiles = listFiles(directory);

        for (File file : subFiles) {

            if (file.isDirectory()) {
                //是文件夹
                scanVideoFiles(file.getAbsolutePath(), videoFileList);
            } else if (FileUtils.isVideoFile(file.getName())) {
                videoFileList.add(file);
            }
        }
    }


    public List<File> listFiles(String directory) {

        List<File> fileList = new ArrayList<>();

        // 获取Download目录下的所有文件或文件夹
        File[] files = new File(directory).listFiles();

        if (null != files) {
            fileList = Arrays.asList(files);
        }

        return fileList;
    }


    private void runCommand(String cmd) {
        try {
            Process process = Runtime.getRuntime().exec(cmd);
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            StringBuilder buffer = new StringBuilder();
            while ((line = reader.readLine()) != null) {
                buffer.append(line);
            }
        } catch (Exception e) {
            log.error("exect error:", e);
        }
    }

}