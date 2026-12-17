package com.nhajc.server.library.dto;

import com.nhajc.server.artist.dto.ArtistResponse;
import com.nhajc.server.playlist.dto.PlaylistResponse;
import com.nhajc.server.release.dto.ReleaseResponse;
import com.nhajc.server.song.dto.SongResponse;
import java.util.List;
import java.util.UUID;

public record SyncResponse(
        List<ReleaseResponse> releases,
        List<PlaylistResponse> playlists,
        List<ArtistResponse> artists,
        List<SongResponse> songs,
        List<UUID> unsavedReleaseIds,
        List<UUID> unsavedPlaylistIds,
        List<UUID> unfollowedArtistIds,
        List<UUID> unfavoritedSongIds,
        List<UUID> unavailableReleaseIds,
        List<UUID> unavailablePlaylistIds,
        List<UUID> unavailableArtistIds,
        List<UUID> unavailableSongIds) {}
