package com.nhajc.server.admin.controller;

import com.nhajc.server.admin.service.SongManagementService;
import com.nhajc.server.common.security.Actors;
import com.nhajc.server.song.dto.UpdateSongRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/releases/{releaseId}/songs/{songId}")
public class SongManagementController {
    private final SongManagementService songs;

    public SongManagementController(SongManagementService songs) {
        this.songs = songs;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(
            @PathVariable UUID releaseId,
            @PathVariable UUID songId,
            @Valid @RequestBody UpdateSongRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        songs.update(Actors.id(jwt), releaseId, songId, request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID releaseId, @PathVariable UUID songId, @AuthenticationPrincipal Jwt jwt) {
        songs.delete(Actors.id(jwt), releaseId, songId);
    }
}
