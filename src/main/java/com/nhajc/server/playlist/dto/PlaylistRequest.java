package com.nhajc.server.playlist.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PlaylistRequest(
        @NotBlank @Size(max = 255) String title,
        @NotNull Boolean isPrivate,
        @NotNull @Size(max = 1000) List<@NotNull UUID> songIds,
        Instant updatedAt) {
    public PlaylistRequest(String title, Boolean isPrivate, List<UUID> songIds) {
        this(title, isPrivate, songIds, null);
    }

    public PlaylistRequest {
        title = title == null ? null : title.strip();
    }
}
