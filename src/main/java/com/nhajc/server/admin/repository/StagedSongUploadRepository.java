package com.nhajc.server.admin.repository;

import com.nhajc.server.admin.entity.StagedSongUpload;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface StagedSongUploadRepository extends Repository<StagedSongUpload, UUID> {
    List<StagedSongUpload> findByReleaseId(UUID releaseId);
}
