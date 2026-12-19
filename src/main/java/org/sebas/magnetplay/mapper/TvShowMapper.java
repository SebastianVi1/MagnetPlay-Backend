package org.sebas.magnetplay.mapper;

import org.sebas.magnetplay.dto.TvEpisodeDto;
import org.sebas.magnetplay.dto.TvShowDto;
import org.sebas.magnetplay.model.TvEpisode;
import org.sebas.magnetplay.model.TvShow;
import org.sebas.magnetplay.service.TmdbService;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TvShowMapper {

    private final TmdbService tmdbService;

    public TvShowMapper(TmdbService tmdbService) {
        this.tmdbService = tmdbService;
    }

    public TvShowDto toDto(TvShow show) {
        TvShowDto dto = new TvShowDto();
        dto.setId(show.getId());
        dto.setName(show.getName());
        dto.setGenres(show.getGenres());
        dto.setNumberOfSeasons(show.getNumberOfSeasons());
        dto.setTmdbPosterUrl(tmdbService.buildPosterUrl(show.getTmdbPosterPath()));
        dto.setTmdbBackdropUrl(tmdbService.buildBackdropUrl(show.getTmdbBackdropPath()));
        dto.setTmdbRating(show.getTmdbRating());
        dto.setTmdbOverview(show.getTmdbOverview());
        dto.setReleaseDate(show.getFirstAirDate());
        dto.setTmdbId(show.getTmdbId());
        return dto;
    }

    public TvShowDto toDto(TvShow show, List<TvEpisode> episodes) {
        TvShowDto dto = toDto(show);
        dto.setEpisodes(toEpisodeDtoList(episodes));
        return dto;
    }

    public List<TvShowDto> toDtoList(List<TvShow> shows) {
        return shows.stream().map(this::toDto).toList();
    }

    public List<TvEpisodeDto> toEpisodeDtoList(List<TvEpisode> episodes) {
        return episodes.stream().map(this::toDto).toList();
    }

    private TvEpisodeDto toDto(TvEpisode episode) {
        TvEpisodeDto dto = new TvEpisodeDto();
        dto.setId(episode.getId());
        dto.setSeason(episode.getSeason());
        dto.setEpisode(episode.getEpisode());
        dto.setName(episode.getName());
        dto.setTmdbStillUrl(tmdbService.buildStillUrl(episode.getTmdbStillPath()));
        dto.setMagnetUri(episode.getMagnet());
        dto.setHash(episode.getHash());
        dto.setQuality(episode.getQuality());
        dto.setCodec(episode.getCodec());
        dto.setSize(episode.getSize());
        dto.setSeeders(episode.getSeeders());
        dto.setDate(episode.getDate());
        return dto;
    }
}
