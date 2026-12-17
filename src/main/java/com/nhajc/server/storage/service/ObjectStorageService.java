package com.nhajc.server.storage.service;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

public interface ObjectStorageService {
    void upload(String key, Resource source, MediaType contentType);

    String getPresignedUrl(String key);

    void delete(String key);
}
