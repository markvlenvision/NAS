package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DownloadResponse {
    /** 临时下载链接（有效期不超过3小时） */
    private String link;

    @JsonProperty("file_name")
    private String fileName;

    /** 当日已请求次数 */
    private Integer requests;

    /** 当日剩余配额 */
    private Integer remaining;

    private String message;

    @JsonProperty("reset_time")
    private String resetTime;

    @JsonProperty("reset_time_utc")
    private String resetTimeUtc;
}