package com.nhajc.server.genre.service.impl;

import com.nhajc.server.common.exception.DatabaseConflicts;
import com.nhajc.server.common.repository.MediaTimestampRepository;
import com.nhajc.server.genre.dto.GenreRequest;
import com.nhajc.server.genre.dto.GenreResponse;
import com.nhajc.server.genre.entity.Genre;
import com.nhajc.server.genre.repository.GenreRepository;
import com.nhajc.server.genre.service.GenreService;
import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GenreServiceImpl implements GenreService {
    private final GenreRepository genres;

    private final MediaTimestampRepository timestamps;

    public GenreServiceImpl(GenreRepository genres, MediaTimestampRepository timestamps) {
        this.timestamps = timestamps;
        this.genres = genres;
    }

    @Override
    @Transactional
    public UUID create(GenreRequest request) {
        UUID id = UUID.randomUUID();
        String base =
                Normalizer.normalize(request.name(), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}+", "")
                        .replace('\u0111', 'd')
                        .replace('\u0110', 'D')
                        .toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]+", "-")
                        .replaceAll("^-|-$", "");
        if (base.isEmpty()) base = "genre";
        try {
            genres.saveAndFlush(new Genre(id, request.name(), base));
        } catch (DataIntegrityViolationException exception) {
            throw DatabaseConflicts.translate(exception, "Genre already exists.");
        }
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public Slice<GenreResponse> search(String query, Pageable page) {
        String keyword = query == null ? "" : query.strip();
        if (query != null && query.length() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Query is too long.");
        var sorted =
                PageRequest.of(
                        page.getPageNumber(),
                        page.getPageSize(),
                        Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id")));
        return genres.findByNameContainingIgnoreCase(keyword, sorted).map(GenreResponse::from);
    }

    @Override
    @Transactional
    public void update(UUID id, GenreRequest request) {
        var genre = genres.findLockedById(id).orElseThrow(GenreServiceImpl::missing);
        genre.rename(request.name()); // Keep the stable slug managed by the server.
        try {
            genres.flush();
        } catch (DataIntegrityViolationException exception) {
            throw DatabaseConflicts.translate(exception, "Genre already exists.");
        }
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        var genre = genres.findLockedById(id).orElseThrow(GenreServiceImpl::missing);
        var affected = timestamps.releasesWithGenre(id);
        genres.delete(genre); // release_genres cascades; releases and songs stay intact.
        genres.flush();
        timestamps.releases(affected);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Genre not found.");
    }
}
