package com.mark.nas.entity.response;

import com.mark.nas.util.FileUtils;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author zhanghanqing
 */
@NoArgsConstructor
@Data
public class VideoInfo {

    /**
     * 标题
     */
    private String title;

    private Path savePath;
    /**
     * 识别名称（文件名中识别出的名称，可用自定义识别词替换）
     */
    //private String name;


    /**
     * 英文标题
     */
    private String enTitle;
    private String zhTitle;
    /**
     * 原语种标题
     */
    private String originalTitle;
    /**
     * 原文件名
     */
    private String originalName;
    /**
     * 年份
     */
    private String year;
    /**
     * 版本(Bluray/WEB-DL等)
     */
    private String edition;
    /**
     * 分辨率(1080p/4k等)
     */
    private String resolution;
    /**
     * 视频编码
     */
    private String videoCodec;
    /**
     * 音频编码及声道
     */
    private String audioCodec;
    /**
     * TMDB的ID
     */
    private String tmdbId;
    /**
     * part1/disc1/dvd1
     */
    private String part;
    /**
     * 制作组/字幕组
     */
    private String releaseGroup;
    /**
     * 季数
     */
    private Integer season;
    /**
     * 集数
     */
    private Integer episode;
    /**
     * 集标题
     */
    private String episodeTitle;
    /**
     * 剧集SxxExx
     */
    private String seasonEpisode;

    /**
     * folderName
     */
    private String folderName;

    /*
     *文件后缀
     */
    private String fileSuffix;

    /**
     * otherInfo
     */
    private String otherInfo;
    /**
     * isTv
     */
    private Boolean isTv;
    /**
     * isMovie
     */
    private Boolean isMovie;

