package org.sebas.magnetplay.repo;

import org.sebas.magnetplay.model.TvEpisode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TvEpisodeRepo extends JpaRepository<TvEpisode, Long> {
    List<TvEpisode> findByTvShowIdOrderBySeasonAscEpisodeAsc(Long tvShowId);
    List<TvEpisode> findByTvShowIdAndSeasonOrderByEpisodeAsc(Long tvShowId, int season);
}
