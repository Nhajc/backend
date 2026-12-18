CREATE TABLE music_regions (
 code varchar(2) PRIMARY KEY, name text NOT NULL, version text NOT NULL,
 center_lat double precision NOT NULL, center_lon double precision NOT NULL,
 west double precision NOT NULL, south double precision NOT NULL,
 east double precision NOT NULL, north double precision NOT NULL
);
CREATE TABLE music_map_consents (
 user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
 enabled boolean NOT NULL DEFAULT false, epoch uuid NOT NULL, changed_at timestamptz NOT NULL
);
CREATE TABLE music_region_confirmations (
 id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 epoch uuid NOT NULL, region_code varchar(2) NOT NULL REFERENCES music_regions(code),
 confirmed_at timestamptz NOT NULL, expires_at timestamptz NOT NULL,
 CHECK(expires_at > confirmed_at)
);
CREATE INDEX music_confirmation_actor ON music_region_confirmations(user_id, confirmed_at DESC);
CREATE TABLE music_listening_events (
 id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 song_id uuid NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
 confirmation_id uuid NOT NULL REFERENCES music_region_confirmations(id) ON DELETE CASCADE,
 epoch uuid NOT NULL, region_code varchar(2) NOT NULL REFERENCES music_regions(code),
 started_at timestamptz NOT NULL, elapsed_ms bigint NOT NULL CHECK(elapsed_ms > 0),
 received_at timestamptz NOT NULL
);
CREATE INDEX music_events_window ON music_listening_events(started_at, region_code, song_id);
CREATE INDEX music_events_actor ON music_listening_events(user_id, epoch);
CREATE TABLE music_artist_regions (
 id uuid PRIMARY KEY, artist_id uuid NOT NULL REFERENCES artists(id) ON DELETE CASCADE,
 region_code varchar(2) NOT NULL REFERENCES music_regions(code),
 kind varchar(10) NOT NULL CHECK(kind IN ('ORIGIN','BASE')), note text NOT NULL,
 UNIQUE(artist_id, region_code, kind)
);
CREATE INDEX music_artist_region ON music_artist_regions(region_code);
CREATE TABLE music_playlist_regions (
 id uuid PRIMARY KEY, playlist_id uuid NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
 region_code varchar(2) NOT NULL REFERENCES music_regions(code), position integer NOT NULL CHECK(position>=0),
 UNIQUE(playlist_id, region_code), UNIQUE(region_code, position)
);
CREATE TABLE music_map_snapshots (
 id uuid PRIMARY KEY, as_of timestamptz NOT NULL, valid boolean NOT NULL DEFAULT true
);
CREATE INDEX music_snapshot_latest ON music_map_snapshots(as_of DESC);
CREATE TABLE music_rank_groups (
 id varchar(80) PRIMARY KEY,
 snapshot_id uuid NOT NULL REFERENCES music_map_snapshots(id) ON DELETE CASCADE,
 region_code varchar(2) NOT NULL, period integer NOT NULL CHECK(period IN (7,30)),
 listeners bigint NOT NULL CHECK(listeners>=0), top_ids text NOT NULL,
 UNIQUE(snapshot_id,region_code,period)
);
