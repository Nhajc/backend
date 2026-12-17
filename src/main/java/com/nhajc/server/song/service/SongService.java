package com.nhajc.server.song.service;

import java.util.UUID;

public interface SongService {
    String audioUrl(UUID id, String quality);
}
