package com.nhajc.server.library.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record SyncRequest(
        @NotNull Map<UUID, Instant> releases,
        @NotNull Map<UUID, Instant> playlists,
        @NotNull Map<UUID, Instant> artists,
        @NotNull Map<UUID, Instant> favoritedSongs,
        @NotNull Map<UUID, Instant> downloadedSongs) {}
