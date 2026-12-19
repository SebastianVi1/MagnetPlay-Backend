package org.sebas.magnetplay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

/** Uses the same names as {@link MovieDto} where the fields mean the same. */
@Data
public class TvShowDto {

    private Long id;
    private String name;
    private List<String> genres;
    private Integer numberOfSeasons;

    private String tmdbPosterUrl;
    private String tmdbBackdropUrl;
    private Double tmdbRating;
    private String tmdbOverview;
    private String releaseDate;
    private Integer tmdbId;

    /** Only when a single show is requested; lists leave it out. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<TvEpisodeDto> episodes;

}
