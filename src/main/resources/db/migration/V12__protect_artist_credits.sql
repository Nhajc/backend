-- Catalog credits must not disappear implicitly when an artist is deleted.
-- Keep the release/song side cascading so deleting a release still removes its credit rows.
ALTER TABLE release_artists
    DROP CONSTRAINT release_artists_artist_id_fkey,
    ADD CONSTRAINT release_artists_artist_id_fkey
        FOREIGN KEY (artist_id) REFERENCES artists (id) ON DELETE RESTRICT;

ALTER TABLE song_artists
    DROP CONSTRAINT song_artists_artist_id_fkey,
    ADD CONSTRAINT song_artists_artist_id_fkey
        FOREIGN KEY (artist_id) REFERENCES artists (id) ON DELETE RESTRICT;
