package com.nhajc.server.song.dto;

import java.time.Instant;
import java.util.UUID;

public record SongUploadResponse(UUID id, int durationSeconds, Instant expiresAt) {}
