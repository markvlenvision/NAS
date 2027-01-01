package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class User {
    @JsonProperty("allowed_downloads")
    private Integer allowedDownloads;

    @JsonProperty("allowed_translations")
    private Integer allowedTranslations;

    private String level;

    @JsonProperty("user_id")
    private Long userId;

    @JsonProperty("ext_installed")
    private Boolean extInstalled;

    private Boolean vip;
}