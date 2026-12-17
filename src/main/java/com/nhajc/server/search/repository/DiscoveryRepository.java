package com.nhajc.server.search.repository;

import com.nhajc.server.library.entity.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

/**
 * Merges matches for the requested types in the database. Each result list can include one extra hit so the caller can
 * tell whether another page is available before loading the result details.
 */
@Repository
public class DiscoveryRepository {
    public record Hit(UUID id, ItemType type) {}

    private final EntityManager entities;

    public DiscoveryRepository(EntityManager entities) {
        this.entities = entities;
    }

    public List<Hit> find(UUID actor, ItemType type, String input, Pageable pageable) {
        return find(actor, type, input, pageable, false);
    }

    public List<Hit> browse(UUID actor, ItemType type, String input, Pageable pageable) {
        return find(actor, type, input, pageable, true);
    }

    private List<Hit> find(UUID actor, ItemType type, String input, Pageable page, boolean browse) {
        String queryText = input == null ? "" : input.strip();
        if ((input != null && input.length() > 100) || (!browse && queryText.isEmpty())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    browse ? "q must contain at most 100 characters." : "q must contain 1–100 characters.");
        }
        String q = queryText.isEmpty() ? null : queryText.toLowerCase(Locale.ROOT);
        List<ItemType> types = type != null ? List.of(type) : List.of(ItemType.values());
        var branches = new ArrayList<String>();
        for (var kind : types) branches.add(branch(kind, q != null));
        String order = "matchRank, itemName, itemType, itemId";
        var query = entities.createQuery(String.join(" union all ", branches) + " order by " + order, Object[].class);
        if (types.contains(ItemType.PLAYLIST)) query.setParameter("actor", actor);
        if (q != null) {
            query.setParameter("exact", q);
            query.setParameter("contains", "%" + escape(q) + "%");
            query.setParameter("prefix", escape(q) + "%");
        }
        return query
                .setFirstResult(Math.toIntExact(page.getOffset()))
                .setMaxResults(page.getPageSize() + 1)
                .getResultList()
                .stream()
                .map(row -> new Hit((UUID) row[0], ItemType.valueOf((String) row[1])))
                .toList();
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String branch(ItemType type, boolean filtered) {
        String entity =
                switch (type) {
                    case SONG -> "Song";
                    case RELEASE -> "Release";
                    case PLAYLIST -> "Playlist";
                    case ARTIST -> "Artist";
                };
        String label = type == ItemType.ARTIST ? "e.name" : "e.title";
        String rank =
                filtered
                        ? "case when lower("
                                + label
                                + ")=:exact then 0 when lower("
                                + label
                                + ") like :prefix escape '!' then 1 else 2 end"
                        : "0";
        String from = " from " + entity + " e where 1=1";
        String filter = filtered ? " and lower(" + label + ") like :contains escape '!'" : "";
        if (type == ItemType.PLAYLIST) filter += " and (e.isPrivate=false or e.owner.id=:actor)";
        return "select e.id as itemId, '"
                + type.name()
                + "' as itemType, lower("
                + label
                + ") as itemName, "
                + rank
                + " as matchRank"
                + from
                + filter;
    }
}
