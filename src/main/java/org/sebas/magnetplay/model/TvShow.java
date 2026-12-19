package org.sebas.magnetplay.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** A show. Its playable torrents are the {@link TvEpisode}s that point to it. */
@Getter
@Setter
@NoArgsConstructor
@Entity
public class TvShow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String name;

    /** The name as torrents write it, without spaces or punctuation: "breakingbad". */
    @Column(nullable = false, unique = true)
    private String nameKey;

    /** Null when TMDB doesn't know the show. */
    @Column(unique = true)
    private Integer tmdbId;

    private String tmdbPosterPath;
    private String tmdbBackdropPath;
    private Double tmdbRating;

    @Column(columnDefinition = "TEXT")
    private String tmdbOverview;

    private String firstAirDate;
    private Integer numberOfSeasons;
    private List<String> genres;
}
