package org.sebas.magnetplay.service;

import org.sebas.magnetplay.dto.TorrentMovieDto;
import org.sebas.magnetplay.dto.TvEpisodeDto;
import org.sebas.magnetplay.dto.TvShowDto;
import org.sebas.magnetplay.dto.tmdb.TmdbGenre;
import org.sebas.magnetplay.dto.tmdb.TmdbSeason;
import org.sebas.magnetplay.dto.tmdb.TmdbTvDetails;
import org.sebas.magnetplay.exceptions.TvShowNotFoundException;
import org.sebas.magnetplay.mapper.TvShowMapper;
import org.sebas.magnetplay.model.EpisodeTitle;
import org.sebas.magnetplay.model.TvEpisode;
import org.sebas.magnetplay.model.TvShow;
import org.sebas.magnetplay.repo.TvEpisodeRepo;
import org.sebas.magnetplay.repo.TvShowRepo;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;

@Service
public class TvShowService {

    private static final int ENOUGH_SHOWS = 10;
    private static final Set<String> BROWSERS_CANNOT_PLAY = Set.of("x265", "xvid");

    /** The best torrent of an episode is the greatest one. */
    private static final Comparator<TvEpisode> BY_TORRENT = Comparator
            .comparing((TvEpisode e) -> e.getSeeders() > 0)
            .thenComparing(e -> e.getCodec() == null || !BROWSERS_CANNOT_PLAY.contains(e.getCodec()))
            .thenComparing(TvShowService::qualityScore)
            .thenComparing(TvEpisode::getSeeders);

    private final TvShowRepo showRepo;
    private final TvEpisodeRepo episodeRepo;
    private final TvShowMapper mapper;
    private final TmdbService tmdbService;
    private final TorrentApiClient torrentApi;

    public TvShowService(TvShowRepo showRepo, TvEpisodeRepo episodeRepo, TvShowMapper mapper,
                         TmdbService tmdbService, TorrentApiClient torrentApi) {
        this.showRepo = showRepo;
        this.episodeRepo = episodeRepo;
        this.mapper = mapper;
        this.tmdbService = tmdbService;
        this.torrentApi = torrentApi;
    }

    public List<TvShowDto> getTvShows() {
        return mapper.toDtoList(showRepo.findAll());
    }

    public List<TvShowDto> getRecentTvShows() {
        return fromSites(site -> torrentApi.listTv("recent", site));
    }

    public List<TvShowDto> getTrendingTvShows() {
        return fromSites(site -> torrentApi.listTv("trending", site));
    }

    public List<TvShowDto> searchTvShows(String name) {
        return fromSites(site -> torrentApi.searchTv(site, name));
    }

    /** The show with the episodes found so far; {@link #getSeason} looks for the rest of a season. */
    public TvShowDto getTvShowById(Long id) {
        TvShow show = findShow(id);
        return mapper.toDto(show, episodeRepo.findByTvShowIdOrderBySeasonAscEpisodeAsc(id));
    }

    /** Asks every site for the season's episodes. When they're all down, returns the ones already known. */
    public List<TvEpisodeDto> getSeason(Long id, int season) {
        TvShow show = findShow(id);
        String query = "%s S%02d".formatted(searchName(show.getName()), season);

        Map<String, RestClientException> failed = new ConcurrentHashMap<>();
        List<TorrentMovieDto> torrents = torrentApi.getTvSites().parallelStream().flatMap(site -> {
            try {
                return torrentApi.searchTv(site, query).stream();
            } catch (RestClientException e) {
                System.err.println("Torrent site " + site + " failed: " + e.getMessage());
                failed.put(site, e);
                return Stream.empty();
            }
        }).toList();
        saveTorrents(torrents);

        List<TvEpisode> episodes = episodeRepo.findByTvShowIdAndSeasonOrderByEpisodeAsc(id, season);
        if (episodes.isEmpty() && !failed.isEmpty() && failed.size() == torrentApi.getTvSites().size()) {
            throw new RestClientException("No torrent site is available", failed.values().iterator().next());
        }
        addNamesAndStills(show, season, episodes);
        return mapper.toEpisodeDtoList(episodes);
    }

