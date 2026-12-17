package com.nhajc.server.genre;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.nhajc.server.common.pagination.PageRequests;
import com.nhajc.server.common.repository.MediaTimestampRepository;
import com.nhajc.server.genre.entity.Genre;
import com.nhajc.server.genre.repository.GenreRepository;
import com.nhajc.server.genre.service.impl.GenreServiceImpl;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.web.server.ResponseStatusException;

class GenrePaginationTest {
    @Test
    void extraRowMarksNextPageButIsNotReturned() {
        var repository = mock(GenreRepository.class);
        var service = new GenreServiceImpl(repository, mock(MediaTimestampRepository.class));
        Genre first = new Genre(UUID.randomUUID(), "Jazz", "jazz");
        when(repository.findByNameContainingIgnoreCase(eq(""), any()))
                .thenReturn(new SliceImpl<>(List.of(first), PageRequest.of(0, 1), true));

        var response = service.search(null, PageRequest.of(0, 1));
        assertThat(response.getContent())
                .singleElement()
                .satisfies(genre -> assertThat(genre.id()).isEqualTo(first.getId()));
        assertThat(response.hasNext()).isTrue();
    }

    @Test
    void fullLastPageAndEmptyPageDoNotHaveNext() {
        var repository = mock(GenreRepository.class);
        var service = new GenreServiceImpl(repository, mock(MediaTimestampRepository.class));
        when(repository.findByNameContainingIgnoreCase(eq(""), any()))
                .thenReturn(
                        new SliceImpl<>(
                                List.of(new Genre(UUID.randomUUID(), "Pop", "pop")), PageRequest.of(0, 1), false),
                        new SliceImpl<>(List.of(), PageRequest.of(100, 1), false));
        assertThat(service.search(null, PageRequest.of(0, 1)).hasNext()).isFalse();
        var beyond = service.search(null, PageRequest.of(100, 1));
        assertThat(beyond.getContent()).isEmpty();
        assertThat(beyond.hasNext()).isFalse();
    }

    @Test
    void unsupportedOffsetAndOversizedPageAreRejectedBeforeQuery() {
        assertThatThrownBy(() -> PageRequests.of(Integer.MAX_VALUE, 100))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(400));
        var repository = mock(GenreRepository.class);
        assertThatThrownBy(() -> PageRequests.of(0, 101))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(repository);
    }
}
