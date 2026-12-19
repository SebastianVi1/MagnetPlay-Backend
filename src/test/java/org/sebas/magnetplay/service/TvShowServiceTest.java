package org.sebas.magnetplay.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.sebas.magnetplay.dto.TorrentMovieDto;
import org.sebas.magnetplay.dto.TvEpisodeDto;
import org.sebas.magnetplay.dto.TvShowDto;
import org.sebas.magnetplay.dto.tmdb.TmdbSeason;
import org.sebas.magnetplay.dto.tmdb.TmdbTvDetails;
import org.sebas.magnetplay.dto.tmdb.TmdbTvResult;
import org.sebas.magnetplay.exceptions.TvShowNotFoundException;
import org.sebas.magnetplay.mapper.TvShowMapper;
import org.sebas.magnetplay.model.TvEpisode;
import org.sebas.magnetplay.model.TvShow;
import org.sebas.magnetplay.repo.TvEpisodeRepo;
import org.sebas.magnetplay.repo.TvShowRepo;
import org.springframework.web.client.RestClientException;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class TvShowServiceTest {

    @Mock
    TvShowRepo showRepo;
    @Mock
    TvEpisodeRepo episodeRepo;
    @Mock
    TmdbService tmdbService;
    @Mock
    TorrentApiClient torrentApi;

    private TvShowService service;

    // the repos, in memory
    private final List<TvShow> shows = new ArrayList<>();
    private final List<TvEpisode> episodes = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new TvShowService(showRepo, episodeRepo, new TvShowMapper(tmdbService), tmdbService, torrentApi);

        when(torrentApi.getTvSites()).thenReturn(List.of("a", "b"));
        when(tmdbService.findTvShow(any(), any())).thenReturn(Optional.empty());

        when(showRepo.findById(any())).thenAnswer(i -> shows.stream().filter(s -> s.getId().equals(i.getArgument(0))).findFirst());
        when(showRepo.findByNameKey(any())).thenAnswer(i -> shows.stream().filter(s -> s.getNameKey().equals(i.getArgument(0))).findFirst());
        when(showRepo.findByTmdbId(any())).thenAnswer(i -> shows.stream().filter(s -> i.getArgument(0).equals(s.getTmdbId())).findFirst());
        when(showRepo.save(any())).thenAnswer(i -> {
            TvShow show = i.getArgument(0);
            if (show.getId() == null) {
                show.setId(shows.size() + 1L);
                shows.add(show);
            }
            return show;
        });
        when(episodeRepo.findByTvShowIdOrderBySeasonAscEpisodeAsc(any())).thenAnswer(i -> saved(i.getArgument(0), null));
        when(episodeRepo.findByTvShowIdAndSeasonOrderByEpisodeAsc(any(), anyInt()))
                .thenAnswer(i -> saved(i.getArgument(0), i.getArgument(1)));
        when(episodeRepo.saveAll(any())).thenAnswer(i -> {
            for (TvEpisode episode : i.<Iterable<TvEpisode>>getArgument(0)) {
                if (!episodes.contains(episode)) episodes.add(episode);
            }
            return List.of();
        });
    }

    private List<TvEpisode> saved(Long showId, Integer season) {
        return episodes.stream()
                .filter(e -> e.getTvShow().getId().equals(showId) && (season == null || season == e.getSeason()))
                .sorted(Comparator.comparingInt(TvEpisode::getSeason).thenComparingInt(TvEpisode::getEpisode))
                .toList();
    }

    private static TorrentMovieDto torrent(String name, int seeders) {
        TorrentMovieDto torrent = new TorrentMovieDto();
        torrent.setName(name);
        torrent.setMagnet("magnet:" + name);
        torrent.setHash(name);
        torrent.setSeeders(String.valueOf(seeders));
        return torrent;
    }

    private static TmdbTvDetails details(int id, String name, int seasons) {
        TmdbTvDetails details = new TmdbTvDetails();
        details.setId(id);
        details.setName(name);
        details.setNumberOfSeasons(seasons);
        return details;
    }

    @Test
    void groupsTorrentsIntoShowsAndEpisodes() {
        when(torrentApi.listTv("trending", "a")).thenReturn(List.of(
                torrent("Tulsa.King.S04E10.1080p.WEB.h264", 5),
                torrent("Severance S02E01 1080p", 5),
                torrent("Tulsa King S04E09 1080p", 5),
                torrent("Severance S01 Complete 1080p", 900)));

        List<TvShowDto> result = service.getTrendingTvShows();

        assertThat(result).extracting(TvShowDto::getName).containsExactly("Tulsa King", "Severance");
        assertThat(result).extracting(TvShowDto::getNumberOfSeasons).containsExactly(4, 2);
        assertThat(result).extracting(TvShowDto::getEpisodes).containsOnlyNulls();
        assertThat(service.getTvShowById(1L).getEpisodes()).extracting(TvEpisodeDto::getEpisode).containsExactly(9, 10);
    }

    @Test
    void keepsTheBestTorrentOfAnEpisode() {
        when(torrentApi.searchTv("a", "severance")).thenReturn(List.of(
                torrent("Severance S02E01 2160p h264", 90),
                torrent("Severance S02E01 1080p x265", 80),
                torrent("Severance S02E01 1080p h264 dead", 0),
                torrent("Severance S02E01 1080p h264", 10),
                torrent("Severance S02E01 720p h264", 70)));
        service.searchTvShows("severance");
        assertThat(episodes).extracting(TvEpisode::getHash).containsExactly("Severance S02E01 1080p h264");

        // a later search: a worse torrent is ignored, the same one updates its seeders
        when(torrentApi.searchTv("a", "severance")).thenReturn(List.of(
                torrent("Severance S02E01 480p h264", 500), torrent("Severance S02E01 1080p h264", 3)));
        service.searchTvShows("severance");
        assertThat(episodes).extracting(TvEpisode::getSeeders).containsExactly(3);

        when(torrentApi.searchTv("a", "severance")).thenReturn(List.of(torrent("Severance S02E01 1080p h264 better", 40)));
        service.searchTvShows("severance");
        assertThat(episodes).extracting(TvEpisode::getMagnet).containsExactly("magnet:Severance S02E01 1080p h264 better");
    }

    @Test
    void joinsTheNamesOfAShowByItsTmdbId() {
        when(tmdbService.findTvShow("Doctor Who", "2005")).thenReturn(Optional.of(details(57243, "Doctor Who", 13)));
        when(tmdbService.findTvShow("Doctor Who", null)).thenReturn(Optional.of(details(57243, "Doctor Who", 13)));
        when(torrentApi.listTv("recent", "a")).thenReturn(List.of(
                torrent("Doctor Who 2005 S01E01 1080p", 5), torrent("Doctor.Who.S01E02.1080p", 5)));

        assertThat(service.getRecentTvShows()).hasSize(1).first().extracting(TvShowDto::getNumberOfSeasons).isEqualTo(13);
        assertThat(episodes).hasSize(2);
    }

    @Test
    void asksTmdbAgainForShowsItDidNotKnow() {
        when(torrentApi.listTv("recent", "a")).thenReturn(List.of(torrent("Tantara S01E14 1080p", 5)));
        service.getRecentTvShows();
        when(tmdbService.findTvShow("Tantara", null)).thenReturn(Optional.of(details(7, "Tantara", 1)));
        service.getRecentTvShows();
        service.getRecentTvShows();

        assertThat(shows).hasSize(1).first().extracting(TvShow::getTmdbId).isEqualTo(7);
        // each call asks both sites, as one show isn't enough; nothing more once TMDB has answered
        verify(tmdbService, times(2)).findTvShow("Tantara", null);
    }

    @Test
    void seasonSearchesEverySiteWithoutPunctuation() {
        when(tmdbService.findTvShow("Marvels Agents of SHIELD", null))
                .thenReturn(Optional.of(details(1403, "Marvel's Agents of S.H.I.E.L.D.", 7)));
        when(torrentApi.listTv("recent", "a")).thenReturn(List.of(torrent("Marvels Agents of SHIELD S07E13", 5)));
        service.getRecentTvShows();

        String query = "Marvels Agents of SHIELD S01";
        when(torrentApi.searchTv("a", query)).thenThrow(new RestClientException("403"));
        when(torrentApi.searchTv("b", query)).thenReturn(List.of(
                torrent("Marvels Agents of SHIELD S01E02", 5), torrent("Marvels Agents of SHIELD S01E01", 5)));

        assertThat(service.getSeason(1L, 1)).extracting(TvEpisodeDto::getEpisode).containsExactly(1, 2);
    }

    @Test
    void seasonFailsOnlyWithoutSitesAndWithoutEpisodes() {
        when(torrentApi.listTv("recent", "a")).thenReturn(List.of(torrent("Severance S02E01", 5)));
        service.getRecentTvShows();
        when(torrentApi.searchTv(any(), any())).thenThrow(new RestClientException("403"));

        assertThat(service.getSeason(1L, 2)).hasSize(1);
        assertThatThrownBy(() -> service.getSeason(1L, 1)).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> service.getSeason(99L, 1)).isInstanceOf(TvShowNotFoundException.class);
        assertThatThrownBy(() -> service.getTvShowById(99L)).isInstanceOf(TvShowNotFoundException.class)
                .hasMessage("TV show with the id: 99 not found");
    }

    private static TmdbSeason.Episode tmdbEpisode(int number, String name, String still) {
        TmdbSeason.Episode episode = new TmdbSeason.Episode();
        episode.setEpisodeNumber(number);
        episode.setName(name);
        episode.setStillPath(still);
        return episode;
    }

    @Test
    void seasonGetsNamesAndStillsUntilTheyAreComplete() {
        when(tmdbService.findTvShow("Severance", null)).thenReturn(Optional.of(details(95396, "Severance", 2)));
        when(tmdbService.buildStillUrl(any())).thenAnswer(i -> i.getArgument(0) == null ? null : "img" + i.getArgument(0));
        when(torrentApi.listTv("recent", "a")).thenReturn(List.of(
                torrent("Severance S02E01", 5), torrent("Severance S02E02", 5), torrent("Severance S02E03", 5)));
        service.getRecentTvShows();

        // the second hasn't aired, and TMDB doesn't know the third
        when(tmdbService.findEpisodes(95396, 2)).thenReturn(List.of(
                tmdbEpisode(1, "Hello, Ms. Cobel", "/1.jpg"), tmdbEpisode(2, "Episode 2", null)));
        assertThat(service.getSeason(1L, 2)).extracting(TvEpisodeDto::getName, TvEpisodeDto::getTmdbStillUrl)
                .containsExactly(tuple("Hello, Ms. Cobel", "img/1.jpg"), tuple(null, null), tuple(null, null));

        // TMDB being down doesn't lose what is known
        when(tmdbService.findEpisodes(95396, 2)).thenReturn(List.of());
        assertThat(service.getSeason(1L, 2)).extracting(TvEpisodeDto::getName).containsExactly("Hello, Ms. Cobel", null, null);

        when(tmdbService.findEpisodes(95396, 2)).thenReturn(List.of(
                tmdbEpisode(2, "Goodbye, Mrs. Selvig", "/2.jpg"), tmdbEpisode(3, "Who Is Alive?", "/3.jpg")));
        service.getSeason(1L, 2);
        assertThat(service.getSeason(1L, 2)).extracting(TvEpisodeDto::getName)
                .containsExactly("Hello, Ms. Cobel", "Goodbye, Mrs. Selvig", "Who Is Alive?");
        verify(tmdbService, times(3)).findEpisodes(95396, 2); // not asked again once complete
    }

    @Test
    void usesTheNextSiteWhenOneFails() {
        when(torrentApi.listTv("recent", "a")).thenThrow(new RestClientException("403"));
        when(torrentApi.listTv("recent", "b")).thenReturn(List.of(torrent("Severance S02E01", 5)));
        assertThat(service.getRecentTvShows()).hasSize(1);

        when(torrentApi.listTv("recent", "b")).thenThrow(new RestClientException("403"));
        assertThatThrownBy(() -> service.getRecentTvShows()).isInstanceOf(RestClientException.class);
    }

    @Test
    void tmdbMatchNeedsTheSameName() {
        TmdbTvResult country = result(1, "Fire Country", "2022-10-07");
        TmdbTvResult old = result(2, "Fire", "1990-01-01");
        TmdbTvResult recent = result(3, "Fire", "2024-01-01");

        assertThat(TmdbService.pickTvShow(List.of(country, old, recent), "Fire", null)).contains(old);
        assertThat(TmdbService.pickTvShow(List.of(country, old, recent), "Fire", "2024")).contains(recent);
        assertThat(TmdbService.pickTvShow(List.of(country, old, recent), "Fire", "2026")).contains(old);
        assertThat(TmdbService.pickTvShow(List.of(old, recent), "Fire Force", null)).isEmpty();
        assertThat(TmdbService.pickTvShow(List.of(country), "Fire Country US", null)).contains(country);
    }

    private static TmdbTvResult result(int id, String name, String firstAirDate) {
        TmdbTvResult result = new TmdbTvResult();
        result.setId(id);
        result.setName(name);
        result.setFirstAirDate(firstAirDate);
        return result;
    }
}
