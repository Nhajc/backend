package com.nhajc.server.comment.service;

import com.nhajc.server.comment.dto.*;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface CommentService {
    Slice<CommentResponse> list(UUID actor, UUID song, Pageable page);

    Slice<CommentResponse> replies(UUID actor, UUID parent, Pageable page);

    CommentResponse create(UUID actor, UUID song, CommentRequest request);

    CommentResponse reply(UUID actor, UUID parent, CommentRequest request);

    void delete(UUID id, UUID actorId, boolean admin);
}
