package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SubtitleItem {
    private String id;
    private String type;
    private SubtitleAttributes attributes;
}