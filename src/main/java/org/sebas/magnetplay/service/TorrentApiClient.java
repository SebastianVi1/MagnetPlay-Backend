package org.sebas.magnetplay.service;

import org.sebas.magnetplay.dto.TorrentDataDto;
import org.sebas.magnetplay.dto.TorrentMovieDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.util.List;

/**
 * Client for Torrent-Api-py. Each call asks one site and throws a RestClientException
 * when that site is blocked or down, so the caller can try the next one.
 */
@Component
public class TorrentApiClient {

    private static final String CATEGORY = "movies";

    private final String baseUrl;
    private final List<String> sites;
    private final RestTemplate restTemplate;

    public TorrentApiClient(@Value("${app.torrentapi.url}") String baseUrl,
                            @Value("${app.torrentapi.sites}") List<String> sites) {
        this.baseUrl = baseUrl;
        this.sites = sites.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restTemplate = new RestTemplate(factory);
    }

    /** Sites to ask, in order of preference. */
    public List<String> getSites() {
        return sites;
    }

    public List<TorrentMovieDto> search(String site, String query) {
        return fetch("search", site, query, null, 20).stream()
                // not every site reports a category in its search results
                .filter(t -> t.getCategory() == null || isMovie(t))
                .toList();
    }

    /** @param list "recent" or "trending" */
    public List<TorrentMovieDto> list(String list, String site) {
        List<TorrentMovieDto> movies = fetch(list, site, null, CATEGORY, 100);
        if (!movies.isEmpty()) {
            return movies;
        }
        // the site can't filter by category here: take everything and keep only the movies
        return fetch(list, site, null, null, 100).stream().filter(this::isMovie).toList();
    }

    private boolean isMovie(TorrentMovieDto torrent) {
        if (torrent.getCategory() == null) return false;
        String category = torrent.getCategory().toLowerCase();
        return category.contains("movie") && !category.contains("porn") && !category.contains("xxx");
    }

    private List<TorrentMovieDto> fetch(String endpoint, String site, String query, String category, int limit) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl)
                .path("/api/v1/" + endpoint)
                .queryParam("site", site)
                .queryParam("limit", limit);
        if (category != null) {
            builder.queryParam("category", category);
        }
        if (query != null) {
            builder.queryParam("query", "{query}");
        }
        // encode() before expanding, so characters like & and + in the query are escaped
        URI uri = query != null ? builder.encode().buildAndExpand(query).toUri() : builder.encode().build().toUri();

        try {
            TorrentDataDto body = restTemplate.getForObject(uri, TorrentDataDto.class);
            return body == null || body.getData() == null ? List.of() : body.getData();
        } catch (HttpClientErrorException.NotFound e) {
            // the API answers 404 for "no results" and for "this site has no such list or category"
            return List.of();
        }
    }
}
