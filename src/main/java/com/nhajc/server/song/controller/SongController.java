package com.nhajc.server.song.controller;

import com.nhajc.server.common.security.Actors;
import com.nhajc.server.song.entity.PlaySourceType;
import com.nhajc.server.song.service.SongService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SongController {
    private final SongService songs;

    public SongController(SongService songs) {
        this.songs = songs;
    }

    @GetMapping("/songs/{id}/audio/{quality}")
    public ResponseEntity<Void> audio(
            @PathVariable UUID id,
            @PathVariable String quality,
            @RequestParam(required = false) PlaySourceType sourceType,
            @RequestParam(required = false) UUID sourceId,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(songs.audioUrl(Actors.id(jwt), id, quality, sourceType, sourceId)))
                .build();
    }
}
