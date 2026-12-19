package org.sebas.magnetplay.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sebas.magnetplay.dto.TorrentMovieDto;
import org.springframework.web.client.RestClientException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TorrentApiClientTest {

    // numbers and extra fields as Torrent-Api-py 2.x sends them, text numbers as 1.x does
    private static final String MIXED = """
            {"data":[
              {"name":"Film 1080p","category":"Video > HD - Movies","seeders":916,"magnet":"magnet:?a","imdb":"tt1","files":null},
              {"name":"Adult 1080p","category":"Porn > HD - Movies","seeders":"5","magnet":"magnet:?b"},
              {"name":"Game","category":"Games > PC","seeders":"5","magnet":"magnet:?c"},
              {"name":"No category 1080p","seeders":"5","magnet":"magnet:?d"},
              {"name":"Show S01E01","category":"Video > HD - TV shows","seeders":7,"magnet":"magnet:?e"}
            ],"total":5,"time":0.5,"current_page":null,"total_pages":null,"sites":{}}""";

    private HttpServer server;
    private TorrentApiClient client;
    private final List<String> queries = new ArrayList<>();
    private int status = 200;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query);
            boolean noCategory = query.contains("category=");
            byte[] body = (noCategory ? "{\"error\":\"Result not found.\"}" : MIXED).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(noCategory ? 404 : status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        client = new TorrentApiClient("http://localhost:" + server.getAddress().getPort(), List.of("piratebay", " kickass"), List.of("therarbg", " knaben"));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void listFiltersMoviesItselfWhenTheSiteCannot() {
        assertThat(client.list("trending", "piratebay")).extracting(TorrentMovieDto::getName).containsExactly("Film 1080p");
        assertThat(queries).hasSize(2);
    }

    @Test
    void searchEscapesTheQueryAndKeepsRowsWithoutCategory() {
        List<TorrentMovieDto> result = client.search("piratebay", "fast & furious+1");
        assertThat(queries.get(0)).contains("query=fast%20%26%20furious%2B1");
        assertThat(result).extracting(TorrentMovieDto::getName).containsExactly("Film 1080p", "No category 1080p");
        assertThat(result.get(0).getSeeders()).isEqualTo("916");
    }

    @Test
    void tvKeepsOnlyShows() {
        assertThat(client.listTv("trending", "therarbg")).extracting(TorrentMovieDto::getName).containsExactly("Show S01E01");
        assertThat(queries.get(0)).contains("category=tv");
        assertThat(client.searchTv("therarbg", "show")).extracting(TorrentMovieDto::getName)
                .containsExactly("No category 1080p", "Show S01E01");
        assertThat(client.getTvSites()).containsExactly("therarbg", "knaben");
    }

    @Test
    void blockedSiteThrows() {
        status = 403;
        assertThatThrownBy(() -> client.search("piratebay", "x")).isInstanceOf(RestClientException.class);
        assertThat(client.getSites()).containsExactly("piratebay", "kickass");
    }
}
