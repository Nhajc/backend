ALTER TABLE playlists DROP COLUMN revision;

ALTER TABLE artists ADD COLUMN updated_at timestamptz(3) NOT NULL DEFAULT clock_timestamp();
ALTER TABLE releases ADD COLUMN updated_at timestamptz(3) NOT NULL DEFAULT clock_timestamp();
ALTER TABLE songs ADD COLUMN updated_at timestamptz(3) NOT NULL DEFAULT clock_timestamp();
ALTER TABLE playlists ADD COLUMN updated_at timestamptz(3) NOT NULL DEFAULT clock_timestamp();

ALTER TABLE user_followed_artists RENAME COLUMN followed_at TO created_at;
ALTER TABLE user_followed_artists ALTER COLUMN created_at TYPE timestamptz(3);
ALTER TABLE user_followed_artists ADD COLUMN last_activity_at timestamptz(3);
UPDATE user_followed_artists SET last_activity_at = created_at;
ALTER TABLE user_followed_artists ALTER COLUMN last_activity_at SET NOT NULL,
    ALTER COLUMN last_activity_at SET DEFAULT CURRENT_TIMESTAMP;
CREATE INDEX ON user_followed_artists (user_id, last_activity_at DESC);

ALTER TABLE user_favorite_songs RENAME COLUMN favorited_at TO created_at;
ALTER TABLE user_favorite_songs ALTER COLUMN created_at TYPE timestamptz(3);
ALTER TABLE user_favorite_songs ADD COLUMN last_activity_at timestamptz(3);
UPDATE user_favorite_songs SET last_activity_at = created_at;
ALTER TABLE user_favorite_songs ALTER COLUMN last_activity_at SET NOT NULL,
    ALTER COLUMN last_activity_at SET DEFAULT CURRENT_TIMESTAMP;
CREATE INDEX ON user_favorite_songs (user_id, last_activity_at DESC);

ALTER TABLE user_saved_releases ALTER COLUMN last_activity_at TYPE timestamptz(3);
ALTER TABLE user_saved_releases ADD COLUMN created_at timestamptz(3);
UPDATE user_saved_releases SET created_at = last_activity_at;
ALTER TABLE user_saved_releases ALTER COLUMN created_at SET NOT NULL,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE user_saved_playlists ALTER COLUMN last_activity_at TYPE timestamptz(3);
ALTER TABLE user_saved_playlists ADD COLUMN created_at timestamptz(3);
UPDATE user_saved_playlists SET created_at = last_activity_at;
ALTER TABLE user_saved_playlists ALTER COLUMN created_at SET NOT NULL,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX ON user_favorite_songs (song_id);
CREATE INDEX ON user_followed_artists (artist_id);
CREATE INDEX ON playlist_songs (song_id);
