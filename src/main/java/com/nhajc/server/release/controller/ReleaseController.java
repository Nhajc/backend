package com.nhajc.server.release.controller;

import com.nhajc.server.common.dto.IdResponse;
import com.nhajc.server.common.security.Actors;
import com.nhajc.server.common.validation.MultipartRequests;
import com.nhajc.server.release.dto.ReleaseRequest;
import com.nhajc.server.release.dto.ReleaseResponse;
import com.nhajc.server.release.service.ReleaseService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ReleaseController {
    private final ReleaseService releases;
    private final MultipartRequests multipart;

    public ReleaseController(ReleaseService releases, MultipartRequests multipart) {
        this.releases = releases;
        this.multipart = multipart;
    }

    @PostMapping(value = "/admin/releases", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public IdResponse create(
            @RequestPart("data") @Valid @NotNull ReleaseRequest data,
            @RequestPart(value = "file", required = false) MultipartFile file,
            HttpServletRequest request) {
        multipart.validateParts(request);
        return new IdResponse(releases.create(data, file));
    }

    @PutMapping(value = "/admin/releases/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(
            @PathVariable UUID id,
            @RequestPart("data") @Valid @NotNull ReleaseRequest data,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        multipart.validateParts(request);
        releases.update(Actors.id(jwt), id, data, file);
    }

    @DeleteMapping("/admin/releases/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        releases.delete(Actors.id(jwt), id);
    }

    @GetMapping("/releases/{id}")
    public ReleaseResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return releases.get(Actors.id(jwt), id);
    }
}