    /** Asks TMDB only while something is missing: it adds names and stills as the episodes air. */
    private void addNamesAndStills(TvShow show, int season, List<TvEpisode> episodes) {
        if (show.getTmdbId() == null
                || episodes.stream().allMatch(e -> e.getName() != null && e.getTmdbStillPath() != null)) {
            return;
        }
        Map<Integer, TmdbSeason.Episode> known = new HashMap<>();
        tmdbService.findEpisodes(show.getTmdbId(), season).forEach(e -> known.put(e.getEpisodeNumber(), e));

        List<TvEpisode> found = episodes.stream().filter(e -> known.containsKey(e.getEpisode())).toList();
        for (TvEpisode episode : found) {
            TmdbSeason.Episode details = known.get(episode.getEpisode());
            if (isRealName(details.getName())) {
                episode.setName(details.getName());
            }
            if (details.getStillPath() != null) {
                episode.setTmdbStillPath(details.getStillPath());
            }
        }
        episodeRepo.saveAll(found);
    }

    /** TMDB calls an episode "Episode 7" until it has a name. */
    private static boolean isRealName(String name) {
        return name != null && !name.isBlank() && !name.matches("Episode \\d+");
    }

    private TvShow findShow(Long id) {
        return showRepo.findById(id)
                .orElseThrow(() -> new TvShowNotFoundException("TV show with the id: %d not found".formatted(id)));
    }

    /** Torrent names have no punctuation: "Marvel's Agents of S.H.I.E.L.D." is "Marvels Agents of SHIELD". */
    private static String searchName(String name) {
        return name.replaceAll("['’.]", "").replaceAll("[^\\p{L}\\p{N}&]+", " ").trim();
    }

    /** Shows from the configured sites, asked in order until there are enough. Fails only when every site does. */
    private List<TvShowDto> fromSites(Function<String, List<TorrentMovieDto>> request) {
        RestClientException lastError = null;
        boolean anyAnswered = false;
        Map<Long, TvShow> shows = new LinkedHashMap<>(); // two sites can have the same show
        for (String site : torrentApi.getTvSites()) {
            try {
                for (TvShow show : saveTorrents(request.apply(site))) {
                    shows.putIfAbsent(show.getId(), show);
                }
                anyAnswered = true;
                if (shows.size() >= ENOUGH_SHOWS) {
                    break;
                }
            } catch (RestClientException e) {
                System.err.println("Torrent site " + site + " failed: " + e.getMessage());
                lastError = e;
            }
        }
        if (!anyAnswered) {
            throw new RestClientException("No torrent site is available", lastError);
        }
        return mapper.toDtoList(List.copyOf(shows.values()));
    }

    /** Saves the torrents that are single episodes and returns their shows, in the order they came. */
    private Collection<TvShow> saveTorrents(List<TorrentMovieDto> torrents) {
        Map<String, EpisodeTitle> titles = new LinkedHashMap<>();
        Map<String, List<TvEpisode>> episodes = new HashMap<>();
        for (TorrentMovieDto torrent : torrents) {
            if (torrent.getMagnet() == null || torrent.getMagnet().isBlank()) continue;
            EpisodeTitle.parse(torrent.getName()).ifPresent(title -> {
                titles.putIfAbsent(title.showKey(), title);
                episodes.computeIfAbsent(title.showKey(), key -> new ArrayList<>()).add(toEpisode(title, torrent));
            });
        }

        Map<String, TmdbTvDetails> details = findDetails(titles);
        Map<Long, TvShow> shows = new LinkedHashMap<>();
        // one at a time: the frontend asks for several lists at once, and they share shows
        synchronized (this) {
            titles.forEach((key, title) -> {
                TvShow show = findOrCreateShow(key, title, Optional.ofNullable(details.get(key)));
                saveEpisodes(show, episodes.get(key));
                shows.putIfAbsent(show.getId(), show);
            });
        }
        return shows.values();
    }

    /** TMDB details, by show key, of the shows that don't have them yet. */
    private Map<String, TmdbTvDetails> findDetails(Map<String, EpisodeTitle> titles) {
        Map<String, EpisodeTitle> unknown = new HashMap<>(titles);
        unknown.keySet().removeIf(key -> showRepo.findByNameKey(key).map(TvShow::getTmdbId).isPresent());

        Map<String, TmdbTvDetails> details = new ConcurrentHashMap<>();
        unknown.entrySet().parallelStream().forEach(entry -> tmdbService
                .findTvShow(entry.getValue().show(), entry.getValue().year())
                .ifPresent(found -> details.put(entry.getKey(), found)));
        return details;
    }

