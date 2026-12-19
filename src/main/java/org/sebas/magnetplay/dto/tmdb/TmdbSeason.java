package org.sebas.magnetplay.dto.tmdb;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class TmdbSeason {

    private List<Episode> episodes;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Episode {

        @JsonProperty("episode_number")
        private int episodeNumber;

        private String name;

        @JsonProperty("still_path")
        private String stillPath;
    }
}