    private static final Pattern EDITION = Pattern.compile("(Blu-Ray|BluRay|Remux|WEB-DL|WEBDL|WEBRip|BDRip|BRRip|DVDRip|HDTV|WEB)", Pattern.CASE_INSENSITIVE);
    private static final Pattern RESOLUTION = Pattern.compile("(720p|1080p|2160p)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_CODEC = Pattern.compile("(X264|X.264|H264|H.264|X265|X.265|H265|H.265)");
    private static final Pattern AUDIO_CODEC = Pattern.compile("TrueHD.7.1.Atmos|DTS-HD.MA.7.1|DD5.1|DDP5.1|DDP5.1.Atmos|AAC.5.1|AAC2.0|DTS-HD.MA.5.1");
    private static final Pattern RELEASE_GROUP = Pattern.compile("(FLUX|HDSWEB|CM|CTRLTV|RiGHTNOW|RARBG|SWTYBLZ|DVSUX|NOGRP|SPiDERHAM|EATDIK|FGT|EVO|FraMeSToR|SLOT|HDWinG)");

    private static final Pattern EXPLICIT_TV_MARKER = Pattern.compile(
            "(第\\s*[0-9]{1,2}\\s*集|第\\s*(?:[0-9]{1,2}|[一二三四五六七八九十百]+)\\s*季|S[0-9]{1,2}E[0-9]{1,2}|\\b(?:EP|E)[0-9]{1,2}\\b|\\([0-9]{1,2}\\)|（[0-9]{1,2}）)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TV_FORMAT = Pattern.compile(
            "(第([0-9]{1,2})集|S([0-9]{1,2})E([0-9]{1,2})|(?:EP|E)([0-9]{1,2})(?=\\b|\\.|_|\\s|-|$)|\\(([0-9]{1,2})\\)|（([0-9]{1,2})）|_([0-9]{1,2})(?=\\.|\\s|$))",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern YEAR = Pattern.compile(
            "(?:^|[\\s._\\-(\\[（])((?:19|20)\\d{2})(?=$|[\\s._\\-)\\]）])"
    );

    private static final Pattern PURE_YEAR = Pattern.compile("(19|20)\\d{2}");

    private static final Pattern CN_NUMBER = Pattern.compile("(一|二|三|四|五|六|七|八|九|十|十一|十二)");

    private static final Pattern CN_SEASON = Pattern.compile("第(([0-9]{1,2})|(一|二|三|四|五|六|七|八|九|十|十一|十二))季");

    private static final Pattern CN_EPISODE = Pattern.compile(
            "(?:第([0-9]{1,2})集|[（(]([0-9]{1,2})[）)]|_?([0-9]{1,2}))"
    );

    private static final Pattern EN_EPISODE = Pattern.compile(
            "^(?:S([0-9]{1,2})E([0-9]{1,2})|(?:EP|E)([0-9]{1,2}))$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, Integer> CN_NUM_MAP = new HashMap<>(16);

    static {
        CN_NUM_MAP.put("一", 1);
        CN_NUM_MAP.put("二", 2);
        CN_NUM_MAP.put("三", 3);
        CN_NUM_MAP.put("四", 4);
        CN_NUM_MAP.put("五", 5);
        CN_NUM_MAP.put("六", 6);
        CN_NUM_MAP.put("七", 7);
        CN_NUM_MAP.put("八", 8);
        CN_NUM_MAP.put("九", 9);
        CN_NUM_MAP.put("十", 10);
        CN_NUM_MAP.put("十一", 11);
        CN_NUM_MAP.put("十二", 12);
    }

    public VideoInfo(String videoName) {
        // 去除后缀
        String suffix = FileUtils.extractVideoSuffix(videoName);
        this.fileSuffix = suffix != null ? suffix : "";
        videoName = suffix != null
                ? videoName.substring(0, videoName.length() - suffix.length())
                : videoName;

        this.edition = extractFirst(EDITION, videoName, group -> group.replace("-", ""));
        this.resolution = extractFirst(RESOLUTION, videoName, null);
        this.videoCodec = extractFirst(VIDEO_CODEC, videoName, null);
        this.audioCodec = extractFirst(AUDIO_CODEC, videoName, null);
        this.releaseGroup = extractFirst(RELEASE_GROUP, videoName, null);

        this.originalName = videoName;
        this.year = extractLastYear(videoName);

        parseTvInfo(videoName);

        if (null == this.isMovie) {
            parseMovieInfo(videoName);
        }

        this.enTitle = this.title;
    }

    private String extractLastYear(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        Matcher m = YEAR.matcher(text);
        String matched = null;
        while (m.find()) {
            matched = m.group(1);
        }
        return matched;
    }

    @FunctionalInterface
    private interface GroupMapper {
        String map(String matched);
    }

    private String extractFirst(Pattern pattern, String text, GroupMapper mapper) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) {
            return null;
        }
        String group = m.group();
        return mapper != null ? mapper.map(group) : group;
    }

    private static final Pattern BOUNDARY_SYMBOLS = Pattern.compile("^[\\s_\\-.]+|[\\s_\\-.]+$");

    public void setTitle(String title) {
        if (!StringUtils.hasText(title)) {
            this.title = title;
            return;
        }

        // 1. 剥离中文季信息（如“第一季”、“第2季”）并清理首尾残余分隔符
        String cleaned = CN_SEASON.matcher(title).replaceAll("");
        cleaned = BOUNDARY_SYMBOLS.matcher(cleaned).replaceAll("");

        // 2. 含中文字符（或仅英文）处理：英文单词首字母大写，中文保留原样
        this.title = capitalizeEnglishWords(cleaned);
    }

    private String capitalizeEnglishWords(String text) {
        if (!StringUtils.hasText(text)) {
            return text;
        }
        String[] words = text.toLowerCase(Locale.ROOT).split("\\s+");
        StringBuilder sb = new StringBuilder(text.length());
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            char first = word.charAt(0);
            if (first >= 'a' && first <= 'z') {
                sb.append(Character.toUpperCase(first)).append(word, 1, word.length());
            } else {
                sb.append(word);
            }
        }
        return sb.toString();
    }

    private void parseMovieInfo(String movieName) {
        Matcher m = YEAR.matcher(movieName);
        int lastStart = -1;
        while (m.find()) {
            lastStart = m.start();
        }

        if (lastStart >= 0) {
            String rawTitle = movieName.substring(0, lastStart)
                    .replace('.', ' ')
                    .replace('_', ' ')
                    .replaceAll("[\\s\\-(\\[（]+$", "")
                    .trim();
            setTitle(rawTitle);
            this.folderName = formatWithYear(this.title);
        } else {
            this.title = movieName;
            this.folderName = movieName;
        }

        this.isTv = false;
        this.isMovie = true;
    }

