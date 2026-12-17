package com.nhajc.server.genre.service;

import com.nhajc.server.genre.dto.GenreRequest;
import com.nhajc.server.genre.dto.GenreResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface GenreService {
    UUID create(GenreRequest request);

    Slice<GenreResponse> search(String query, Pageable pageable);

    void update(UUID id, GenreRequest request);

    void delete(UUID id);
}
