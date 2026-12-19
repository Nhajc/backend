package com.nhajc.server.musicmap;

import static com.nhajc.server.musicmap.MusicMapDtos.*;
import static com.nhajc.server.musicmap.MusicMapEntities.*;

import com.nhajc.server.artist.entity.Artist;
import com.nhajc.server.common.service.UserAccess;
import com.nhajc.server.playlist.entity.Playlist;
import com.nhajc.server.song.entity.Song;
import com.nhajc.server.storage.service.ObjectStorageService;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MusicMapService {
    private final EntityManager em;
    private final MusicMapCatalog catalog;
    private final ObjectStorageService storage;
    private final UserAccess users;

    public MusicMapService(EntityManager em, MusicMapCatalog catalog, ObjectStorageService storage, UserAccess users) {
        this.em = em;
        this.catalog = catalog;
        this.storage = storage;
        this.users = users;
    }

    static ResponseStatusException problem(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    public static int period(String value) {
        return switch (value) {
            case "7d" -> 7;
            case "30d" -> 30;
            default -> throw problem(HttpStatus.BAD_REQUEST, "Use period 7d or 30d.");
        };
    }

    static int intensity(long listeners) {
        return listeners < 5 ? 0 : listeners < 20 ? 1 : listeners < 100 ? 2 : listeners < 500 ? 3 : 4;
    }

    void globalLock() {
        em.createNativeQuery("SELECT 1 FROM pg_advisory_xact_lock(725918401)").getSingleResult();
    }

    private String image(String key) {
        return key == null ? null : storage.getPresignedUrl(key);
    }

    private ArtistView artist(Artist a) {
        return new ArtistView(a.getId(), a.getName(), image(a.getAvatarObjectKey()));
    }

    private UUID newConsentPeriod(UUID actor) {
        var period = new ConsentPeriod();
        period.id = UUID.randomUUID();
        period.userId = actor;
        em.persist(period);
        return period.id;
    }

    private Consent consent(UUID actor) {
        users.require(actor);
        var c = em.find(Consent.class, actor, LockModeType.PESSIMISTIC_WRITE);
        if (c == null) {
            // Lock the existing user row to serialize first-time preference creation.
            users.lock(actor);
            c = em.find(Consent.class, actor, LockModeType.PESSIMISTIC_WRITE);
            if (c == null) {
                c = new Consent();
                c.userId = actor;
                c.epoch = newConsentPeriod(actor);
                c.changedAt = Instant.now();
                em.persist(c);
                em.flush();
            }
        }
        return c;
    }

    @Transactional
    public Preferences preferences(UUID actor) {
        return preferences(consent(actor));
    }

    private Preferences preferences(Consent c) {
        var confirmations =
                em.createQuery(
                                "from MusicConfirmation c where c.consentPeriod.userId=:u and c.consentPeriod.id=:e order by c.confirmedAt desc,c.id desc",
                                Confirmation.class)
                        .setParameter("u", c.userId)
                        .setParameter("e", c.epoch)
                        .setMaxResults(1)
                        .getResultList();
        var f = confirmations.isEmpty() ? null : confirmations.getFirst();
        return new Preferences(
                c.enabled,
                c.epoch,
                f == null ? null : f.id,
                f == null ? null : f.regionCode,
                f == null ? null : f.confirmedAt,
                f == null ? null : f.expiresAt);
    }

    @Transactional
    public Preferences preferences(UUID actor, PreferenceRequest request) {
        globalLock();
        var c = consent(actor);
        var now = Instant.now();
        if (!request.enabled()) {
            c.enabled = false;
            c.epoch = newConsentPeriod(actor);
            c.changedAt = now;
            // Events cascade from confirmations. Never keep a second copy of actor/region on each event.
            em.createQuery("delete from MusicConfirmation c where c.consentPeriod.userId=:u")
                    .setParameter("u", actor)
                    .executeUpdate();
            em.createQuery("update MusicSnapshot s set s.valid=false").executeUpdate();
        } else {
            if (request.regionCode() == null)
                throw problem(HttpStatus.BAD_REQUEST, "Confirm the region where you are listening.");
            catalog.region(request.regionCode());
            if (!c.enabled) c.epoch = newConsentPeriod(actor);
            c.enabled = true;
            c.changedAt = now;
            var f = new Confirmation();
            f.id = UUID.randomUUID();
            f.consentPeriod = em.getReference(ConsentPeriod.class, c.epoch);
            f.regionCode = request.regionCode();
            f.confirmedAt = now;
            f.expiresAt = now.plus(Duration.ofHours(24));
            em.persist(f);
            em.flush();
        }
        return preferences(c);
    }

    @Transactional
    public BatchResult listen(UUID actor, ListenBatch batch) {
        // Serialize publication and withdrawal with incoming contributions for one consistent snapshot.
        globalLock();
        var c = consent(actor);
        var now = Instant.now();
        var results = new ArrayList<ListenResult>();
        for (var input : batch.events()) {
            String rejected = null;
            var duplicate = em.find(ListenEvent.class, input.id());
            if (duplicate != null) {
                results.add(
                        new ListenResult(
                                input.id(),
                                duplicate.getConfirmation().getConsentPeriod().getUserId().equals(actor)
                                        ? "DUPLICATE"
                                        : "INVALID_ID"));
                continue;
            }
            var f = em.find(Confirmation.class, input.confirmationId());
            var song = em.find(Song.class, input.songId());
            if (!c.enabled || !c.epoch.equals(input.epoch())) rejected = "CONSENT_CHANGED";
            else if (f == null
                    || !f.getConsentPeriod().getUserId().equals(actor)
                    || !f.getConsentPeriod().getId().equals(c.epoch)) rejected = "INVALID_CONFIRMATION";
            else if (input.startedAt().isBefore(f.confirmedAt) || !input.startedAt().isBefore(f.expiresAt))
                rejected = "REGION_EXPIRED";
            else if (input.startedAt().isBefore(now.minus(Duration.ofHours(72)))
                    || input.startedAt().isAfter(now.plusSeconds(300))) rejected = "INVALID_TIME";
            else if (song == null) rejected = "SONG_UNAVAILABLE";
            if (rejected != null) {
                results.add(new ListenResult(input.id(), rejected));
                continue;
            }
            var e = new ListenEvent();
            e.id = input.id();
            e.songId = input.songId();
            e.confirmation = f;
            e.startedAt = input.startedAt();
            e.receivedAt = now;
            em.persist(e);
            results.add(new ListenResult(e.id, "ACCEPTED"));
        }
        return new BatchResult(results);
    }

    private Snapshot snapshot(UUID id) {
        if (id != null) {
            var s = em.find(Snapshot.class, id);
            if (s == null || !s.valid) throw problem(HttpStatus.CONFLICT, "Snapshot changed. Refresh the map.");
            return s;
        }
        return em.createQuery("from MusicSnapshot s where s.valid=true order by s.asOf desc", Snapshot.class)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    private RankGroup group(Snapshot s, String region, int period) {
        if (s == null) return null;
        return em.createQuery(
                        "from MusicRankGroup g where g.snapshotId=:s and g.regionCode=:r and g.period=:p",
                        RankGroup.class)
                .setParameter("s", s.id)
                .setParameter("r", region)
                .setParameter("p", period)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    private boolean stale(Snapshot s) {
        return s == null || s.asOf.isBefore(Instant.now().minus(Duration.ofMinutes(20)));
    }

    @Transactional(readOnly = true)
    public Overview overview(int days) {
        var s = snapshot(null);
        var regions =
                catalog.catalog().regions().stream()
                        .map(r -> {
                            var g = group(s, r.code(), days);
                            int level = g == null ? 0 : intensity(g.listeners);
                            return new RegionStatus(
                                    r.code(), r.name(), level, level == 0 ? "INSUFFICIENT_DATA" : "READY");
                        })
                        .toList();
        return new Overview(
                catalog.catalog().version(),
                s == null ? null : s.id,
                s == null ? null : s.asOf,
                days,
                stale(s),
                regions);
    }

    @Transactional(readOnly = true)
    public Detail detail(String code, int days, UUID snapshotId) {
        var region = catalog.region(code);
        var s = snapshot(snapshotId);
        var g = group(s, code, days);
        int level = g == null ? 0 : intensity(g.listeners);
        var songs = new ArrayList<SongView>();
        if (g != null && level > 0) {
            var entries =
                    em.createQuery(
                                    "from MusicRankingSong r where r.rankingId=:g order by r.position",
                                    RankingSong.class)
                            .setParameter("g", g.id)
                            .getResultList();
            for (var entry : entries) {
                var song = em.find(Song.class, entry.songId);
                if (song == null) continue;
                songs.add(
                        new SongView(
                                song.getId(),
                                song.getTitle(),
                                song.getTrackNumber(),
                                song.getDurationSeconds(),
                                song.getArtists().stream().map(this::artist).toList(),
                                song.getRelease().getId(),
                                song.getRelease().getTitle(),
                                image(song.getRelease().getCoverObjectKey())));
            }
        }
        var artists =
                em
                        .createQuery("from MusicArtistRegion a where a.regionCode=:r order by a.id", ArtistRegion.class)
                        .setParameter("r", code)
                        .getResultList()
                        .stream()
                        .map(link -> {
                            var a = em.find(Artist.class, link.artistId);
                            return a == null ? null : new ArtistLink(link.id, artist(a), link.kind, link.note);
                        })
                        .filter(Objects::nonNull)
                        .toList();
        var playlists =
                em
                        .createQuery(
                                "from MusicPlaylistRegion p where p.regionCode=:r order by p.position",
                                PlaylistRegion.class)
                        .setParameter("r", code)
                        .getResultList()
                        .stream()
                        .map(link -> {
                            var p = em.find(Playlist.class, link.playlistId);
                            return p == null || p.isPrivate()
                                    ? null
                                    : new PlaylistView(
                                            p.getId(),
                                            p.getTitle(),
                                            image(p.getCoverObjectKey()),
                                            p.getOwner().getUsername());
                        })
                        .filter(Objects::nonNull)
                        .toList();
        return new Detail(
                region,
                s == null ? null : s.id,
                s == null ? null : s.asOf,
                days,
                stale(s),
                level == 0 ? "INSUFFICIENT_DATA" : songs.isEmpty() ? "NO_QUALIFIED_SONGS" : "READY",
                level,
                songs,
                artists,
                playlists);
    }

    @Transactional(readOnly = true)
    public List<Candidate> candidates(String type, String query) {
        var keyword = query == null ? "" : query.strip();
        if (keyword.length() > 100) throw problem(HttpStatus.BAD_REQUEST, "Query is too long.");
        if ("artist".equals(type))
            return em
                    .createQuery(
                            "from Artist a where :q='' or locate(lower(:q),lower(a.name))>0 order by lower(a.name),a.id",
                            Artist.class)
                    .setParameter("q", keyword)
                    .setMaxResults(30)
                    .getResultList()
                    .stream()
                    .map(a -> new Candidate(a.getId(), a.getName(), image(a.getAvatarObjectKey())))
                    .toList();
        if ("playlist".equals(type))
            return em
                    .createQuery(
                            "from Playlist p where p.isPrivate=false and (:q='' or locate(lower(:q),lower(p.title))>0) order by lower(p.title),p.id",
                            Playlist.class)
                    .setParameter("q", keyword)
                    .setMaxResults(30)
                    .getResultList()
                    .stream()
                    .map(p -> new Candidate(p.getId(), p.getTitle(), image(p.getCoverObjectKey())))
                    .toList();
        throw problem(HttpStatus.BAD_REQUEST, "Use type artist or playlist.");
    }

    @Transactional
    public void assignArtist(String code, ArtistAssignment input, UUID linkId) {
        catalog.region(code);
        if ("VN".equals(code) || em.find(Artist.class, input.artistId()) == null)
            throw problem(HttpStatus.NOT_FOUND, "Artist or region not found.");
        // Lock the region to serialize concurrent curation changes.
        em.find(Region.class, code, LockModeType.PESSIMISTIC_WRITE);
        var duplicates =
                em.createQuery(
                                "select count(a) from MusicArtistRegion a where a.regionCode=:r and a.artistId=:a and a.kind=:k and (:id is null or a.id<>:id)",
                                Long.class)
                        .setParameter("r", code)
                        .setParameter("a", input.artistId())
                        .setParameter("k", input.kind())
                        .setParameter("id", linkId)
                        .getSingleResult();
        if (duplicates > 0) throw problem(HttpStatus.CONFLICT, "This association already exists.");
        var link = linkId == null ? new ArtistRegion() : em.find(ArtistRegion.class, linkId);
        if (link == null
                || (linkId != null && (!link.regionCode.equals(code) || !link.artistId.equals(input.artistId()))))
            throw problem(HttpStatus.NOT_FOUND, "Association not found.");
        if (linkId == null) link.id = UUID.randomUUID();
        link.regionCode = code;
        link.artistId = input.artistId();
        link.kind = input.kind();
        link.note = input.note().strip();
        if (linkId == null) em.persist(link);
    }

    @Transactional
    public void removeArtist(UUID id) {
        var link = em.find(ArtistRegion.class, id);
        if (link == null) throw problem(HttpStatus.NOT_FOUND, "Association not found.");
        em.remove(link);
    }

    @Transactional
    public void playlists(String code, PlaylistAssignments input) {
        catalog.region(code);
        if ("VN".equals(code)) throw problem(HttpStatus.BAD_REQUEST, "Select a province.");
        em.find(Region.class, code, LockModeType.PESSIMISTIC_WRITE);
        if (new HashSet<>(input.playlistIds()).size() != input.playlistIds().size())
            throw problem(HttpStatus.BAD_REQUEST, "Duplicate playlists.");
        for (var id : input.playlistIds()) {
            var p = em.find(Playlist.class, id);
            if (p == null || p.isPrivate())
                throw problem(HttpStatus.NOT_FOUND, "A public playlist is no longer available.");
        }
        em.createQuery("delete from MusicPlaylistRegion p where p.regionCode=:r")
                .setParameter("r", code)
                .executeUpdate();
        em.flush();
        for (int i = 0; i < input.playlistIds().size(); i++) {
            var p = new PlaylistRegion();
            p.id = UUID.randomUUID();
            p.regionCode = code;
            p.playlistId = input.playlistIds().get(i);
            p.position = i;
            em.persist(p);
        }
    }
}
