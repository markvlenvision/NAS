package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SubtitleAttributes {
    @JsonProperty("subtitle_id")
    private String subtitleId;
    private String language;
    @JsonProperty("download_count")
    private Integer downloadCount;
    @JsonProperty("hearing_impaired")
    private Boolean hearingImpaired;
    private Boolean hd;
    private Double fps;
    private Integer votes;
    private Double ratings;
    @JsonProperty("from_trusted")
    private Boolean fromTrusted;
    @JsonProperty("ai_translated")
    private Boolean aiTranslated;
    @JsonProperty("machine_translated")
    private Boolean machineTranslated;
    @JsonProperty("upload_date")
    private String uploadDate;
    private String release;
    private String comments;
    @JsonProperty("feature_details")
    private SubtitleFeatureDetails featureDetails;
    private List<SubtitleFile> files;
}