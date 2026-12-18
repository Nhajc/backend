package com.nhajc.server.musicmap;

import static com.nhajc.server.musicmap.MusicMapDtos.*;
import static com.nhajc.server.musicmap.MusicMapEntities.*;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.util.HashSet;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
public class MusicMapCatalog implements ApplicationRunner {
    private final EntityManager em;
    private final Catalog catalog;

    public MusicMapCatalog(EntityManager em, ObjectMapper json) throws IOException {
        this.em = em;
        try (var input = new ClassPathResource("music-map/catalog.json").getInputStream()) {
            catalog = json.readValue(input, Catalog.class);
        }
        if (catalog.regions().size() != 34
                || new HashSet<>(catalog.regions().stream().map(RegionView::code).toList()).size() != 34)
            throw new IllegalStateException("Expected 34 unique music map regions");
    }

    public Catalog catalog() {
        return catalog;
    }

    public RegionView region(String code) {
        if ("VN".equals(code)) return new RegionView("VN", "Việt Nam", 16.0, 108.5, 102.0, 6.0, 118.0, 24.0);
        return catalog.regions().stream()
                .filter(r -> r.code().equals(code))
                .findFirst()
                .orElseThrow(() ->
                        new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.NOT_FOUND, "Region not found."));
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (var view : catalog.regions()) {
            var old = em.find(Region.class, view.code());
            if (old != null && !old.version.equals(catalog.version()))
                throw new IllegalStateException("Music map dataset changed; migrate the region version explicitly.");
            var r = new Region();
            r.code = view.code();
            r.name = view.name();
            r.version = catalog.version();
            r.centerLat = view.centerLat();
            r.centerLon = view.centerLon();
            r.west = view.west();
            r.south = view.south();
            r.east = view.east();
            r.north = view.north();
            em.merge(r);
        }
    }
}
