package com.nhajc.server.admin.controller;

import com.nhajc.server.admin.service.StagedSongUploadService;
import com.nhajc.server.common.security.Actors;
import com.nhajc.server.common.validation.MultipartRequests;
import com.nhajc.server.song.dto.SongUploadResponse;
import com.nhajc.server.song.dto.SongUploadsRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin/releases/{releaseId}/song-uploads")
public class StagedSongUploadController {
    private final StagedSongUploadService uploads;
    private final MultipartRequests multipart;

    public StagedSongUploadController(StagedSongUploadService uploads, MultipartRequests multipart) {
        this.uploads = uploads;
        this.multipart = multipart;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SongUploadResponse upload(
            @PathVariable UUID releaseId,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        multipart.validateFileOnly(request);
        return uploads.upload(Actors.id(jwt), releaseId, file);
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(
            @PathVariable UUID releaseId,
            @RequestBody @Valid SongUploadsRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        uploads.save(Actors.id(jwt), releaseId, request);
    }

    @DeleteMapping("/{uploadId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@PathVariable UUID releaseId, @PathVariable UUID uploadId, @AuthenticationPrincipal Jwt jwt) {
        uploads.discard(Actors.id(jwt), releaseId, uploadId);
    }
}
