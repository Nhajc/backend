package com.nhajc.server.library.repository;

import com.nhajc.server.library.entity.ItemType;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LibrarySyncRepository {
    private final JdbcTemplate jdbc;

    public LibrarySyncRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<UUID, Instant> savedReleases(UUID actor) {
        return times("SELECT release_id, created_at FROM user_saved_releases WHERE user_id = ?", actor);
    }

    public Map<UUID, Instant> savedPlaylists(UUID actor) {
        return times(
                """
                SELECT p.id, l.created_at FROM user_saved_playlists l
                JOIN playlists p ON p.id = l.playlist_id
                WHERE l.user_id = ? AND (NOT p.is_private OR p.owner_id = l.user_id)
                """,
                actor);
    }

    public Map<UUID, Instant> favorites(UUID actor) {
        return times("SELECT song_id, created_at FROM user_favorite_songs WHERE user_id = ?", actor);
    }

    public Map<UUID, Instant> follows(UUID actor) {
        return times("SELECT artist_id, created_at FROM user_followed_artists WHERE user_id = ?", actor);
    }

    public Map<UUID, Instant> versions(ItemType type, Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        String table =
                switch (type) {
                    case RELEASE -> "releases";
                    case PLAYLIST -> "playlists";
                    case SONG -> "songs";
                    case ARTIST -> "artists";
                };
        return times("SELECT id, updated_at FROM " + table + " WHERE id = ANY(?)", (Object) ids.toArray(UUID[]::new));
    }

    private Map<UUID, Instant> times(String sql, Object arg) {
        var times = new HashMap<UUID, Instant>();
        jdbc.query(
                sql,
                rs -> {
                    times.put(rs.getObject(1, UUID.class), rs.getTimestamp(2).toInstant());
                },
                arg);
        return times;
    }

    public Map<UUID, List<UUID>> playlistSongs(Collection<UUID> ids) {
        return links(
                "SELECT playlist_id, song_id FROM playlist_songs WHERE playlist_id = ANY(?) ORDER BY playlist_id, position",
                ids);
    }

    public Map<UUID, List<UUID>> releaseSongs(Collection<UUID> ids) {
        return links(
                "SELECT release_id, id FROM songs WHERE release_id = ANY(?) ORDER BY release_id, track_number, id",
                ids);
    }

    public Map<UUID, List<UUID>> releaseGenres(Collection<UUID> ids) {
        return links(
                "SELECT release_id, genre_id FROM release_genres WHERE release_id = ANY(?) ORDER BY genre_id", ids);
    }

    public Map<UUID, List<UUID>> discographies(Collection<UUID> ids) {
        return links(
                """
                SELECT ra.artist_id, r.id FROM release_artists ra
                JOIN releases r ON r.id = ra.release_id
                WHERE ra.artist_id = ANY(?) ORDER BY ra.artist_id, r.release_date DESC, r.id
                """,
                ids);
    }

    private Map<UUID, List<UUID>> links(String sql, Collection<UUID> ids) {
        var result = new HashMap<UUID, List<UUID>>();
        ids.forEach(id -> result.put(id, new ArrayList<>()));
        if (ids.isEmpty()) return result;
        jdbc.query(
                sql,
                rs -> {
                    result.get(rs.getObject(1, UUID.class)).add(rs.getObject(2, UUID.class));
                },
                (Object) ids.toArray(UUID[]::new));
        return result;
    }

    public Set<UUID> unavailablePlaylists(UUID actor, Set<UUID> known) {
        if (known.isEmpty()) return Set.of();
        var missing = new HashSet<>(known);
        missing.removeAll(
                jdbc.queryForList(
                        "SELECT id FROM playlists WHERE id = ANY(?) AND (NOT is_private OR owner_id = ?)",
                        UUID.class,
                        known.toArray(UUID[]::new),
                        actor));
        return missing;
    }
}