    private TvShow findOrCreateShow(String key, EpisodeTitle title, Optional<TmdbTvDetails> details) {
        Optional<TvShow> known = showRepo.findByNameKey(key);
        if (known.isPresent() && known.get().getTmdbId() != null) {
            return known.get();
        }

        if (details.isPresent()) {
            // the same show under another name, like "Doctor Who" and "Doctor Who 2005"
            Optional<TvShow> sameShow = showRepo.findByTmdbId(details.get().getId());
            if (sameShow.isPresent()) {
                return sameShow.get();
            }
        } else if (known.isPresent()) {
            return known.get();
        }

        TvShow show = known.orElseGet(TvShow::new);
        show.setNameKey(key);
        show.setName(title.show());
        details.ifPresent(found -> applyDetails(show, found));
        return showRepo.save(show);
    }

    private static void applyDetails(TvShow show, TmdbTvDetails details) {
        show.setTmdbId(details.getId());
        if (details.getName() != null && !details.getName().isBlank()) {
            show.setName(details.getName());
        }
        show.setTmdbPosterPath(details.getPosterPath());
        show.setTmdbBackdropPath(details.getBackdropPath());
        show.setTmdbRating(details.getVoteAverage());
        show.setTmdbOverview(details.getOverview());
        show.setFirstAirDate(details.getFirstAirDate());
        show.setNumberOfSeasons(details.getNumberOfSeasons());
        if (details.getGenres() != null) {
            show.setGenres(details.getGenres().stream().map(TmdbGenre::getName).toList());
        }
    }

    private void saveEpisodes(TvShow show, List<TvEpisode> found) {
        Map<List<Integer>, TvEpisode> saved = new HashMap<>();
        for (TvEpisode episode : episodeRepo.findByTvShowIdOrderBySeasonAscEpisodeAsc(show.getId())) {
            saved.put(List.of(episode.getSeason(), episode.getEpisode()), episode);
        }

        Set<TvEpisode> changed = new LinkedHashSet<>();
        for (TvEpisode candidate : found) {
            TvEpisode current = saved.putIfAbsent(List.of(candidate.getSeason(), candidate.getEpisode()), candidate);
            if (current == null) {
                candidate.setTvShow(show);
                changed.add(candidate);
            } else if (isSameTorrent(candidate, current) || BY_TORRENT.compare(candidate, current) > 0) {
                copyTorrent(candidate, current); // the same torrent can have new seeders
                changed.add(current);
            }
        }
        episodeRepo.saveAll(changed);

        // TMDB's count is from when the show was saved, and it doesn't know every show
        int lastSeason = found.stream().mapToInt(TvEpisode::getSeason).max().orElse(0);
        if (show.getNumberOfSeasons() == null || show.getNumberOfSeasons() < lastSeason) {
            show.setNumberOfSeasons(lastSeason);
            showRepo.save(show);
        }
    }

    private static boolean isSameTorrent(TvEpisode a, TvEpisode b) {
        return a.getHash() != null && a.getHash().equalsIgnoreCase(b.getHash());
    }

    private static void copyTorrent(TvEpisode from, TvEpisode to) {
        to.setMagnet(from.getMagnet());
        to.setHash(from.getHash());
        to.setSize(from.getSize());
        to.setDate(from.getDate());
        to.setQuality(from.getQuality());
        to.setCodec(from.getCodec());
        to.setSeeders(from.getSeeders());
    }

    private static TvEpisode toEpisode(EpisodeTitle title, TorrentMovieDto torrent) {
        TvEpisode episode = new TvEpisode();
        episode.setSeason(title.season());
        episode.setEpisode(title.episode());
        episode.setQuality(title.quality());
        episode.setCodec(title.codec());
        episode.setMagnet(torrent.getMagnet());
        episode.setHash(torrent.getHash());
        episode.setSize(torrent.getSize());
        episode.setDate(torrent.getDate());
        episode.setSeeders(parseSeeders(torrent.getSeeders()));
        return episode;
    }

    private static int parseSeeders(String seeders) {
        try {
            return seeders == null ? 0 : Integer.parseInt(seeders.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 1080p first; 4K is too big to stream well, but better than SD. */
    private static int qualityScore(TvEpisode episode) {
        return switch (episode.getQuality() == null ? "" : episode.getQuality()) {
            case "1080p" -> 3;
            case "720p" -> 2;
            case "2160p" -> 1;
            default -> 0;
        };
    }
}
