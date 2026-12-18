package com.nhajc.server.admin.service;

import com.nhajc.server.artist.repository.ArtistRepository;
import com.nhajc.server.common.repository.MediaTimestampRepository;
import com.nhajc.server.common.service.UserAccess;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.song.dto.SongRequest;
import com.nhajc.server.song.entity.Song;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.storage.ObjectStorageCleanup;
import java.util.HashSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SongManagementService {
    private final ReleaseRepository releases;
    private final SongRepository songs;
    private final ArtistRepository artists;
    private final ObjectStorageCleanup cleanup;
    private final UserAccess users;

    private final MediaTimestampRepository timestamps;

    public SongManagementService(
            ReleaseRepository releases,
            SongRepository songs,
            ArtistRepository artists,
            ObjectStorageCleanup cleanup,
            UserAccess users,
            MediaTimestampRepository timestamps) {
        this.timestamps = timestamps;
        this.releases = releases;
        this.songs = songs;
        this.artists = artists;
        this.cleanup = cleanup;
        this.users = users;
    }

    @Transactional
    public void update(UUID actor, UUID releaseId, UUID songId, SongRequest request) {
        users.require(actor);
        var song = lockedSong(releaseId, songId);
        if (new HashSet<>(request.artistIds()).size() != request.artistIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Artist IDs must not be repeated.");
        }
        var byId = artists.findAllById(request.artistIds()).stream().collect(Collectors.toMap(a -> a.getId(), a -> a));
        if (byId.size() != request.artistIds().size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Artist not found.");
        }
        if (song.getTitle().equals(request.title())
                && java.util.Objects.equals(song.getDescription(), request.description())
                && song.getArtists().stream().map(a -> a.getId()).toList().equals(request.artistIds())) return;
        song.clearArtistCredits();
        songs.flush();
        song.updateMetadata(
                request.title(), request.description(), request.artistIds().stream().map(byId::get).toList());
        songs.flush();
        var ids = java.util.List.of(songId);
        timestamps.songs(ids);
        timestamps.releases(java.util.List.of(releaseId));
        timestamps.playlists(timestamps.playlistsWithSongs(ids));
    }

    @Transactional
    public void delete(UUID actor, UUID releaseId, UUID songId) {
        users.require(actor);
        var song = lockedSong(releaseId, songId);
        song.getAudio().forEach(audio -> cleanup.enqueue(audio.getObjectKey()));
        var playlists = timestamps.playlistsWithSongs(java.util.List.of(songId));
        songs.delete(song);
        songs.flush();
        timestamps.releases(java.util.List.of(releaseId));
        timestamps.playlists(playlists);
        timestamps.artists(timestamps.artistsOnRelease(releaseId));
    }

    private Song lockedSong(UUID releaseId, UUID songId) {
        releases.findByIdForUpdate(releaseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Release not found."));
        return songs.findById(songId)
                .filter(song -> song.getRelease().getId().equals(releaseId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Song not found."));
    }
}
