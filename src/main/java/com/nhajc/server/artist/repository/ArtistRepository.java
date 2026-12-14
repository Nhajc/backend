package com.nhajc.server.artist.repository;

import com.nhajc.server.artist.entity.Artist;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArtistRepository extends JpaRepository<Artist, UUID> {
    @Query("select count(r) > 0 from Release r join r.artists a where a.id = :id")
    boolean hasReleaseCredits(@Param("id") UUID id);

    @Query("select count(s) > 0 from Song s join s.artists a where a.id = :id")
    boolean hasSongCredits(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Artist a where a.id = :id")
    Optional<Artist> findLockedById(@Param("id") UUID id);
}
