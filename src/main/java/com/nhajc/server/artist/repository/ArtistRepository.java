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
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Artist a where a.id = :id")
    Optional<Artist> findLockedById(@Param("id") UUID id);
}