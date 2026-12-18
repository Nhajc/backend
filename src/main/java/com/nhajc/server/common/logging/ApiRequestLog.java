package com.nhajc.server.common.logging;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;

/** Shared logging policy; never reads request bodies, query strings or authentication headers. */
public final class ApiRequestLog {
    public static final String HEADER = "X-Request-ID";
    public static final String MDC_KEY = "requestId";
    public static final String REQUEST_ID = ApiRequestLog.class.getName() + ".requestId";
    private static final String FAILURE_LOGGED = ApiRequestLog.class.getName() + ".failureLogged";
    private static final Logger log = LoggerFactory.getLogger(ApiRequestLog.class);

    private ApiRequestLog() {}

    public static void failure(HttpServletRequest request, HttpStatusCode status, String reason, Throwable failure) {
        if (request.getAttribute(FAILURE_LOGGED) != null) return;
        request.setAttribute(FAILURE_LOGGED, Boolean.TRUE);
        String id = requestId(request);
        String method = safe(request.getMethod());
        String path = safe(request.getRequestURI());
        String type = failure == null ? "HttpRejection" : failure.getClass().getSimpleName();
        if (status.is5xxServerError()) {
            log.error(
                    "API failure requestId={} method={} path={} status={} type={} reason={}",
                    id,
                    method,
                    path,
                    status.value(),
                    type,
                    safe(reason),
                    failure);
        } else {
            // Expected rejections and validation failures do not need stack traces or rejected values.
            log.warn(
                    "API rejection requestId={} method={} path={} status={} type={} reason={}",
                    id,
                    method,
                    path,
                    status.value(),
                    type,
                    safe(reason));
        }
    }

    public static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(REQUEST_ID);
        return value instanceof String id ? id : "-";
    }

    public static String safe(String value) {
        if (value == null) return "-";
        String sanitized = value.replaceAll("[\\p{Cntrl}]", "_");
        return sanitized.length() <= 512 ? sanitized : sanitized.substring(0, 512);
    }
}
