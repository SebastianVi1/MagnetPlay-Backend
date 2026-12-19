package org.sebas.magnetplay.controller;

import org.sebas.magnetplay.dto.TvEpisodeDto;
import org.sebas.magnetplay.dto.TvShowDto;
import org.sebas.magnetplay.service.TvShowService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tvshows")
public class TvShowController {

    private final TvShowService service;

    public TvShowController(TvShowService service) {
        this.service = service;
    }

    @GetMapping
    public List<TvShowDto> getTvShows() {
        return service.getTvShows();
    }

    @GetMapping("/recent")
    public List<TvShowDto> getRecentTvShows() {
        return service.getRecentTvShows();
    }

    @GetMapping("/trending")
    public List<TvShowDto> getTrendingTvShows() {
        return service.getTrendingTvShows();
    }

    @GetMapping("/search")
    public List<TvShowDto> searchTvShows(@RequestParam("name") String name) {
        return service.searchTvShows(name);
    }

    @GetMapping("/{tvShowId}")
    public TvShowDto getTvShowById(@PathVariable Long tvShowId) {
        return service.getTvShowById(tvShowId);
    }

    @GetMapping("/{tvShowId}/seasons/{season}")
    public List<TvEpisodeDto> getSeason(@PathVariable Long tvShowId, @PathVariable int season) {
        return service.getSeason(tvShowId, season);
    }
}
