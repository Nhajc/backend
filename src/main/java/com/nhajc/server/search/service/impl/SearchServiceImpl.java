package com.nhajc.server.search.service.impl;

import com.nhajc.server.artist.dto.ArtistSummaryResponse;
import com.nhajc.server.common.dto.SliceResponse;
import com.nhajc.server.common.dto.TypedItemResponse;
import com.nhajc.server.common.service.DiscoveryViews;
import com.nhajc.server.common.service.MediaViews;
import com.nhajc.server.common.service.UserAccess;
import com.nhajc.server.genre.dto.GenreResponse;
import com.nhajc.server.genre.service.GenreService;
import com.nhajc.server.library.entity.ItemType;
import com.nhajc.server.playlist.dto.PlaylistSummaryResponse;
import com.nhajc.server.release.dto.ReleaseSummaryResponse;
import com.nhajc.server.search.repository.DiscoveryRepository;
import com.nhajc.server.search.service.SearchService;
import com.nhajc.server.song.dto.SongResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SearchServiceImpl implements SearchService {
    private final DiscoveryRepository discovery;
    private final DiscoveryViews mixed;
    private final MediaViews media;
    private final GenreService genres;
    private final UserAccess users;

    public SearchServiceImpl(
            DiscoveryRepository discovery,
            DiscoveryViews mixed,
            MediaViews media,
            GenreService genres,
            UserAccess users) {
        this.discovery = discovery;
        this.mixed = mixed;
        this.media = media;
        this.genres = genres;
        this.users = users;
    }

    @Override
    public SliceResponse<TypedItemResponse<?>> all(UUID actor, String q, Pageable page) {
        users.require(actor);
        var hits = discovery.find(actor, null, q, page);
        return response(hits, page.getPageSize(), pageHits -> mixed.responses(pageHits, actor));
    }

    @Override
    public SliceResponse<SongResponse> songs(UUID actor, String q, Pageable page) {
        users.require(actor);
        var hits = discovery.find(actor, ItemType.SONG, q, page);
        return typedResponse(hits, page.getPageSize(), ids -> media.songs(ids, actor));
    }

    @Override
    public SliceResponse<ReleaseSummaryResponse> releases(UUID actor, String q, Pageable page) {
        users.require(actor);
        var hits = discovery.browse(actor, ItemType.RELEASE, q, page);
        return typedResponse(hits, page.getPageSize(), ids -> media.releases(ids, actor));
    }

    @Override
    public SliceResponse<PlaylistSummaryResponse> playlists(UUID actor, String q, Pageable page) {
        users.require(actor);
        var hits = discovery.find(actor, ItemType.PLAYLIST, q, page);
        return typedResponse(hits, page.getPageSize(), ids -> media.playlists(ids, actor));
    }

    @Override
    public SliceResponse<ArtistSummaryResponse> artists(UUID actor, String q, Pageable page) {
        users.require(actor);
        var hits = discovery.browse(actor, ItemType.ARTIST, q, page);
        return typedResponse(hits, page.getPageSize(), ids -> media.artists(ids, actor));
    }

    @Override
    public SliceResponse<GenreResponse> genres(UUID actor, String q, Pageable page) {
        users.require(actor);
        return SliceResponse.from(genres.search(q, page));
    }

    private static <T> SliceResponse<T> response(
            List<DiscoveryRepository.Hit> hits, int size, Function<List<DiscoveryRepository.Hit>, List<T>> load) {
        boolean hasNext = hits.size() > size;
        var pageHits = hasNext ? hits.subList(0, size) : hits;
        return new SliceResponse<>(load.apply(pageHits), hasNext);
    }

    private static <T> SliceResponse<T> typedResponse(
            List<DiscoveryRepository.Hit> hits, int size, Function<List<UUID>, Map<UUID, T>> load) {
        return response(
                hits,
                size,
                pageHits -> {
                    var ids = pageHits.stream().map(DiscoveryRepository.Hit::id).toList();
                    var values = load.apply(ids);
                    return ids.stream().map(values::get).filter(Objects::nonNull).toList();
                });
    }
}
