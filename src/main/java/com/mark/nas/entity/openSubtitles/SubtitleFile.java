package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SubtitleFile {
    @JsonProperty("file_id")
    private Integer fileId;
    @JsonProperty("cd_number")
    private Integer cdNumber;
    @JsonProperty("file_name")
    private String fileName;
}