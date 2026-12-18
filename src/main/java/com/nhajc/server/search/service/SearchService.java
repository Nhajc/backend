package com.nhajc.server.search.service;

import com.nhajc.server.artist.dto.ArtistSummaryResponse;
import com.nhajc.server.common.dto.SliceResponse;
import com.nhajc.server.common.dto.TypedItemResponse;
import com.nhajc.server.genre.dto.GenreResponse;
import com.nhajc.server.playlist.dto.PlaylistSummaryResponse;
import com.nhajc.server.release.dto.ReleaseSummaryResponse;
import com.nhajc.server.song.dto.SongResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface SearchService {
    SliceResponse<TypedItemResponse<?>> all(UUID actor, String q, Pageable page);

    SliceResponse<SongResponse> songs(UUID actor, String q, Pageable page);

    SliceResponse<ReleaseSummaryResponse> releases(UUID actor, String q, Pageable page);

    SliceResponse<PlaylistSummaryResponse> playlists(UUID actor, String q, Pageable page);

    SliceResponse<ArtistSummaryResponse> artists(UUID actor, String q, Pageable page);

    SliceResponse<GenreResponse> genres(UUID actor, String q, Pageable page);
}
