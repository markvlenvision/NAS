package com.mark.nas.entity.openSubtitles;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class SubtitleSearchRequest {
    /** 搜索关键词 (影片名/文件名) */
    private String query;

    /** IMDb ID */
    private String imdbId;

    /** TMDB ID */
    private Integer tmdbId;

    /** 剧集父级 TMDB ID */
    private Integer parentTmdbId;

    /** 剧集父级 IMDb ID */
    private String parentImdbId;

    /** 季数 (仅电视剧) */
    private Integer seasonNumber;

    /** 集数 (仅电视剧) */
    private Integer episodeNumber;

    /** 语言代码，多个用逗号分隔，如 "zh-cn,zh-tw,en" */
    private String languages;

    /** 影片类型: movie / episode / all */
    private String type;

    /** OpenSubtitles 16位文件哈希 */
    private String moviehash;

    /** 排序字段: download_count, upload_date, ratings 等 */
    private String orderBy;

    /** 排序方向: asc / desc */
    private String orderDirection;

    /** 页码，默认 1 */
    private Integer page;
}