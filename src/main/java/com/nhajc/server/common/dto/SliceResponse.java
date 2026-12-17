package com.nhajc.server.common.dto;

import java.util.List;
import org.springframework.data.domain.Slice;

public record SliceResponse<T>(List<T> content, boolean hasNext) {
    public SliceResponse {
        content = List.copyOf(content);
    }

    public static <T> SliceResponse<T> from(Slice<T> slice) {
        return new SliceResponse<>(slice.getContent(), slice.hasNext());
    }
}
