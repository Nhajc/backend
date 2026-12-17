package com.nhajc.server.common.service;

import com.nhajc.server.common.dto.TypedItemResponse;
import com.nhajc.server.library.entity.ItemType;
import com.nhajc.server.search.repository.DiscoveryRepository;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class DiscoveryViews {
    private final MediaViews views;

    public DiscoveryViews(MediaViews views) {
        this.views = views;
    }

    public List<TypedItemResponse<?>> responses(List<DiscoveryRepository.Hit> hits, UUID actor) {
        var ids = new EnumMap<ItemType, List<UUID>>(ItemType.class);
        for (var type : ItemType.values()) ids.put(type, new ArrayList<>());
        hits.forEach(hit -> ids.get(hit.type()).add(hit.id()));
        var values = new EnumMap<ItemType, Map<UUID, ?>>(ItemType.class);
        values.put(ItemType.SONG, views.songs(ids.get(ItemType.SONG), actor));
        values.put(ItemType.RELEASE, views.releases(ids.get(ItemType.RELEASE), actor));
        values.put(ItemType.PLAYLIST, views.playlists(ids.get(ItemType.PLAYLIST), actor));
        values.put(ItemType.ARTIST, views.artists(ids.get(ItemType.ARTIST), actor));
        var result = new ArrayList<TypedItemResponse<?>>();
        for (var hit : hits) {
            Object item = values.get(hit.type()).get(hit.id());
            if (item != null) result.add(new TypedItemResponse<>(hit.type().name(), item));
        }
        return result;
    }
}
