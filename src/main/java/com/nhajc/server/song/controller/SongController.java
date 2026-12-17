package com.nhajc.server.song.controller;

import com.nhajc.server.song.service.SongService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SongController {
    private final SongService songs;

    public SongController(SongService songs) {
        this.songs = songs;
    }

    @GetMapping("/songs/{id}/audio/{quality}")
    public ResponseEntity<Void> audio(@PathVariable UUID id, @PathVariable String quality) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(songs.audioUrl(id, quality))).build();
    }
}
