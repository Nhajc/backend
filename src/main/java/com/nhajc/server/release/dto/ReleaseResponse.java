package com.nhajc.server.release.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.nhajc.server.song.dto.SongSummaryResponse;
import java.util.List;
import java.util.UUID;

public record ReleaseResponse(
        @JsonUnwrapped ReleaseSummaryResponse summary, List<SongSummaryResponse> songs, List<UUID> genreIds) {}
