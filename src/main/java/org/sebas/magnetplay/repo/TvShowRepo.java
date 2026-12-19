package org.sebas.magnetplay.repo;

import org.sebas.magnetplay.model.TvShow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TvShowRepo extends JpaRepository<TvShow, Long> {
    Optional<TvShow> findByNameKey(String nameKey);
    Optional<TvShow> findByTmdbId(Integer tmdbId);
}
