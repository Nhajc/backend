package com.nhajc.server.library.repository;

import com.nhajc.server.library.entity.FollowedArtist;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FollowedArtistRepository extends LibraryEntryRepository<FollowedArtist> {
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO user_followed_artists (user_id, artist_id, created_at, last_activity_at)
                    SELECT :user, id, saved_at, saved_at
                    FROM artists
                    CROSS JOIN LATERAL (
                        SELECT GREATEST(clock_timestamp(), updated_at + interval '1 millisecond') AS saved_at
                    ) t
                    WHERE id = :item
                    ON CONFLICT (user_id, artist_id) DO NOTHING
                    """,
            nativeQuery = true)
    void insertIfAbsent(@Param("user") UUID user, @Param("item") UUID item);
}
