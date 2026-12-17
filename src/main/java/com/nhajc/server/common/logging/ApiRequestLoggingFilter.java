package com.nhajc.server.common.logging;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Servlet-level filter: runs before Spring Security, including requests rejected with 401/403. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private static final Pattern UUID_HEADER =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getDispatcherType() == DispatcherType.ERROR;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var headers = Collections.list(request.getHeaders(ApiRequestLog.HEADER));
        String id =
                headers.size() == 1 && UUID_HEADER.matcher(headers.getFirst()).matches()
                        ? UUID.fromString(headers.getFirst()).toString()
                        : UUID.randomUUID().toString();
        request.setAttribute(ApiRequestLog.REQUEST_ID, id);
        response.setHeader(ApiRequestLog.HEADER, id);
        long started = System.nanoTime();
        var completed = new AtomicBoolean();
        var fallbackStatus = new AtomicInteger();
        String previous = MDC.get(ApiRequestLog.MDC_KEY);
        MDC.put(ApiRequestLog.MDC_KEY, id);
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException exception) {
            fallbackStatus.set(500);
            ApiRequestLog.failure(request, HttpStatus.INTERNAL_SERVER_ERROR, "Unhandled request failure", exception);
            throw exception;
        } finally {
            try {
                if (request.isAsyncStarted()) {
                    var listener =
                            new AsyncListener() {
                                @Override
                                public void onComplete(AsyncEvent event) {
                                    complete(request, response, id, started, completed, fallbackStatus.get());
                                }

                                @Override
                                public void onError(AsyncEvent event) {
                                    fallbackStatus.set(500);
                                    inContext(
                                            id,
                                            () ->
                                                    ApiRequestLog.failure(
                                                            request,
                                                            HttpStatus.INTERNAL_SERVER_ERROR,
                                                            "Asynchronous request failed",
                                                            event.getThrowable()));
                                }

                                @Override
                                public void onTimeout(AsyncEvent event) {
                                    fallbackStatus.set(503);
                                    inContext(
                                            id,
                                            () ->
                                                    ApiRequestLog.failure(
                                                            request,
                                                            HttpStatus.SERVICE_UNAVAILABLE,
                                                            "Asynchronous request timed out",
                                                            null));
                                }

                                @Override
                                public void onStartAsync(AsyncEvent event) {
                                    event.getAsyncContext().addListener(this);
                                }
                            };
                    try {
                        request.getAsyncContext().addListener(listener);
                    } catch (IllegalStateException alreadyCompleted) {
                        complete(request, response, id, started, completed, fallbackStatus.get());
                    }
                } else {
                    complete(request, response, id, started, completed, fallbackStatus.get());
                }
            } finally {
                restore(previous);
            }
        }
    }

    private static void complete(
            HttpServletRequest request,
            HttpServletResponse response,
            String id,
            long started,
            AtomicBoolean completed,
            int fallbackStatus) {
        if (!completed.compareAndSet(false, true)) return;
        inContext(
                id,
                () -> {
                    int status = response.getStatus();
                    if (status < 400 && fallbackStatus >= 400) status = fallbackStatus;
                    long durationMs = (System.nanoTime() - started) / 1_000_000;
                    var event = status >= 500 ? log.atError() : status >= 400 ? log.atWarn() : log.atInfo();
                    event.log(
                            "HTTP requestId={} method={} path={} status={} durationMs={}",
                            id,
                            ApiRequestLog.safe(request.getMethod()),
                            ApiRequestLog.safe(request.getRequestURI()),
                            status,
                            durationMs);
                });
    }

    private static void inContext(String id, Runnable operation) {
        String previous = MDC.get(ApiRequestLog.MDC_KEY);
        MDC.put(ApiRequestLog.MDC_KEY, id);
        try {
            operation.run();
        } finally {
            restore(previous);
        }
    }

    private static void restore(String previous) {
        if (previous == null) MDC.remove(ApiRequestLog.MDC_KEY);
        else MDC.put(ApiRequestLog.MDC_KEY, previous);
    }
}
