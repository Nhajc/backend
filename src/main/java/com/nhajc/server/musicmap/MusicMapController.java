package com.nhajc.server.musicmap;

import static com.nhajc.server.musicmap.MusicMapDtos.*;

import com.nhajc.server.common.security.Actors;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class MusicMapController {
    private final MusicMapService service;
    private final MusicMapCatalog catalog;
    private final MusicMapAggregation aggregation;

    public MusicMapController(MusicMapService service, MusicMapCatalog catalog, MusicMapAggregation aggregation) {
        this.service = service;
        this.catalog = catalog;
        this.aggregation = aggregation;
    }

    @GetMapping("/music-map/regions")
    public Catalog regions() {
        return catalog.catalog();
    }

    @GetMapping("/music-map/overview")
    public Overview overview(@RequestParam(defaultValue = "7d") String period) {
        return service.overview(MusicMapService.period(period));
    }

    @GetMapping("/music-map/regions/{code}")
    public Detail detail(
            @PathVariable String code,
            @RequestParam(defaultValue = "7d") String period,
            @RequestParam(required = false) UUID snapshotId) {
        return service.detail(code, MusicMapService.period(period), snapshotId);
    }

    @GetMapping("/users/me/music-map-preferences")
    public Preferences preferences(@AuthenticationPrincipal Jwt jwt) {
        return service.preferences(Actors.id(jwt));
    }

    @PutMapping("/users/me/music-map-preferences")
    public Preferences preferences(@AuthenticationPrincipal Jwt jwt, @RequestBody @Valid PreferenceRequest request) {
        return service.preferences(Actors.id(jwt), request);
    }

    @PostMapping("/music-map/listening-events")
    public BatchResult listen(@AuthenticationPrincipal Jwt jwt, @RequestBody @Valid ListenBatch request) {
        return service.listen(Actors.id(jwt), request);
    }

    @GetMapping("/admin/music-map/catalog")
    public List<Candidate> candidates(@RequestParam String type, @RequestParam(required = false) String q) {
        return service.candidates(type, q);
    }

    @PostMapping("/admin/music-map/regions/{code}/artists")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void artist(@PathVariable String code, @RequestBody @Valid ArtistAssignment input) {
        service.assignArtist(code, input, null);
    }

    @PutMapping("/admin/music-map/regions/{code}/artists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void artist(@PathVariable String code, @PathVariable UUID id, @RequestBody @Valid ArtistAssignment input) {
        service.assignArtist(code, input, id);
    }

    @DeleteMapping("/admin/music-map/artist-regions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteArtist(@PathVariable UUID id) {
        service.removeArtist(id);
    }

    @PutMapping("/admin/music-map/regions/{code}/playlists")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void playlists(@PathVariable String code, @RequestBody @Valid PlaylistAssignments input) {
        service.playlists(code, input);
    }

    @PostMapping("/admin/music-map/rebuild")
    public Map<String, UUID> rebuild() {
        return Map.of("snapshotId", aggregation.rebuild());
    }
}
