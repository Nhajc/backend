package com.nhajc.server.song;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.nhajc.server.common.http.HttpTestSupport;
import com.nhajc.server.song.dto.SongUploadResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class SongHttpTest extends HttpTestSupport {
    @Test
    void stagesTheFlacFileAndReturnsDraftDetails() throws Exception {
        UUID releaseId = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var expiresAt = Instant.parse("2026-12-15T00:00:00Z");
        var file = new MockMultipartFile("file", "song.flac", "audio/flac", new byte[] {1, 2});
        when(uploads.upload(any(), eq(releaseId), eq(file))).thenReturn(new SongUploadResponse(id, 1, expiresAt));
        mvc.perform(
                        multipart("/api/v1/admin/releases/" + releaseId + "/song-uploads")
                                .file(file)
                                .header("Authorization", "Bearer " + token("ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.durationSeconds").value(1))
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void stagingRejectsMetadataAndMissingFile() throws Exception {
        String path = "/api/v1/admin/releases/" + UUID.randomUUID() + "/song-uploads";
        mvc.perform(
                        multipart(path)
                                .file(data("{\"title\":\"Song\"}"))
                                .file(new MockMultipartFile("file", new byte[] {1}))
                                .header("Authorization", "Bearer " + token("ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(path).header("Authorization", "Bearer " + token("ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(uploads);
    }
}
