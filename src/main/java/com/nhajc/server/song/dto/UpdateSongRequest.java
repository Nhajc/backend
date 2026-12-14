package com.nhajc.server.song.dto;

import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;

public record UpdateSongRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        @NotNull @Size(min = 1, max = 20) List<@NotNull UUID> artistIds) {
    public UpdateSongRequest {
        title = title == null ? null : title.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
