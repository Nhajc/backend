package com.nhajc.server.search.controller;

import com.nhajc.server.artist.dto.ArtistSummaryResponse;
import com.nhajc.server.common.dto.SliceResponse;
import com.nhajc.server.common.dto.TypedItemResponse;
import com.nhajc.server.common.pagination.PageRequests;
import com.nhajc.server.common.security.Actors;
import com.nhajc.server.genre.dto.GenreResponse;
import com.nhajc.server.playlist.dto.PlaylistSummaryResponse;
import com.nhajc.server.release.dto.ReleaseSummaryResponse;
import com.nhajc.server.search.service.SearchService;
import com.nhajc.server.song.dto.SongResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {
    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    public SliceResponse<TypedItemResponse<?>> all(
            @RequestParam String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.all(Actors.id(jwt), q, PageRequests.of(page, size));
    }

    @GetMapping("/songs")
    public SliceResponse<SongResponse> songs(
            @RequestParam String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.songs(Actors.id(jwt), q, PageRequests.of(page, size));
    }

    @GetMapping("/releases")
    public SliceResponse<ReleaseSummaryResponse> releases(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.releases(Actors.id(jwt), q, PageRequests.of(page, size));
    }

    @GetMapping("/playlists")
    public SliceResponse<PlaylistSummaryResponse> playlists(
            @RequestParam String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.playlists(Actors.id(jwt), q, PageRequests.of(page, size));
    }

    @GetMapping("/artists")
    public SliceResponse<ArtistSummaryResponse> artists(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.artists(Actors.id(jwt), q, PageRequests.of(page, size));
    }

    @GetMapping("/genres")
    public SliceResponse<GenreResponse> genres(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = PageRequests.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal Jwt jwt) {
        return search.genres(Actors.id(jwt), q, PageRequests.of(page, size));
    }
}
