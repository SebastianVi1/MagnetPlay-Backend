package org.sebas.magnetplay.service;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sebas.magnetplay.dto.MovieDto;
import org.sebas.magnetplay.dto.TorrentMovieDto;
import org.sebas.magnetplay.exceptions.InvalidDataException;
import org.sebas.magnetplay.exceptions.MovieNotFoundException;
import org.sebas.magnetplay.mapper.MovieMapper;
import org.sebas.magnetplay.model.Movie;
import org.sebas.magnetplay.repo.MovieRepo;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MovieServiceTest {

    @Mock
    MovieRepo repo;

    @InjectMocks
    MovieService service;

    @Mock
    MovieMapper mapper;

    @Mock
    TmdbService tmdbService;

    @Mock
    TorrentApiClient torrentApi;

    private Movie testMovie;
    private MovieDto testMovieDto;

    @BeforeEach
    void  setUp(){
        this.testMovie = new Movie();
        testMovie.setId(1L);
        testMovie.setName("Avengers");
        testMovie.setDescription("Test description...");
        testMovie.setCategory("Movie");
        testMovie.setTmdbId(1); // already enriched

        this.testMovieDto = new MovieDto();
        testMovieDto.setName("Avengers Dto");
        testMovieDto.setDescription("DTO description...");
    }

    @Test
    void shouldReturnAListWithStatusOk(){
        //Given
        when(repo.findAll()).thenReturn(List.of(
                new Movie()
        ));

        //When
        when(mapper.toDtoList(List.of(new Movie()))).thenReturn(List.of(new MovieDto()));
        var result = service.getMovies();
        assertThat(result.getStatusCode())
                .isEqualTo(HttpStatus.OK);

        //Then
        assertThat(result.getBody()).hasSize(1);
        assertThat(result.getBody()).allMatch(Objects::nonNull);
        verify(repo).findAll();


    }


    @Test
    void shouldReturnAMovieByHisId(){
        //Given
        when(repo.findById(1L)).thenReturn(Optional.of(testMovie));
        when(mapper.toDto(testMovie)).thenReturn(testMovieDto);

        //When
        var result = service.getMovieById(1L);

        //Then
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).extracting(MovieDto::getClass).isEqualTo(MovieDto.class);

        verify(repo).findById(1L);

    }

    @Test
    void shouldReturnNotFoundAndException(){

        when(repo.findById(2222L)).thenReturn(Optional.empty());
        // When & Then
        assertThatThrownBy(() -> service.getMovieById(2222L))
                .isInstanceOf(MovieNotFoundException.class)
                .hasMessage("Movie with the id: 2222 not found");

        verify(repo).findById(2222L);

    }

    @Test
    void shouldAddAMovie(){
        //Given
        when(repo.save(any(Movie.class))).thenReturn(testMovie);
        when(mapper.toModel(testMovieDto)).thenReturn(testMovie);
        when(mapper.toDto(testMovie)).thenReturn(testMovieDto);
        //When
        var result = service.createMovie(testMovieDto);

        //Then
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(result.getBody().getName())
                .isNotNull();
        assertThat(result.getBody().getName())
                .isEqualTo("Avengers Dto");

        verify(repo).save(testMovie);
    }

    @Test
    void shouldThrowInvalidDataExceptionWhenMovieIsNull() {
        assertThatThrownBy(() -> service.createMovie(null))
                .isInstanceOf(InvalidDataException.class)
                .hasMessage("Movie cannot be null");
    }

    @Test
    void shouldUpdateAMovieWithStatusOK200(){
        //Given
        when(repo.findById(1L)).thenReturn(Optional.of(testMovie));
        when(mapper.toDto(testMovie)).thenReturn(testMovieDto);
        when(mapper.toModel(testMovieDto)).thenReturn(testMovie);
        when(repo.save(any(Movie.class))).thenReturn(testMovie);

        //When
        var result = service.updateMovie(1L, testMovieDto);

        //Then
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);

        assertNotNull(result.getBody());
        assertThat(result.getBody().getClass())
                .isEqualTo(MovieDto.class);

        verify(repo).findById(1L);
        verify(repo).save(testMovie);

    }

    @Test
    void shouldReturnAMovieNotFoundException(){
        //Given
        when(repo.findById(9999L)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> service.updateMovie(9999L, testMovieDto))
                .isInstanceOf(MovieNotFoundException.class)
                .hasMessage("Movie with the id: 9999 not found");

        verify(repo).findById(9999L);
    }

    @Test
    void shouldDeleteAExistentMovieWithStatusOK200(){
        //Given
        when(repo.findById(1L)).thenReturn(Optional.of(testMovie));

        //When
        var result = service.deleteMovie(1L);

        assertThat(result.getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(result.getBody())
                .isEqualTo("Movie Avengers deleted");

        verify(repo).findById(1L);

        verify(repo).delete(any(Movie.class));
    }

//    @Test
//    void shouldReturnAllMoviesByCategoryWithOk(){
//        when(repo.findAll()).thenReturn(List.of(testMovie));
//
//        var result = service.getMoviesOrderedByCategory();
//
//        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
//
//    }


    private TorrentMovieDto torrent(String name) {
        TorrentMovieDto torrent = new TorrentMovieDto();
        torrent.setName(name);
        torrent.setMagnet("magnet:?xt=urn:btih:abc");
        return torrent;
    }

    @Test
    void shouldUseTheNextSiteWhenOneFails(){
        when(torrentApi.getSites()).thenReturn(List.of("blocked", "working"));
        when(torrentApi.search("blocked", "inception")).thenThrow(new RestClientException("403"));
        when(torrentApi.search("working", "inception")).thenReturn(List.of(torrent("Inception.2010.1080p.BluRay")));
        when(repo.findFirstByNameIgnoreCase("Inception 2010")).thenReturn(Optional.of(testMovie));
        when(mapper.toDtoList(List.of(testMovie))).thenReturn(List.of(testMovieDto));

        assertThat(service.searchMovie("inception").getBody()).isEqualTo(List.of(testMovieDto));
    }

    @Test
    void shouldFailOnlyWhenEverySiteFails(){
        when(torrentApi.getSites()).thenReturn(List.of("a", "b"));
        when(torrentApi.list("recent", "a")).thenThrow(new RestClientException("403"));
        when(torrentApi.list("recent", "b")).thenThrow(new RestClientException("403"));
        assertThatThrownBy(() -> service.getRecentMovies()).isInstanceOf(RestClientException.class);

        when(torrentApi.list("trending", "a")).thenThrow(new RestClientException("403"));
        when(torrentApi.list("trending", "b")).thenReturn(List.of());
        assertThat(service.getTrendingMovies().getBody()).isEmpty();
    }
}
