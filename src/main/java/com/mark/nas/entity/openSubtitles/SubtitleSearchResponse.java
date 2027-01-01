package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SubtitleSearchResponse {
    @JsonProperty("total_pages")
    private Integer totalPages;
    @JsonProperty("total_count")
    private Integer totalCount;
    @JsonProperty("per_page")
    private Integer perPage;
    private Integer page;
    private List<SubtitleItem> data;
}