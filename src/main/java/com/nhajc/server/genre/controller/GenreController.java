package com.nhajc.server.genre.controller;

import com.nhajc.server.common.dto.IdResponse;
import com.nhajc.server.common.dto.PageResponse;
import com.nhajc.server.common.pagination.PageRequests;
import com.nhajc.server.genre.dto.GenreRequest;
import com.nhajc.server.genre.dto.GenreResponse;
import com.nhajc.server.genre.service.GenreService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class GenreController {
    private final GenreService genres;

    public GenreController(GenreService genres) {
        this.genres = genres;
    }

    @PostMapping("/admin/genres")
    @ResponseStatus(HttpStatus.CREATED)
    public IdResponse create(@Valid @RequestBody GenreRequest request) {
        return new IdResponse(genres.create(request));
    }

    @GetMapping("/genres")
    public PageResponse<GenreResponse> list(
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size) {
        return genres.list(PageRequests.of(page, size));
    }

    @GetMapping("/admin/genres")
    public PageResponse<GenreResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size) {
        return genres.search(q, PageRequests.of(page, size));
    }

    @PutMapping("/admin/genres/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable UUID id, @Valid @RequestBody GenreRequest request) {
        genres.update(id, request);
    }

    @DeleteMapping("/admin/genres/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        genres.delete(id);
    }
}
