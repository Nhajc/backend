package com.nhajc.server.common.validation;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

@Component
public class MultipartRequests {
    public void validateParts(HttpServletRequest request) {
        validateParts(
                request, Set.of("data", "file"), "Multipart requires one JSON data part and at most one file part.");
    }

    public void validateFileOnly(HttpServletRequest request) {
        validateParts(request, Set.of("file"), "Multipart requires exactly one file part.");
    }

    private void validateParts(HttpServletRequest request, Set<String> allowedParts, String message) {
        for (var entry : request.getParameterMap().entrySet()) {
            if (!allowedParts.contains(entry.getKey()) || entry.getValue().length != 1)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        var multipart =
                org.springframework.web.util.WebUtils.getNativeRequest(request, MultipartHttpServletRequest.class);
        if (multipart != null) {
            for (var entry : multipart.getMultiFileMap().entrySet()) {
                if (!allowedParts.contains(entry.getKey()) || entry.getValue().size() != 1)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
            }
        }
        if (request.getParameterMap().containsKey("file")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "file must be a File part in multipart/form-data, not text or a file path.");
        }
    }
}
