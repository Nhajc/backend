package com.nhajc.server.common.service;

import com.nhajc.server.artist.dto.ArtistSummaryResponse;
import com.nhajc.server.artist.entity.Artist;
import com.nhajc.server.artist.repository.ArtistRepository;
import com.nhajc.server.library.repository.*;
import com.nhajc.server.playlist.dto.PlaylistSummaryResponse;
import com.nhajc.server.playlist.entity.Playlist;
import com.nhajc.server.playlist.repository.PlaylistRepository;
import com.nhajc.server.playlist.repository.PlaylistSongRepository;
import com.nhajc.server.release.dto.ReleaseSummaryResponse;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.song.dto.SongResponse;
import com.nhajc.server.song.dto.SongSummaryResponse;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.storage.service.ObjectStorageService;
import com.nhajc.server.user.dto.UserSummaryResponse;
import com.nhajc.server.user.entity.User;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class MediaViews {
    private final ArtistRepository artists;
    private final ReleaseRepository releases;
    private final SongRepository songs;
    private final PlaylistRepository playlists;
    private final PlaylistSongRepository entries;
    private final SavedReleaseRepository savedReleases;
    private final SavedPlaylistRepository savedPlaylists;
    private final FollowedArtistRepository follows;
    private final FavoriteSongRepository favorites;
    private final ObjectStorageService storage;

    public MediaViews(
            ArtistRepository artists,
            ReleaseRepository releases,
            SongRepository songs,
            PlaylistRepository playlists,
            PlaylistSongRepository entries,
            SavedReleaseRepository savedReleases,
            SavedPlaylistRepository savedPlaylists,
            FollowedArtistRepository follows,
            FavoriteSongRepository favorites,
            ObjectStorageService storage) {
        this.artists = artists;
        this.releases = releases;
        this.songs = songs;
        this.playlists = playlists;
        this.entries = entries;
        this.savedReleases = savedReleases;
        this.savedPlaylists = savedPlaylists;
        this.follows = follows;
        this.favorites = favorites;
        this.storage = storage;
    }

    public String url(String key) {
        return key == null ? null : storage.getPresignedUrl(key);
    }

    public UserSummaryResponse user(User user) {
        return user(user, this::url);
    }

    private UserSummaryResponse user(User user, Function<String, String> url) {
        return new UserSummaryResponse(user.getId(), user.getUsername(), url.apply(user.getAvatarObjectKey()));
    }

    private Function<String, String> cachedUrls() {
        var urls = new HashMap<String, String>();
        return key -> key == null ? null : urls.computeIfAbsent(key, this::url);
    }

    private ArtistSummaryResponse artist(
            Artist artist, Map<UUID, Instant> followed, Map<UUID, Instant> created, Function<String, String> url) {
        return new ArtistSummaryResponse(
                artist.getId(),
                artist.getName(),
                url.apply(artist.getAvatarObjectKey()),
                followed.get(artist.getId()),
                effectiveUpdatedAt(artist.getUpdatedAt(), created.get(artist.getId())),
                created.get(artist.getId()));
    }

    public ArtistSummaryResponse artist(Artist artist, UUID actor) {
        return artist(
                artist,
                follows.savedIds(actor, List.of(artist.getId())),
                follows.createdIds(actor, List.of(artist.getId())),
                this::url);
    }

    private List<ArtistSummaryResponse> artistList(
            List<Artist> values,
            Map<UUID, Instant> followed,
            Map<UUID, Instant> created,
            Function<String, String> url) {
        return values.stream().map(value -> artist(value, followed, created, url)).toList();
    }

    public Map<UUID, ArtistSummaryResponse> artists(Collection<UUID> ids, UUID actor) {
        if (ids.isEmpty()) return Map.of();
        var followed = follows.savedIds(actor, ids);
        var created = follows.createdIds(actor, ids);
        var url = cachedUrls();
        return artists.findAllById(ids).stream()
                .map(value -> artist(value, followed, created, url))
                .collect(Collectors.toMap(ArtistSummaryResponse::id, Function.identity()));
    }

    public Map<UUID, ReleaseSummaryResponse> releases(Collection<UUID> ids, UUID actor) {
        if (ids.isEmpty()) return Map.of();
        var values = releases.findByIdIn(ids);
        var url = cachedUrls();
        var artistIds =
                values.stream().flatMap(value -> value.getArtists().stream()).map(Artist::getId).distinct().toList();
        var followed = follows.savedIds(actor, artistIds);
        var created = follows.createdIds(actor, artistIds);
        var saved = savedReleases.savedIds(actor, ids);
        var membership = savedReleases.createdIds(actor, ids);
        var counts = counts(songs.counts(ids));
        var result = new HashMap<UUID, ReleaseSummaryResponse>();
        for (var release : values) {
            result.put(
                    release.getId(),
                    new ReleaseSummaryResponse(
                            release.getId(),
                            release.getTitle(),
                            url.apply(release.getCoverObjectKey()),
                            release.getReleaseType(),
                            release.getReleaseDate(),
                            counts.getOrDefault(release.getId(), 0L),
                            artistList(release.getArtists(), followed, created, url),
                            saved.get(release.getId()),
                            effectiveUpdatedAt(release.getUpdatedAt(), membership.get(release.getId())),
                            membership.get(release.getId())));
        }
        return result;
    }

    public Map<UUID, SongResponse> songs(Collection<UUID> ids, UUID actor) {
        if (ids.isEmpty()) return Map.of();
        var values = songs.findByIdIn(ids);
        var url = cachedUrls();
        var artistIds =
                values.stream().flatMap(value -> value.getArtists().stream()).map(Artist::getId).distinct().toList();
        var followed = follows.savedIds(actor, artistIds);
        var created = follows.createdIds(actor, artistIds);
        var saved = favorites.savedIds(actor, ids);
        var membership = favorites.createdIds(actor, ids);
        var result = new HashMap<UUID, SongResponse>();
        for (var song : values) {
            var release = song.getRelease();
            result.put(
                    song.getId(),
                    new SongResponse(
                            new SongSummaryResponse(
                                    song.getId(),
                                    song.getTitle(),
                                    song.getDurationSeconds(),
                                    song.getTrackNumber(),
                                    artistList(song.getArtists(), followed, created, url),
                                    saved.get(song.getId()),
                                    song.getDescription(),
                                    effectiveUpdatedAt(song.getUpdatedAt(), membership.get(song.getId())),
                                    membership.get(song.getId())),
                            release.getId(),
                            release.getTitle(),
                            url.apply(release.getCoverObjectKey())));
        }
        return result;
    }

    public Map<UUID, PlaylistSummaryResponse> playlists(Collection<UUID> ids, UUID actor) {
        if (ids.isEmpty()) return Map.of();
        var saved = savedPlaylists.savedIds(actor, ids);
        var membership = savedPlaylists.createdIds(actor, ids);
        var counts = counts(entries.counts(ids));
        var result = new HashMap<UUID, PlaylistSummaryResponse>();
        for (var playlist : playlists.findByIdIn(ids)) {
            if (playlist.isPrivate() && !playlist.getOwner().getId().equals(actor)) continue;
            result.put(
                    playlist.getId(),
                    playlist(
                            playlist,
                            counts.getOrDefault(playlist.getId(), 0L),
                            saved.get(playlist.getId()),
                            playlist.getUpdatedAt(),
                            membership.get(playlist.getId())));
        }
        return result;
    }

    public PlaylistSummaryResponse playlist(
            Playlist playlist, long count, Instant activity, Instant updatedAt, Instant createdAt) {

        return new PlaylistSummaryResponse(
                playlist.getId(),
                playlist.getTitle(),
                url(playlist.getCoverObjectKey()),
                playlist.isPrivate(),
                user(playlist.getOwner()),
                count,
                activity,
                effectiveUpdatedAt(updatedAt, createdAt),
                createdAt);
    }

    public static Instant effectiveUpdatedAt(Instant content, Instant membership) {
        if (content == null) return membership;
        return membership != null && membership.isAfter(content) ? membership : content;
    }

    private static Map<UUID, Long> counts(List<Object[]> rows) {
        var result = new HashMap<UUID, Long>();
        for (var row : rows) result.put((UUID) row[0], ((Number) row[1]).longValue());
        return result;
    }
}
