package com.nhajc.server.musicmap;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class MusicMapDtos {
    private MusicMapDtos() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RegionView(
            String code,
            String name,
            double centerLat,
            double centerLon,
            double west,
            double south,
            double east,
            double north) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Catalog(String version, List<RegionView> regions) {}

    public record RegionStatus(String code, String name, int intensity, String dataStatus) {}

    public record Overview(
            String version, UUID snapshotId, Instant asOf, int period, boolean stale, List<RegionStatus> regions) {}

    public record ArtistView(UUID id, String name, String avatarUrl) {}

    public record ArtistLink(UUID linkId, ArtistView artist, String kind, String note) {}

    public record PlaylistView(UUID id, String title, String coverUrl, String owner) {}

    public record SongView(
            UUID id,
            String title,
            int trackNumber,
            int durationSeconds,
            List<ArtistView> artists,
            UUID releaseId,
            String releaseTitle,
            String coverUrl) {}

    public record Detail(
            RegionView region,
            UUID snapshotId,
            Instant asOf,
            int period,
            boolean stale,
            String dataStatus,
            int intensity,
            List<SongView> songs,
            List<ArtistLink> artists,
            List<PlaylistView> playlists) {}

    public record Preferences(
            boolean enabled,
            UUID epoch,
            UUID confirmationId,
            String regionCode,
            Instant confirmedAt,
            Instant expiresAt) {}

    public record PreferenceRequest(@NotNull Boolean enabled, @Pattern(regexp = "[0-9]{2}") String regionCode) {}

    // Older clients may still send elapsedMs; starts no longer require a duration threshold.
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ListenInput(
            @NotNull UUID id,
            @NotNull UUID songId,
            @NotNull UUID confirmationId,
            @NotNull UUID epoch,
            @NotNull Instant startedAt) {}

    public record ListenBatch(@NotNull @Size(min = 1, max = 50) List<@NotNull @Valid ListenInput> events) {}

    public record ListenResult(UUID id, String status) {}

    public record BatchResult(List<ListenResult> results) {}

    public record Candidate(UUID id, String title, String imageUrl) {}

    public record ArtistAssignment(
            @NotNull UUID artistId,
            @Pattern(regexp = "ORIGIN|BASE") @NotNull String kind,
            @NotBlank @Size(max = 500) String note) {}

    public record PlaylistAssignments(@NotNull @Size(max = 50) List<@NotNull UUID> playlistIds) {}
}
