package com.nhajc.server.release.service.impl;

import com.nhajc.server.admin.repository.StagedSongUploadRepository;
import com.nhajc.server.artist.entity.Artist;
import com.nhajc.server.artist.repository.ArtistRepository;
import com.nhajc.server.common.repository.MediaTimestampRepository;
import com.nhajc.server.common.service.*;
import com.nhajc.server.genre.repository.GenreRepository;
import com.nhajc.server.release.dto.ReleaseRequest;
import com.nhajc.server.release.dto.ReleaseResponse;
import com.nhajc.server.release.entity.Release;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.release.service.ReleaseService;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.storage.ImageStorage;
import com.nhajc.server.storage.ObjectStorageCleanup;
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
public class ReleaseServiceImpl implements ReleaseService {
    private final ReleaseRepository releases;
    private final ImageStorage images;
    private final ObjectStorageCleanup cleanup;
    private final ArtistRepository artists;
    private final GenreRepository genres;
    private final TransactionTemplate transaction;
    private final SongRepository songs;
    private final UserAccess users;
    private final MediaViews views;
    private final StagedSongUploadRepository uploads;

    private final MediaTimestampRepository timestamps;

    public ReleaseServiceImpl(
            ReleaseRepository releases,
            ImageStorage images,
            ArtistRepository artists,
            GenreRepository genres,
            ObjectStorageCleanup cleanup,
            PlatformTransactionManager manager,
            SongRepository songs,
            UserAccess users,
            MediaViews views,
            StagedSongUploadRepository uploads,
            MediaTimestampRepository timestamps) {
        this.timestamps = timestamps;
        this.releases = releases;
        this.images = images;
        this.artists = artists;
        this.genres = genres;
        this.cleanup = cleanup;
        this.transaction = new TransactionTemplate(manager);
        this.songs = songs;
        this.users = users;
        this.views = views;
        this.uploads = uploads;
    }

    @Override
    public UUID create(ReleaseRequest request, MultipartFile file) {
        if (new HashSet<>(request.artistIds()).size() != request.artistIds().size()
                || new HashSet<>(request.genreIds()).size() != request.genreIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Artist and genre IDs must not be repeated.");
        }
        UUID id = UUID.randomUUID();
        String key = images.upload("covers/releases/" + id + "/cover", images.fromMultipart(file));
        transaction.executeWithoutResult(status -> {
            var byId = new HashMap<UUID, Artist>();
            artists.findAllById(request.artistIds()).forEach(artist -> byId.put(artist.getId(), artist));
            var releaseArtists = request.artistIds().stream().map(byId::get).filter(Objects::nonNull).toList();
            var releaseGenres = new LinkedHashSet<>(genres.findAllById(request.genreIds()));
            if (releaseArtists.size() != request.artistIds().size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Artist not found.");
            }
            if (releaseGenres.size() != request.genreIds().size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Genre not found.");
            }
            releases.saveAndFlush(
                    new Release(
                            id,
                            request.title(),
                            request.releaseType(),
                            request.releaseDate(),
                            key,
                            releaseArtists,
                            releaseGenres));
            timestamps.artists(request.artistIds());
            cleanup.completeUpload(key);
        });
        return id;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReleaseResponse get(UUID actor, UUID id) {
        users.require(actor);
        var release = releases.findById(id).orElseThrow(ReleaseServiceImpl::missingRelease);
        var values = songs.findByRelease_IdOrderByTrackNumberAscIdAsc(id);
        var mapped = views.songs(values.stream().map(song -> song.getId()).toList(), actor);
        return new ReleaseResponse(
                views.releases(List.of(id), actor).get(id),
                values.stream().map(song -> mapped.get(song.getId()).summary()).toList(),
                release.getGenres().stream().map(genre -> genre.getId()).sorted().toList());
    }

    @Override
    public void update(UUID actor, UUID id, ReleaseRequest request, MultipartFile file) {
        users.require(actor);
        requireUniqueIds(request);
        if (!releases.existsById(id)) throw missingRelease();

        // Upload outside the write transaction; the reservation survives a failed update.
        String key = images.upload("covers/releases/" + id + "/cover", images.fromMultipart(file));
        transaction.executeWithoutResult(status -> {
            var release = releases.findByIdForUpdate(id).orElseThrow(ReleaseServiceImpl::missingRelease);
            var byId = new HashMap<UUID, Artist>();
            artists.findAllById(request.artistIds()).forEach(artist -> byId.put(artist.getId(), artist));
            if (byId.size() != request.artistIds().size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Artist not found.");
            }
            var releaseArtists = request.artistIds().stream().map(byId::get).toList();
            var releaseGenres = new LinkedHashSet<>(genres.findAllById(request.genreIds()));
            if (releaseGenres.size() != request.genreIds().size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Genre not found.");
            }

            var oldCredits = release.getArtists().stream().map(Artist::getId).toList();
            var creditsChanged = !oldCredits.equals(request.artistIds());
            var coverOrTitleChanged = key != null || !release.getTitle().equals(request.title());
            var summaryChanged =
                    coverOrTitleChanged
                            || creditsChanged
                            || release.getReleaseType() != request.releaseType()
                            || !release.getReleaseDate().equals(request.releaseDate());
            var genresChanged =
                    !new HashSet<>(release.getGenres().stream().map(g -> g.getId()).toList())
                            .equals(new HashSet<>(request.genreIds()));
            if (!summaryChanged && !genresChanged) return;
            if (creditsChanged) {
                release.clearArtistCredits();
                releases.flush();
            }
            release.updateDetails(
                    request.title(), request.releaseType(), request.releaseDate(), releaseArtists, releaseGenres);
            if (key != null) {
                String oldKey = release.getCoverObjectKey();
                release.setCoverObjectKey(key);
                cleanup.enqueue(oldKey);
                cleanup.completeUpload(key);
            }
            releases.flush();
            timestamps.releases(List.of(id));
            if (coverOrTitleChanged) {
                timestamps.songs(timestamps.songsOnRelease(id));
                timestamps.playlists(timestamps.playlistsWithRelease(id));
            }
            if (summaryChanged) {
                var credited = new HashSet<>(oldCredits);
                credited.addAll(request.artistIds());
                timestamps.artists(credited);
            }
        });
    }

    @Override
    @Transactional
    public void delete(UUID actor, UUID id) {
        users.require(actor);
        var release = releases.findByIdForUpdate(id).orElseThrow(ReleaseServiceImpl::missingRelease);
        var audioKeys = songs.findAudioKeysByReleaseId(id);
        var stagedUploads = uploads.findByReleaseId(id);
        cleanup.enqueue(release.getCoverObjectKey());
        audioKeys.forEach(cleanup::enqueue);
        for (var upload : stagedUploads) {
            upload.getObjectKeys().forEach(cleanup::expedite);
        }
        // Existing database foreign keys cascade songs and their dependent rows.
        var affectedArtists = timestamps.artistsOnRelease(id);
        var affectedPlaylists = timestamps.playlistsWithRelease(id);
        releases.delete(release);
        releases.flush();
        timestamps.artists(affectedArtists);
        timestamps.playlists(affectedPlaylists);
    }

    private static void requireUniqueIds(ReleaseRequest request) {
        if (new HashSet<>(request.artistIds()).size() != request.artistIds().size()
                || new HashSet<>(request.genreIds()).size() != request.genreIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Artist and genre IDs must not be repeated.");
        }
    }

    private static ResponseStatusException missingRelease() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Release not found.");
    }
}
