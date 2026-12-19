-- V15 is already deployed. Preserve its history and migrate the existing data.
ALTER TABLE music_regions RENAME TO music_map_regions;
ALTER TABLE music_region_confirmations RENAME TO music_map_region_confirmations;
ALTER TABLE music_listening_events RENAME TO music_map_listening_events;
ALTER TABLE music_artist_regions RENAME TO music_map_artist_regions;
ALTER TABLE music_playlist_regions RENAME TO music_map_playlist_regions;

-- An epoch is one account's consent period, not a second copy of account data.
DO $$ BEGIN
    IF EXISTS (
        SELECT epoch FROM (
            SELECT epoch,user_id FROM music_map_consents
            UNION SELECT epoch,user_id FROM music_map_region_confirmations
        ) periods GROUP BY epoch HAVING count(DISTINCT user_id)>1
    ) THEN RAISE EXCEPTION 'A music-map consent epoch belongs to multiple accounts'; END IF;
    IF EXISTS (
        SELECT 1 FROM music_map_listening_events e
        JOIN music_map_region_confirmations c ON c.id=e.confirmation_id
        WHERE (e.user_id,e.epoch,e.region_code) IS DISTINCT FROM (c.user_id,c.epoch,c.region_code)
    ) THEN RAISE EXCEPTION 'A music-map event disagrees with its region confirmation'; END IF;
END $$;

CREATE TABLE music_map_consent_periods (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    UNIQUE(id,user_id)
);
CREATE INDEX music_map_consent_period_user ON music_map_consent_periods(user_id);
INSERT INTO music_map_consent_periods(id,user_id)
SELECT epoch,user_id FROM music_map_consents
UNION SELECT epoch,user_id FROM music_map_region_confirmations;

ALTER TABLE music_map_consents RENAME COLUMN epoch TO consent_period_id;
ALTER TABLE music_map_consents ADD CONSTRAINT music_map_current_period_unique UNIQUE(consent_period_id);
ALTER TABLE music_map_consents ADD CONSTRAINT music_map_current_period_owner
    FOREIGN KEY(consent_period_id,user_id) REFERENCES music_map_consent_periods(id,user_id);

DROP INDEX music_confirmation_actor;
ALTER TABLE music_map_region_confirmations DROP COLUMN user_id;
ALTER TABLE music_map_region_confirmations RENAME COLUMN epoch TO consent_period_id;
ALTER TABLE music_map_region_confirmations ADD CONSTRAINT music_map_confirmation_period
    FOREIGN KEY(consent_period_id) REFERENCES music_map_consent_periods(id) ON DELETE CASCADE;
ALTER TABLE music_map_region_confirmations ADD CONSTRAINT music_map_confirmation_province
    CHECK(region_code ~ '^[0-9]{2}$');
CREATE INDEX music_map_confirmation_period_time
    ON music_map_region_confirmations(consent_period_id,confirmed_at DESC);

DROP INDEX music_events_actor;
DROP INDEX music_events_window;
ALTER TABLE music_map_listening_events DROP COLUMN user_id, DROP COLUMN epoch, DROP COLUMN region_code,
    DROP COLUMN elapsed_ms;
CREATE INDEX music_map_event_window ON music_map_listening_events(started_at,song_id);
CREATE INDEX music_map_event_confirmation ON music_map_listening_events(confirmation_id);

-- VN is an explicit catalog scope, so national rankings can have the same FK as provinces.
INSERT INTO music_map_regions(code,name,version,center_lat,center_lon,west,south,east,north)
VALUES ('VN','Việt Nam',coalesce((SELECT version FROM music_map_regions LIMIT 1),'vn-8b78ba511871'),
        16.0,108.5,102.0,6.0,118.0,24.0);

CREATE TABLE music_map_rankings (
    id uuid PRIMARY KEY,
    snapshot_id uuid NOT NULL REFERENCES music_map_snapshots(id) ON DELETE CASCADE,
    region_code varchar(2) NOT NULL REFERENCES music_map_regions(code),
    period_days integer NOT NULL CHECK(period_days IN (7,30)),
    listener_count bigint NOT NULL CHECK(listener_count>=0),
    UNIQUE(snapshot_id,region_code,period_days)
);
CREATE TABLE music_map_ranking_songs (
    id uuid PRIMARY KEY,
    ranking_id uuid NOT NULL REFERENCES music_map_rankings(id) ON DELETE CASCADE,
    song_id uuid NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
    position integer NOT NULL CHECK(position BETWEEN 1 AND 20),
    UNIQUE(ranking_id,song_id), UNIQUE(ranking_id,position)
);
CREATE INDEX music_map_ranking_song ON music_map_ranking_songs(song_id);

INSERT INTO music_map_rankings(id,snapshot_id,region_code,period_days,listener_count)
SELECT gen_random_uuid(),snapshot_id,region_code,period,listeners FROM music_rank_groups;
INSERT INTO music_map_ranking_songs(id,ranking_id,song_id,position)
SELECT gen_random_uuid(),r.id,s.id,entry.position::integer
FROM music_rank_groups old
JOIN music_map_rankings r ON (r.snapshot_id,r.region_code,r.period_days)=(old.snapshot_id,old.region_code,old.period)
CROSS JOIN LATERAL unnest(string_to_array(old.top_ids,',')) WITH ORDINALITY AS entry(song_id,position)
JOIN songs s ON s.id=entry.song_id::uuid;
DROP TABLE music_rank_groups;

COMMENT ON TABLE music_map_listening_events IS 'Actual playback starts with confirmed region and consent; audio URL requests are excluded.';
COMMENT ON TABLE music_map_rankings IS 'Rebuildable snapshot projection: one region and period per snapshot.';
COMMENT ON TABLE music_map_ranking_songs IS 'Ordered song membership of a ranking; no CSV IDs.';
