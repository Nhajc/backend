package com.nhajc.server.song;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.nhajc.server.common.MediaFixtures;
import com.nhajc.server.release.repository.ReleaseRepository;
import com.nhajc.server.song.audio.AudioEncoder;
import com.nhajc.server.song.repository.PlaybackActivityRepository;
import com.nhajc.server.song.repository.SongRepository;
import com.nhajc.server.song.service.impl.SongServiceImpl;
import com.nhajc.server.storage.*;
import com.nhajc.server.storage.service.ObjectStorageService;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

class SongUploadTest {
    private AudioEncoder encoder;
    private ObjectStorageService storage;
    private ObjectStorageCleanup cleanup;
    private SongServiceImpl service;
    private final UUID releaseId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var releases = mock(ReleaseRepository.class);
        encoder = mock(AudioEncoder.class);
        storage = mock(ObjectStorageService.class);
        cleanup = mock(ObjectStorageCleanup.class);
        var manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var images = mock(ImageStorage.class);
        service =
                new SongServiceImpl(
                        mock(SongRepository.class),
                        releases,
                        encoder,
                        images,
                        storage,
                        cleanup,
                        manager,
                        mock(PlaybackActivityRepository.class),
                        mock(com.nhajc.server.common.service.UserAccess.class));
        when(releases.existsById(releaseId)).thenReturn(true);
        when(encoder.encode(any(), any(), any()))
                .thenAnswer(invocation -> {
                    Path path = invocation.getArgument(0);
                    return Map.of("low", path, "medium", path, "high", path, "lossless", path);
                });
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "song.flac", "audio/flac", MediaFixtures.flac(44100, 2, 16, 44100));
    }

    @Test
    void preparesAllFourQualitiesBeforePassingTheDraftToPersistence() {
        var prepared =
                service.prepare(
                        releaseId,
                        file(),
                        draft -> {
                            verify(storage, times(3))
                                    .upload(
                                            anyString(),
                                            any(FileSystemResource.class),
                                            eq(new MediaType("audio", "mp4")));
                            verify(storage)
                                    .upload(
                                            anyString(),
                                            any(FileSystemResource.class),
                                            eq(new MediaType("audio", "flac")));
                            return draft;
                        });
        assertThat(prepared.durationSeconds()).isEqualTo(1);
        assertThat(prepared.keys()).containsOnlyKeys("low", "medium", "high", "lossless");
        verify(cleanup, times(4)).reserveUpload(anyString(), any());
        verify(cleanup, never()).completeUpload(anyString());
    }

    @Test
    void failedStorageSkipsDraftPersistenceAndLeavesCleanupReservations() {
        doThrow(new IllegalStateException("storage unavailable"))
                .when(storage)
                .upload(anyString(), any(FileSystemResource.class), any(MediaType.class));
        assertThatThrownBy(() ->
                        service.prepare(
                                releaseId,
                                file(),
                                draft -> {
                                    throw new AssertionError("A failed upload must not persist a draft");
                                }))
                .isInstanceOf(IllegalStateException.class);
        verify(cleanup).reserveUpload(anyString(), any());
        verify(cleanup, never()).completeUpload(anyString());
    }

    @Test
    void rejectsThirdConcurrentEncodingAndReleasesSlotsAfterFailure() throws Exception {
        var started = new CountDownLatch(2);
        var finish = new CountDownLatch(1);
        doAnswer(
                        invocation -> {
                            started.countDown();
                            if (!finish.await(10, TimeUnit.SECONDS))
                                throw new IllegalStateException("Test synchronization timed out");
                            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bad audio");
                        })
                .when(encoder)
                .encode(any(), any(), any());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> service.prepare(releaseId, file(), draft -> draft));
            var second = executor.submit(() -> service.prepare(releaseId, file(), draft -> draft));
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> service.prepare(releaseId, file(), draft -> draft))
                        .isInstanceOfSatisfying(
                                ResponseStatusException.class,
                                exception -> assertThat(exception.getStatusCode().value()).isEqualTo(429));
            } finally {
                finish.countDown();
            }
            assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
            assertThatThrownBy(() -> second.get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
        }
        assertThatThrownBy(() -> service.prepare(releaseId, file(), draft -> draft))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(400));
    }
}