    private boolean looksLikeMovieWithoutSeasonEpisode(String videoName) {
        boolean hasExplicitTvMarker = EXPLICIT_TV_MARKER.matcher(videoName).find();
        return !hasExplicitTvMarker && RESOLUTION.matcher(videoName).find();
    }

    private void parseTvInfo(String videoName) {
        if (looksLikeMovieWithoutSeasonEpisode(videoName)) {
            return;
        }

        Matcher m = TV_FORMAT.matcher(videoName);
        if (m.find()) {
            String group = m.group();

            String[] split = videoName.split(Pattern.quote(group));

            if (split.length > 0) {
                String prefix = split[0];
                if (null != this.year && prefix.contains(this.year)) {
                    prefix = prefix.substring(0, prefix.indexOf(this.year));
                }
                setTitle(prefix.replace('.', ' ').replace('_', ' ').replaceAll("[\\s\\-(\\[（]+$", "").trim());
            }

            // 解析季 和 集
            Map<String, Integer> episodeMap = parseEpisode(videoName, group);
            this.season = episodeMap.get("season");
            this.episode = episodeMap.get("episode");

            // 文件夹名：xxxx (2023)
            this.folderName = formatWithYear(this.title);

            this.isTv = true;
            this.isMovie = false;
        }
    }

    private Map<String, Integer> parseEpisode(String videoName, String group) {
        Map<String, Integer> episodeMap = new HashMap<>(16);
        episodeMap.put("season", 1);

        // 识别季（第1季、第01季、第一季）
        Matcher seasonMatcher = CN_SEASON.matcher(videoName);
        if (seasonMatcher.find()) {
            String arabicSeason = seasonMatcher.group(2);
            String cnSeason = seasonMatcher.group(3);
            if (arabicSeason != null) {
                episodeMap.put("season", Integer.valueOf(arabicSeason));
            } else if (cnSeason != null && CN_NUM_MAP.containsKey(cnSeason)) {
                episodeMap.put("season", CN_NUM_MAP.get(cnSeason));
            }
        }

        // 识别集（SxxExx / EPxx / Exx）
        Matcher enMatcher = EN_EPISODE.matcher(group);
        if (enMatcher.find()) {
            if (enMatcher.group(1) != null && enMatcher.group(2) != null) {
                episodeMap.put("season", Integer.valueOf(enMatcher.group(1)));
                episodeMap.put("episode", Integer.valueOf(enMatcher.group(2)));
            } else if (enMatcher.group(3) != null) {
                episodeMap.put("episode", Integer.valueOf(enMatcher.group(3)));
            }
            return episodeMap;
        }

        // 识别集（第1集、(1)、（01）、_01 或 纯数字集数）
        Matcher cnMatcher = CN_EPISODE.matcher(group);
        if (cnMatcher.find()) {
            for (int i = 1; i <= cnMatcher.groupCount(); i++) {
                if (cnMatcher.group(i) != null) {
                    episodeMap.put("episode", Integer.valueOf(cnMatcher.group(i)));
                }
            }
        }

        return episodeMap;
    }

    private String formatWithYear(String baseName) {
        String cleanBase = baseName == null ? "" : baseName.trim();
        if (!StringUtils.hasText(this.year)) {
            return cleanBase;
        }
        Matcher m = PURE_YEAR.matcher(this.year);
        if (!m.find()) {
            return cleanBase;
        }
        String cleanYear = m.group();
        String suffix = " (" + cleanYear + ")";
        if (cleanBase.endsWith(suffix) || cleanBase.endsWith("（" + cleanYear + "）")) {
            return cleanBase;
        }
        return cleanBase + suffix;
    }

    public String getEdition() {
        if (StringUtils.hasLength(edition) && StringUtils.hasLength(resolution)) {
            return " " + edition + "-" + resolution;
        }
        return "";
    }

    public String getSeasonEpisode() {
        int s = this.season != null ? this.season : 1;
        int e = this.episode != null ? this.episode : 0;
        return String.format(Locale.ROOT, "S%02dE%02d", s, e);
    }

    public String getTvName() {
        return title + " - " + getSeasonEpisode() + getEdition() + fileSuffix;
    }

    public String getMovieName() {
        return formatWithYear(title) + getEdition() + fileSuffix;
    }
}