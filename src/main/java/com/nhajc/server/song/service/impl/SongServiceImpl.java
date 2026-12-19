package com.nhajc.server.song.service.impl;

import com.nhajc.server.common.service.UserAccess;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.song.audio.*;
import com.nhajc.server.song.entity.PlaySourceType;
import com.nhajc.server.song.repository.PlaybackActivityRepository;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.song.service.SongService;
import com.nhajc.server.storage.ImageStorage;
import com.nhajc.server.storage.ObjectStorageCleanup;
import com.nhajc.server.storage.service.ObjectStorageService;
import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SongServiceImpl implements SongService {
    private static final Logger log = LoggerFactory.getLogger(SongServiceImpl.class);
    private static final long MAX_BYTES = DataSize.ofMegabytes(200).toBytes();
    private static final MediaType AUDIO_FLAC = new MediaType("audio", "flac");
    private static final MediaType AUDIO_MP4 = new MediaType("audio", "mp4");
    private final Semaphore slots = new Semaphore(2);
    private final SongRepository songs;
    private final ReleaseRepository releases;
    private final AudioEncoder encoder;
    private final ImageStorage images;
    private final ObjectStorageService storage;
    private final ObjectStorageCleanup cleanup;
    private final TransactionTemplate transaction;
    private final PlaybackActivityRepository playbackActivity;
    private final UserAccess users;

    public SongServiceImpl(
            SongRepository songs,
            ReleaseRepository releases,
            AudioEncoder encoder,
            ImageStorage images,
            ObjectStorageService storage,
            ObjectStorageCleanup cleanup,
            PlatformTransactionManager transactionManager,
            PlaybackActivityRepository playbackActivity,
            UserAccess users) {
        this.playbackActivity = playbackActivity;
        this.users = users;
        this.songs = songs;
        this.releases = releases;
        this.encoder = encoder;
        this.images = images;
        this.storage = storage;
        this.cleanup = cleanup;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public record PreparedSong(UUID id, int durationSeconds, Map<String, String> keys, String coverKey) {}

    public <T> T prepare(UUID releaseId, MultipartFile file, Function<PreparedSong, T> persist) {
        if (!slots.tryAcquire())
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS, "At most two song uploads can be processed at once.");
        Path directory = null;
        try {
            if (!releases.existsById(releaseId))
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Release not found.");
            if (file.isEmpty()) throw FlacMetadata.invalid();
            if (file.getSize() > MAX_BYTES) throw tooLarge();
            directory = Files.createTempDirectory("nhajc-audio-");
            Path original = directory.resolve("original.flac");
            try (var input = file.getInputStream();
                    var output = Files.newOutputStream(original)) {
                byte[] buffer = new byte[65536];
                long copied = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    copied += read;
                    if (copied > MAX_BYTES) throw tooLarge();
                    output.write(buffer, 0, read);
                }
            }
            FlacMetadata metadata = FlacMetadata.read(original);
            Map<String, Path> files = encoder.encode(original, directory, metadata);
            if (!files.keySet().equals(Set.of("low", "medium", "high", "lossless")))
                throw new IllegalStateException("Encoder did not produce all qualities.");
            ImageStorage.Image cover = null;
            if (metadata.picture() != null) {
                try {
                    cover = images.normalize(metadata.picture(), metadata.pictureMime());
                } catch (ResponseStatusException exception) {
                    log.info("Ignoring unsupported embedded cover");
                }
            }
            UUID songId = UUID.randomUUID();
            Map<String, String> keys = new LinkedHashMap<>();
            for (var entry : files.entrySet()) {
                String quality = entry.getKey();
                boolean lossless = quality.equals("lossless");
                String key = "audio/songs/" + songId + "/" + quality + (lossless ? ".flac" : ".m4a");
                // Independent reservations survive failed uploads, DB rollbacks and crashes.
                cleanup.reserveUpload(key, Duration.ofHours(2));
                storage.upload(key, new FileSystemResource(entry.getValue()), lossless ? AUDIO_FLAC : AUDIO_MP4);
                keys.put(quality, key);
            }
            String coverKey = images.upload("covers/releases/" + releaseId + "/cover", cover, Duration.ofHours(2));
            return persist.apply(new PreparedSong(songId, metadata.durationSeconds(), Map.copyOf(keys), coverKey));
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Unable to read or process audio upload.", exception);
        } finally {
            if (directory != null) {
                try (var paths = Files.walk(directory)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                } catch (IOException exception) {
                    log.warn("Unable to remove audio temporary directory {}", directory);
                }
            }
            slots.release();
        }
    }

    @Override
    public String audioUrl(UUID actor, UUID id, String quality, PlaySourceType sourceType, UUID sourceId) {
        if ((sourceType == null) != (sourceId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide both sourceType and sourceId.");
        }
        users.require(actor);
        if (!Set.of("low", "medium", "high", "lossless").contains(quality)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid audio quality.");
        }
        String url =
                storage.getPresignedUrl(
                        songs.findAudioKey(id, quality)
                                .orElseThrow(() ->
                                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Song audio not found.")));
        transaction.executeWithoutResult(status -> playbackActivity.updateRecent(actor, id, sourceType, sourceId));
        return url;
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Audio file must be at most 200 MB.");
    }
}
