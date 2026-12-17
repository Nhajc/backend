package com.nhajc.server.library.service.impl;

import com.nhajc.server.artist.dto.ArtistResponse;
import com.nhajc.server.artist.repository.ArtistRepository;
import com.nhajc.server.common.service.MediaViews;
import com.nhajc.server.common.service.UserAccess;
import com.nhajc.server.library.dto.*;
import com.nhajc.server.library.entity.*;
import com.nhajc.server.library.repository.*;
import com.nhajc.server.library.service.LibraryService;
import com.nhajc.server.playlist.dto.PlaylistResponse;
import com.nhajc.server.playlist.repository.PlaylistRepository;
import com.nhajc.server.playlist.service.PlaylistService;
import com.nhajc.server.release.dto.ReleaseResponse;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.song.dto.SongResponse;
import com.nhajc.server.song.repository.SongRepository;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LibraryServiceImpl implements LibraryService {
    private final UserAccess users;
    private final ArtistRepository artists;
    private final ReleaseRepository releases;
    private final SongRepository songs;
    private final PlaylistRepository playlists;
    private final SavedReleaseRepository savedReleases;
    private final SavedPlaylistRepository savedPlaylists;
    private final FollowedArtistRepository follows;
    private final FavoriteSongRepository favorites;
    private final PlaylistService playlistService;

    private final LibrarySyncRepository syncRepository;
    private final MediaViews views;

    public LibraryServiceImpl(
            UserAccess users,
            ArtistRepository artists,
            ReleaseRepository releases,
            SongRepository songs,
            PlaylistRepository playlists,
            SavedReleaseRepository savedReleases,
            SavedPlaylistRepository savedPlaylists,
            FollowedArtistRepository follows,
            FavoriteSongRepository favorites,
            PlaylistService playlistService,
            LibrarySyncRepository syncRepository,
            MediaViews views) {
        this.users = users;
        this.artists = artists;
        this.releases = releases;
        this.songs = songs;
        this.playlists = playlists;
        this.savedReleases = savedReleases;
        this.savedPlaylists = savedPlaylists;
        this.follows = follows;
        this.favorites = favorites;
        this.playlistService = playlistService;
        this.syncRepository = syncRepository;
        this.views = views;
    }

    @Override
    @Transactional
    public void save(UUID actor, ItemType type, UUID id) {
        users.require(actor);
        boolean exists =
                switch (type) {
                    case RELEASE -> releases.existsById(id);
                    case SONG -> songs.existsById(id);
                    case ARTIST -> artists.existsById(id);
                    case PLAYLIST -> {
                        var p = playlists.findLockedById(id).orElseThrow(LibraryServiceImpl::missing);
                        if (p.isPrivate() && !p.getOwner().getId().equals(actor)) throw missing();
                        yield true;
                    }
                };
        if (!exists) throw missing();
        switch (type) {
            case RELEASE -> {
                savedReleases.insertIfAbsent(actor, id);
            }
            case PLAYLIST -> {
                savedPlaylists.insertIfAbsent(actor, id);
            }
            case ARTIST -> {
                follows.insertIfAbsent(actor, id);
            }
            case SONG -> {
                favorites.insertIfAbsent(actor, id);
            }
        }
    }

    @Override
    @Transactional
    public void remove(UUID actor, ItemType type, UUID id) {
        users.require(actor);
        if (type == ItemType.PLAYLIST && playlistService.deleteIfOwned(actor, id)) return;
        switch (type) {
            case RELEASE -> savedReleases.deleteEntry(actor, id);
            case PLAYLIST -> savedPlaylists.deleteEntry(actor, id);
            case ARTIST -> follows.deleteEntry(actor, id);
            case SONG -> favorites.deleteEntry(actor, id);
        }
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SyncResponse sync(UUID actor, SyncRequest request) {
        users.require(actor);
        var saved = syncRepository.savedReleases(actor);
        var savedLists = syncRepository.savedPlaylists(actor);
        var followed = syncRepository.follows(actor);
        var favorited = syncRepository.favorites(actor);

        var releaseVersions =
                syncRepository.versions(ItemType.RELEASE, union(saved.keySet(), request.releases().keySet()));
        var playlistVersions = syncRepository.versions(ItemType.PLAYLIST, savedLists.keySet());
        var artistVersions =
                syncRepository.versions(ItemType.ARTIST, union(followed.keySet(), request.artists().keySet()));
        var knownSongs = new HashMap<>(request.downloadedSongs());
        knownSongs.putAll(request.favoritedSongs());
        var songVersions = syncRepository.versions(ItemType.SONG, union(favorited.keySet(), knownSongs.keySet()));
        var unavailableLists = syncRepository.unavailablePlaylists(actor, request.playlists().keySet());

        var changedReleases = changed(saved.keySet(), releaseVersions, saved, request.releases());
        var changedLists = changed(savedLists.keySet(), playlistVersions, savedLists, request.playlists());
        var changedArtists = changed(followed.keySet(), artistVersions, followed, request.artists());
        var changedSongs =
                changed(
                        union(favorited.keySet(), request.downloadedSongs().keySet()),
                        songVersions,
                        favorited,
                        knownSongs);
        for (UUID id : request.downloadedSongs().keySet()) {
            if (favorited.containsKey(id) && !request.favoritedSongs().containsKey(id)) changedSongs.add(id);
        }
        var unfavorited = removed(request.favoritedSongs().keySet(), favorited.keySet(), songVersions.keySet());
        // A removed favorite can still have a download on the device.
        for (UUID id : unfavorited) {
            if (!Objects.equals(songVersions.get(id), request.favoritedSongs().get(id))) changedSongs.add(id);
        }

        var releaseSongs = syncRepository.releaseSongs(changedReleases);
        var playlistSongs = syncRepository.playlistSongs(changedLists);
        var genres = syncRepository.releaseGenres(changedReleases);
        var discographies = syncRepository.discographies(changedArtists);
        var allSongs = new HashSet<>(changedSongs);
        releaseSongs.values().forEach(allSongs::addAll);
        playlistSongs.values().forEach(allSongs::addAll);
        var allReleases = new HashSet<>(changedReleases);
        discographies.values().forEach(allReleases::addAll);
        var songViews = views.songs(allSongs, actor);
        var releaseViews = views.releases(allReleases, actor);
        var playlistViews = views.playlists(changedLists, actor);
        var artistViews = views.artists(changedArtists, actor);

        return new SyncResponse(
                changedReleases.stream()
                        .sorted()
                        .map(id ->
                                new ReleaseResponse(
                                        releaseViews.get(id),
                                        releaseSongs.get(id).stream()
                                                .map(songViews::get)
                                                .map(SongResponse::summary)
                                                .toList(),
                                        genres.get(id)))
                        .toList(),
                changedLists.stream()
                        .sorted()
                        .map(id ->
                                new PlaylistResponse(
                                        playlistViews.get(id),
                                        playlistSongs.get(id).stream().map(songViews::get).toList()))
                        .toList(),
                changedArtists.stream()
                        .sorted()
                        .map(id ->
                                new ArtistResponse(
                                        artistViews.get(id),
                                        discographies.get(id).stream().map(releaseViews::get).toList()))
                        .toList(),
                changedSongs.stream().sorted().map(songViews::get).toList(),
                removed(request.releases().keySet(), saved.keySet(), releaseVersions.keySet()),
                request.playlists().keySet().stream()
                        .filter(id -> !savedLists.containsKey(id) && !unavailableLists.contains(id))
                        .sorted()
                        .toList(),
                removed(request.artists().keySet(), followed.keySet(), artistVersions.keySet()),
                unfavorited,
                unavailable(request.releases().keySet(), releaseVersions.keySet()),
                unavailableLists.stream().sorted().toList(),
                unavailable(request.artists().keySet(), artistVersions.keySet()),
                unavailable(knownSongs.keySet(), songVersions.keySet()));
    }

    private static Set<UUID> union(Set<UUID> first, Set<UUID> second) {
        var result = new HashSet<>(first);
        result.addAll(second);
        return result;
    }

    private static Set<UUID> changed(
            Set<UUID> ids, Map<UUID, Instant> versions, Map<UUID, Instant> membership, Map<UUID, Instant> known) {
        var result = new HashSet<UUID>();
        for (UUID id : ids) {
            var version = versions.get(id);
            if (version != null && !MediaViews.effectiveUpdatedAt(version, membership.get(id)).equals(known.get(id))) {
                result.add(id);
            }
        }
        return result;
    }

    private static List<UUID> removed(Set<UUID> known, Set<UUID> saved, Set<UUID> accessible) {
        return known.stream().filter(id -> !saved.contains(id) && accessible.contains(id)).sorted().toList();
    }

    private static List<UUID> unavailable(Set<UUID> known, Set<UUID> accessible) {
        return known.stream().filter(id -> !accessible.contains(id)).sorted().toList();
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource not found.");
    }
}
