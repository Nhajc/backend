package com.nhajc.server.playlist.service;

import com.nhajc.server.playlist.dto.*;
import java.util.*;
import org.springframework.web.multipart.MultipartFile;

public interface PlaylistService {
    PlaylistResponse get(UUID actor, UUID id);

    PlaylistSummaryResponse create(UUID actor, PlaylistRequest request, MultipartFile file);

    PlaylistSummaryResponse update(UUID actor, UUID id, PlaylistRequest request, MultipartFile file);

    boolean deleteIfOwned(UUID actor, UUID id);

    void addSong(UUID actor, UUID id, UUID song);
}
