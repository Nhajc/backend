ALTER TABLE playlists ADD COLUMN revision bigint NOT NULL DEFAULT 0;
ALTER TABLE playlists ADD CONSTRAINT playlists_revision_nonnegative CHECK (revision >= 0);
