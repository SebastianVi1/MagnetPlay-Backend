package org.sebas.magnetplay.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/**
 * One episode of a show, with the best torrent found for it so far. Updates write only what changed,
 * so saving a name doesn't undo a better torrent found meanwhile.
 */
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"tv_show_id", "season", "episode"}))
public class TvEpisode {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tv_show_id", nullable = false)
    private TvShow tvShow;

    @Column(nullable = false)
    private int season;

    @Column(nullable = false)
    private int episode;

    /** From TMDB, like the still. Null until TMDB has it. */
    private String name;

    private String tmdbStillPath;

    @Column(nullable = false, length = 10000)
    private String magnet;

    private String hash;
    private String size;
    private String date;

    /** "1080p", "720p"... Null when the torrent name doesn't say. */
    private String quality;

    /** "x264", "x265", "av1" or "xvid". Null when the torrent name doesn't say. */
    private String codec;

    private int seeders;
}
