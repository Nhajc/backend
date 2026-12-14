package com.nhajc.server.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

@Entity
@Table(name = "staged_song_uploads")
public class StagedSongUpload {
    @Id private UUID id;

    @Column(name = "release_id", nullable = false)
    private UUID releaseId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "low_key", nullable = false, columnDefinition = "text")
    private String lowKey;

    @Column(name = "medium_key", nullable = false, columnDefinition = "text")
    private String mediumKey;

    @Column(name = "high_key", nullable = false, columnDefinition = "text")
    private String highKey;

    @Column(name = "lossless_key", nullable = false, columnDefinition = "text")
    private String losslessKey;

    @Column(name = "cover_key", columnDefinition = "text")
    private String coverKey;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected StagedSongUpload() {}

    public List<String> getObjectKeys() {
        return Stream.of(lowKey, mediumKey, highKey, losslessKey, coverKey).filter(Objects::nonNull).toList();
    }
}
