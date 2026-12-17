package com.nhajc.server.library.controller;

import com.nhajc.server.common.security.Actors;
import com.nhajc.server.library.dto.SyncRequest;
import com.nhajc.server.library.dto.SyncResponse;
import com.nhajc.server.library.entity.ItemType;
import com.nhajc.server.library.service.LibraryService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/library")
public class LibraryController {
    private final LibraryService library;

    public LibraryController(LibraryService library) {
        this.library = library;
    }

    @PostMapping("/sync")
    public SyncResponse sync(@Valid @RequestBody SyncRequest request, @AuthenticationPrincipal Jwt jwt) {
        return library.sync(Actors.id(jwt), request);
    }

    @PutMapping("/releases/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRelease(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.save(Actors.id(jwt), ItemType.RELEASE, id);
    }

    @DeleteMapping("/releases/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsaveRelease(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.remove(Actors.id(jwt), ItemType.RELEASE, id);
    }

    @PutMapping("/playlists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void savePlaylist(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.save(Actors.id(jwt), ItemType.PLAYLIST, id);
    }

    @DeleteMapping("/playlists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePlaylist(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.remove(Actors.id(jwt), ItemType.PLAYLIST, id);
    }

    @PutMapping("/artists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void followArtist(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.save(Actors.id(jwt), ItemType.ARTIST, id);
    }

    @DeleteMapping("/artists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollowArtist(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.remove(Actors.id(jwt), ItemType.ARTIST, id);
    }

    @PutMapping("/songs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void favoriteSong(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.save(Actors.id(jwt), ItemType.SONG, id);
    }

    @DeleteMapping("/songs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfavoriteSong(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        library.remove(Actors.id(jwt), ItemType.SONG, id);
    }
}
