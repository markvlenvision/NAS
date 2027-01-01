package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SubtitleFeatureDetails {
    @JsonProperty("feature_id")
    private Long featureId;
    @JsonProperty("feature_type")
    private String featureType;
    private Integer year;
    private String title;
    @JsonProperty("movie_name")
    private String movieName;
    @JsonProperty("imdb_id")
    private Long imdbId;
    @JsonProperty("tmdb_id")
    private Long tmdbId;
    @JsonProperty("season_number")
    private Integer seasonNumber;
    @JsonProperty("episode_number")
    private Integer episodeNumber;
}