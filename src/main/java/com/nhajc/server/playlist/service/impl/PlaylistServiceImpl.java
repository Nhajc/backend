package com.nhajc.server.playlist.service.impl;

import com.nhajc.server.common.repository.MediaTimestampRepository;
import com.nhajc.server.common.service.*;
import com.nhajc.server.library.repository.SavedPlaylistRepository;
import com.nhajc.server.playlist.dto.*;
import com.nhajc.server.playlist.entity.*;
import com.nhajc.server.playlist.repository.*;
import com.nhajc.server.playlist.service.PlaylistService;
import com.nhajc.server.song.entity.Song;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.storage.ImageStorage;
import com.nhajc.server.storage.ObjectStorageCleanup;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlaylistServiceImpl implements PlaylistService {
    private final PlaylistRepository playlists;
    private final PlaylistSongRepository entries;
    private final SongRepository songs;
    private final SavedPlaylistRepository saved;
    private final UserAccess users;
    private final MediaViews views;
    private final ImageStorage images;
    private final ObjectStorageCleanup cleanup;
    private final TransactionTemplate transaction;

    private final MediaTimestampRepository timestamps;

    public PlaylistServiceImpl(
            PlaylistRepository playlists,
            PlaylistSongRepository entries,
            SongRepository songs,
            SavedPlaylistRepository saved,
            UserAccess users,
            MediaViews views,
            ImageStorage images,
            ObjectStorageCleanup cleanup,
            PlatformTransactionManager manager,
            MediaTimestampRepository timestamps) {
        this.timestamps = timestamps;
        this.playlists = playlists;
        this.entries = entries;
        this.songs = songs;
        this.saved = saved;
        this.users = users;
        this.views = views;
        this.images = images;
        this.cleanup = cleanup;
        this.transaction = new TransactionTemplate(manager);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PlaylistResponse get(UUID actor, UUID id) {
        users.require(actor);
        Playlist playlist = playlists.findById(id).orElseThrow(PlaylistServiceImpl::missing);
        if (playlist.isPrivate() && !playlist.getOwner().getId().equals(actor)) throw missing();
        return response(actor, id);
    }

    @Override
    public PlaylistSummaryResponse create(UUID actor, PlaylistRequest request, MultipartFile file) {
        users.require(actor);
        requireUnique(request.songIds());
        UUID id = UUID.randomUUID();
        String key = images.upload("covers/playlists/" + id + "/cover", images.fromMultipart(file));
        return transaction.execute(status -> {
            var owner = users.lock(actor);
            if (playlists.countByOwner_Id(actor) >= 200) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "You can own at most 200 playlists.");
            }
            var playlist = new Playlist(id, request.title(), request.isPrivate(), owner);
            playlist.setCoverObjectKey(key);
            playlists.saveAndFlush(playlist);
            saved.insertIfAbsent(actor, id);
            replaceSongs(playlist, request.songIds());
            cleanup.completeUpload(key);
            entries.flush();
            return summary(actor, playlist, request.songIds().size());
        });
    }

    @Override
    public PlaylistSummaryResponse update(UUID actor, UUID id, PlaylistRequest request, MultipartFile file) {
        users.require(actor);
        if (request.updatedAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "updatedAt is required.");
        }
        requireUnique(request.songIds());
        transaction.executeWithoutResult(status -> requireOwner(actor, playlists.findById(id)));
        String key = images.upload("covers/playlists/" + id + "/cover", images.fromMultipart(file));
        return transaction.execute(status -> {
            var playlist = owned(actor, id);
            var createdAt = saved.createdIds(actor, List.of(id)).get(id);
            if (!request.updatedAt().equals(MediaViews.effectiveUpdatedAt(playlist.getUpdatedAt(), createdAt))) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Playlist changed. Reload before saving your edits.");
            }
            var replaced = !entries.songIds(id).equals(request.songIds());
            var changed =
                    replaced
                            || key != null
                            || !playlist.getTitle().equals(request.title())
                            || playlist.isPrivate() != request.isPrivate();
            if (changed) {
                if (request.isPrivate() && !playlist.isPrivate()) saved.deleteOthers(id, actor);
                playlist.update(request.title(), request.isPrivate());
                if (replaced) replaceSongs(playlist, request.songIds());
            }
            if (key != null) {
                cleanup.enqueue(playlist.getCoverObjectKey());
                playlist.setCoverObjectKey(key);
                cleanup.completeUpload(key);
            }
            if (changed) saved.touch(actor, id, Instant.now());
            entries.flush();
            if (changed) timestamps.playlists(List.of(id));
            return summary(actor, playlist, request.songIds().size());
        });
    }

    @Override
    @Transactional
    public boolean deleteIfOwned(UUID actor, UUID id) {
        var found = playlists.findLockedById(id);
        if (found.isEmpty() || !found.get().getOwner().getId().equals(actor)) return false;
        var playlist = found.get();
        cleanup.enqueue(playlist.getCoverObjectKey());
        playlists.delete(playlist);
        return true;
    }

    @Override
    @Transactional
    public void addSong(UUID actor, UUID id, UUID songId) {
        var playlist = owned(actor, id);
        var key = new PlaylistSongId(id, songId);
        if (entries.existsById(key)) return;
        var song =
                songs.findById(songId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Song not found."));
        if (entries.countById_PlaylistId(id) >= 1000) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Playlist can contain at most 1000 songs.");
        }
        entries.save(new PlaylistSong(playlist, song, entries.lastPosition(id) + 1));
        saved.touch(actor, id, Instant.now());
        entries.flush();
        timestamps.playlists(List.of(id));
    }

    private void replaceSongs(Playlist playlist, List<UUID> songIds) {
        var byId = new HashMap<UUID, Song>();
        songs.findAllById(songIds).forEach(song -> byId.put(song.getId(), song));
        if (byId.size() != songIds.size()) {
            var missing = songIds.stream().filter(id -> !byId.containsKey(id)).toList();
            var error = new ResponseStatusException(HttpStatus.NOT_FOUND, "Song not found.");
            error.getBody().setProperty("songIds", missing);
            throw error;
        }
        entries.deleteByPlaylist(playlist.getId());
        for (int position = 0; position < songIds.size(); position++) {
            entries.save(new PlaylistSong(playlist, byId.get(songIds.get(position)), position));
        }
    }

    private static void requireUnique(List<UUID> songIds) {
        if (new HashSet<>(songIds).size() != songIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Song IDs must not be repeated.");
        }
    }

    private Playlist owned(UUID actor, UUID id) {
        users.require(actor);
        return requireOwner(actor, playlists.findLockedById(id));
    }

    private static Playlist requireOwner(UUID actor, Optional<Playlist> found) {
        var playlist = found.orElseThrow(PlaylistServiceImpl::missing);
        if (!playlist.getOwner().getId().equals(actor)) {
            if (playlist.isPrivate()) throw missing();
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the playlist owner can modify it.");
        }
        return playlist;
    }

    private PlaylistResponse response(UUID actor, UUID id) {
        var ids = entries.songIds(id);
        var mapped = views.songs(ids, actor);
        return new PlaylistResponse(
                views.playlists(List.of(id), actor).get(id), ids.stream().map(mapped::get).toList());
    }

    private PlaylistSummaryResponse summary(UUID actor, Playlist playlist, long count) {
        UUID id = playlist.getId();
        return views.playlist(
                playlist,
                count,
                saved.savedIds(actor, List.of(id)).get(id),
                playlists.currentUpdatedAt(id),
                saved.createdIds(actor, List.of(id)).get(id));
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Playlist not found.");
    }
}
