package com.nhajc.server.song.service;

import com.nhajc.server.song.entity.PlaySourceType;
import java.util.UUID;

public interface SongService {
    String audioUrl(UUID actor, UUID id, String quality, PlaySourceType sourceType, UUID sourceId);
}
