package com.nhajc.server.musicmap;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Small dedicated JPA model: region statistics never reuse audio URL request history. */
public final class MusicMapEntities {
    private MusicMapEntities() {}

    @Entity(name = "MusicRegion")
    @Table(name = "music_regions")
    public static class Region {
        @Id public String code;
        public String name;
        public String version;

        @Column(name = "center_lat")
        public double centerLat;

        @Column(name = "center_lon")
        public double centerLon;

        public double west, south, east, north;

        public Region() {}
    }

    @Entity(name = "MusicConsent")
    @Table(name = "music_map_consents")
    public static class Consent {
        @Id
        @Column(name = "user_id")
        public UUID userId;

        public boolean enabled;
        public UUID epoch;

        @Column(name = "changed_at")
        public Instant changedAt;

        public Consent() {}
    }

    @Entity(name = "MusicConfirmation")
    @Table(name = "music_region_confirmations")
    public static class Confirmation {
        @Id public UUID id;

        @Column(name = "user_id")
        public UUID userId;

        public UUID epoch;

        @Column(name = "region_code")
        public String regionCode;

        @Column(name = "confirmed_at")
        public Instant confirmedAt;

        @Column(name = "expires_at")
        public Instant expiresAt;

        public Confirmation() {}
    }

    @Entity(name = "MusicEvent")
    @Table(name = "music_listening_events")
    public static class ListenEvent {
        @Id public UUID id;

        @Column(name = "user_id")
        public UUID userId;

        @Column(name = "song_id")
        public UUID songId;

        @Column(name = "confirmation_id")
        public UUID confirmationId;

        public UUID epoch;

        @Column(name = "region_code")
        public String regionCode;

        @Column(name = "started_at")
        public Instant startedAt;

        @Column(name = "elapsed_ms")
        public long elapsedMs;

        @Column(name = "received_at")
        public Instant receivedAt;

        public ListenEvent() {}
    }

    @Entity(name = "MusicArtistRegion")
    @Table(name = "music_artist_regions")
    public static class ArtistRegion {
        @Id public UUID id;

        @Column(name = "artist_id")
        public UUID artistId;

        @Column(name = "region_code")
        public String regionCode;

        public String kind;
        public String note;

        public ArtistRegion() {}
    }

    @Entity(name = "MusicPlaylistRegion")
    @Table(name = "music_playlist_regions")
    public static class PlaylistRegion {
        @Id public UUID id;

        @Column(name = "playlist_id")
        public UUID playlistId;

        @Column(name = "region_code")
        public String regionCode;

        public int position;

        public PlaylistRegion() {}
    }

    @Entity(name = "MusicSnapshot")
    @Table(name = "music_map_snapshots")
    public static class Snapshot {
        @Id public UUID id;

        @Column(name = "as_of")
        public Instant asOf;

        public boolean valid;

        public Snapshot() {}
    }

    @Entity(name = "MusicRankGroup")
    @Table(name = "music_rank_groups")
    public static class RankGroup {
        @Id public String id;

        @Column(name = "snapshot_id")
        public UUID snapshotId;

        @Column(name = "region_code")
        public String regionCode;

        public int period;
        public long listeners;

        @Column(name = "top_ids", columnDefinition = "text")
        public String topIds;

        public RankGroup() {}
    }
}
