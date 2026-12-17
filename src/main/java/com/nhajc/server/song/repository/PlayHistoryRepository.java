package com.nhajc.server.song.repository;

import com.nhajc.server.song.entity.PlaySourceType;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PlayHistoryRepository {
    private final JdbcTemplate jdbc;

    public PlayHistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(UUID actor, UUID song, PlaySourceType sourceType, UUID sourceId) {
        jdbc.update(
                """
                WITH play AS (
                    INSERT INTO user_play_history (id, user_id, song_id, played_at)
                    VALUES (?, ?, ?, clock_timestamp())
                    RETURNING user_id, song_id, played_at
                ), favorite AS (
                    UPDATE user_favorite_songs f SET last_activity_at = play.played_at
                    FROM play WHERE f.user_id = play.user_id AND f.song_id = play.song_id
                        AND f.last_activity_at < play.played_at
                ), followed AS (
                    UPDATE user_followed_artists f SET last_activity_at = play.played_at
                    FROM play JOIN song_artists sa ON sa.song_id = play.song_id
                    WHERE f.user_id = play.user_id AND f.artist_id = sa.artist_id
                        AND f.last_activity_at < play.played_at
                ), saved_release AS (
                    UPDATE user_saved_releases r SET last_activity_at = play.played_at
                    FROM play JOIN songs s ON s.id = play.song_id
                    WHERE ? = 'RELEASE' AND s.release_id = ? AND r.release_id = s.release_id
                        AND r.user_id = play.user_id AND r.last_activity_at < play.played_at
                )
                UPDATE user_saved_playlists p SET last_activity_at = play.played_at
                FROM play JOIN playlist_songs ps ON ps.song_id = play.song_id
                JOIN playlists pl ON pl.id = ps.playlist_id
                WHERE ? = 'PLAYLIST' AND ps.playlist_id = ? AND p.playlist_id = ps.playlist_id
                    AND p.user_id = play.user_id AND p.last_activity_at < play.played_at
                    AND (NOT pl.is_private OR pl.owner_id = play.user_id)
                """,
                UUID.randomUUID(),
                actor,
                song,
                sourceType == null ? null : sourceType.name(),
                sourceId,
                sourceType == null ? null : sourceType.name(),
                sourceId);
    }
}
