package com.nhajc.server.library.repository;

import com.nhajc.server.library.entity.SavedRelease;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavedReleaseRepository extends LibraryEntryRepository<SavedRelease> {
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO user_saved_releases (user_id, release_id, created_at, last_activity_at)
                    SELECT :user, id, saved_at, saved_at
                    FROM releases
                    CROSS JOIN LATERAL (
                        SELECT GREATEST(clock_timestamp(), updated_at + interval '1 millisecond') AS saved_at
                    ) t
                    WHERE id = :item
                    ON CONFLICT (user_id, release_id) DO NOTHING
                    """,
            nativeQuery = true)
    void insertIfAbsent(@Param("user") UUID user, @Param("item") UUID item);
}
