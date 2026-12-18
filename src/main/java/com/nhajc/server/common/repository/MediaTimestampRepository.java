package com.nhajc.server.common.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Timestamp updates executed by the catalog and playlist write transactions. */
@Repository
public class MediaTimestampRepository {
    private final JdbcTemplate jdbc;

    public MediaTimestampRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void songs(Collection<UUID> ids) {
        touch("songs", "user_favorite_songs", "song_id", ids);
    }

    public void releases(Collection<UUID> ids) {
        touch("releases", "user_saved_releases", "release_id", ids);
    }

    public void artists(Collection<UUID> ids) {
        touch("artists", "user_followed_artists", "artist_id", ids);
    }

    public void playlists(Collection<UUID> ids) {
        touch("playlists", "user_saved_playlists", "playlist_id", ids);
    }

    private void touch(String table, String membershipTable, String itemColumn, Collection<UUID> ids) {
        if (ids.isEmpty()) return;
        jdbc.update(
                """
                UPDATE %s AS media
                SET updated_at = GREATEST(clock_timestamp(), media.updated_at + interval '1 millisecond',
                    (SELECT MAX(created_at) + interval '1 millisecond' FROM %s WHERE %s = media.id))
                WHERE media.id = ANY(?)
                """
                        .formatted(table, membershipTable, itemColumn),
                (Object) ids.toArray(UUID[]::new));
    }

    public List<UUID> playlistsWithSongs(Collection<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.queryForList(
                "SELECT DISTINCT playlist_id FROM playlist_songs WHERE song_id = ANY(?)",
                UUID.class,
                (Object) ids.toArray(UUID[]::new));
    }

    public List<UUID> playlistsWithRelease(UUID id) {
        return jdbc.queryForList(
                """
                SELECT DISTINCT ps.playlist_id FROM playlist_songs ps JOIN songs s ON s.id = ps.song_id
                WHERE s.release_id = ?
                """,
                UUID.class,
                id);
    }

    public List<UUID> songsOnRelease(UUID id) {
        return jdbc.queryForList("SELECT id FROM songs WHERE release_id = ?", UUID.class, id);
    }

    public List<UUID> artistsOnRelease(UUID id) {
        return jdbc.queryForList("SELECT artist_id FROM release_artists WHERE release_id = ?", UUID.class, id);
    }

    public List<UUID> releasesWithGenre(UUID id) {
        return jdbc.queryForList("SELECT release_id FROM release_genres WHERE genre_id = ?", UUID.class, id);
    }

    public void ownerChanged(UUID id) {
        playlists(jdbc.queryForList("SELECT id FROM playlists WHERE owner_id = ?", UUID.class, id));
    }

    public void artistProfileChanged(UUID id) {
        var songIds = jdbc.queryForList("SELECT song_id FROM song_artists WHERE artist_id = ?", UUID.class, id);
        var releaseIds =
                jdbc.queryForList(
                        """
                        SELECT release_id FROM release_artists WHERE artist_id = ?
                        UNION SELECT s.release_id FROM songs s JOIN song_artists sa ON sa.song_id = s.id
                        WHERE sa.artist_id = ?
                        """,
                        UUID.class,
                        id,
                        id);
        var discographyArtists =
                jdbc.queryForList(
                        """
                        SELECT ?::uuid
                        UNION SELECT artist_id FROM release_artists WHERE release_id IN (
                            SELECT release_id FROM release_artists WHERE artist_id = ?
                        )
                        """,
                        UUID.class,
                        id,
                        id);
        songs(songIds);
        releases(releaseIds);
        playlists(playlistsWithSongs(songIds));
        artists(discographyArtists);
    }
}
