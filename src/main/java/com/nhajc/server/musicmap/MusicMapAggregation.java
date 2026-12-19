package com.nhajc.server.musicmap;

import static com.nhajc.server.musicmap.MusicMapEntities.*;

import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MusicMapAggregation {
    private final EntityManager em;
    private final MusicMapService service;
    private final MusicMapCatalog catalog;

    public MusicMapAggregation(EntityManager em, MusicMapService service, MusicMapCatalog catalog) {
        this.em = em;
        this.service = service;
        this.catalog = catalog;
    }

    // Cap across all regions and the complete local day before applying the rolling window.
    private static final String ELIGIBLE =
            """
            WITH numbered AS (
              SELECT e.*,p.user_id,f.region_code,row_number() OVER(
                PARTITION BY p.user_id,e.song_id,(e.started_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
                ORDER BY e.started_at,e.id) AS play_number
              FROM music_map_listening_events e
              JOIN music_map_region_confirmations f ON f.id=e.confirmation_id
              JOIN music_map_consent_periods p ON p.id=f.consent_period_id
              JOIN music_map_consents c ON c.user_id=p.user_id AND c.enabled AND c.consent_period_id=p.id
              JOIN songs s ON s.id=e.song_id
              WHERE e.started_at>=:capFrom AND e.started_at<:asOf
            ), eligible AS (SELECT * FROM numbered WHERE play_number<=3 AND started_at>=:fromTime)
            """;

    private record Stat(UUID id, long users, long plays, double latest) {}

    @Scheduled(initialDelay = 30_000, fixedDelay = 900_000)
    @Transactional
    public UUID rebuild() {
        service.globalLock();
        var now = Instant.now();
        em.createQuery("delete from MusicEvent e where e.startedAt<:cutoff")
                .setParameter("cutoff", now.minus(Duration.ofDays(90)))
                .executeUpdate();
        em.createQuery("delete from MusicConfirmation c where c.expiresAt<:cutoff")
                .setParameter("cutoff", now.minus(Duration.ofDays(90)))
                .executeUpdate();
        em.createQuery("delete from MusicSnapshot s where s.asOf<:cutoff")
                .setParameter("cutoff", now.minus(Duration.ofDays(2)))
                .executeUpdate();
        em.createQuery(
                        "delete from MusicConsentPeriod p where p.id not in (select c.epoch from MusicConsent c) "
                                + "and p.id not in (select f.consentPeriod.id from MusicConfirmation f)")
                .executeUpdate();
        var snapshot = new Snapshot();
        snapshot.id = UUID.randomUUID();
        snapshot.asOf = now;
        snapshot.valid = true;
        em.persist(snapshot);
        for (int days : new int[] {7, 30}) {
            var from = now.minus(Duration.ofDays(days));
            var capFrom =
                    from.atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
                            .toLocalDate()
                            .atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh"))
                            .toInstant();
            var totals =
                    em.createNativeQuery(
                                    ELIGIBLE
                                            + """
                                            SELECT coalesce(region_code,'VN'),count(DISTINCT user_id)
                                            FROM eligible GROUP BY GROUPING SETS ((region_code),())
                                            """)
                            .setParameter("capFrom", capFrom)
                            .setParameter("asOf", now)
                            .setParameter("fromTime", from)
                            .getResultList();
            var counts = new HashMap<String, Long>();
            for (var value : totals) {
                var row = (Object[]) value;
                counts.put((String) row[0], ((Number) row[1]).longValue());
            }
            var ranking =
                    em.createNativeQuery(
                                    ELIGIBLE
                                            + """
                                            SELECT coalesce(region_code,'VN'),song_id,count(DISTINCT user_id),count(*),
                                                   extract(epoch FROM max(started_at))
                                            FROM eligible GROUP BY GROUPING SETS ((region_code,song_id),(song_id))
                                            """)
                            .setParameter("capFrom", capFrom)
                            .setParameter("asOf", now)
                            .setParameter("fromTime", from)
                            .getResultList();
            var stats = new HashMap<String, List<Stat>>();
            for (var value : ranking) {
                var r = (Object[]) value;
                long listeners = ((Number) r[2]).longValue();
                if (listeners >= 5)
                    stats.computeIfAbsent((String) r[0], k -> new ArrayList<>())
                            .add(
                                    new Stat(
                                            UUID.fromString(r[1].toString()),
                                            listeners,
                                            ((Number) r[3]).longValue(),
                                            ((Number) r[4]).doubleValue()));
            }
            var codes = new ArrayList<>(catalog.catalog().regions().stream().map(r -> r.code()).toList());
            codes.add("VN");
            for (var code : codes) {
                var group = new RankGroup();
                group.id = UUID.randomUUID();
                group.snapshotId = snapshot.id;
                group.regionCode = code;
                group.period = days;
                group.listeners = counts.getOrDefault(code, 0L);
                em.persist(group);
                var ordered =
                        stats.getOrDefault(code, List.of()).stream()
                                .sorted(
                                        Comparator.comparingLong(Stat::users)
                                                .reversed()
                                                .thenComparing(Comparator.comparingLong(Stat::plays).reversed())
                                                .thenComparing(Comparator.comparingDouble(Stat::latest).reversed())
                                                .thenComparing(Stat::id))
                                .limit(20)
                                .toList();
                for (int i = 0; i < ordered.size(); i++) {
                    var entry = new RankingSong();
                    entry.id = UUID.randomUUID();
                    entry.rankingId = group.id;
                    entry.songId = ordered.get(i).id();
                    entry.position = i + 1;
                    em.persist(entry);
                }
            }
        }
        return snapshot.id;
    }
}
