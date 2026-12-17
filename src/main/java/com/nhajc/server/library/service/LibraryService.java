package com.nhajc.server.library.service;

import com.nhajc.server.library.dto.*;
import com.nhajc.server.library.entity.*;
import java.util.UUID;

public interface LibraryService {
    SyncResponse sync(UUID actor, SyncRequest request);

    void save(UUID actor, ItemType type, UUID id);

    void remove(UUID actor, ItemType type, UUID id);
}
