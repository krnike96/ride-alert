package com.ridealert.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.error.ErrorCode;
import com.ridealert.common.web.CorrelationIdFilter;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";
    private static final int MAX_TRACKED_KEYS = 10_000;
    private static final Duration BUCKET_IDLE_TTL = Duration.ofMinutes(15);
    private static final Set<String> KNOWN_AUTH_PATHS = Set.of(
            "/api/v1/auth/admin/signup",
            "/api/v1/auth/admin/login",
            "/api/v1/auth/driver/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    );

    private final ObjectMapper objectMapper;
    private final int authRequestsPerMinute;
    private final Map<String, TrackedBucket> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(ObjectMapper objectMapper, AppProperties appProperties) {
        this.objectMapper = objectMapper;
        this.authRequestsPerMinute = Math.max(1, appProperties.rateLimit().authRequestsPerMinute());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(AUTH_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long nowMs = Instant.now().toEpochMilli();
        String key = resolveClientKey(request);

        TrackedBucket tracked = buckets.compute(key, (k, existing) -> {
            if (existing == null || isExpired(existing.lastAccessMs, nowMs)) {
                return new TrackedBucket(newBucket(), nowMs);
            }
            existing.lastAccessMs = nowMs;
            return existing;
        });

        if (buckets.size() > MAX_TRACKED_KEYS) {
            evictExpiredOrOldest(nowMs);
        }

        if (tracked.bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
            return;
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many authentication attempts. Please try again shortly."
        );
        problem.setType(URI.create("https://ridealert.dev/errors/" + ErrorCode.RATE_LIMITED.slug()));
        problem.setTitle(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", ErrorCode.RATE_LIMITED.name());
        String traceId = MDC.get(CorrelationIdFilter.MDC_TRACE_ID);
        if (traceId != null) {
            problem.setProperty("traceId", traceId);
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", "60");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    private void evictExpiredOrOldest(long nowMs) {
        buckets.entrySet().removeIf(entry -> isExpired(entry.getValue().lastAccessMs, nowMs));
        if (buckets.size() <= MAX_TRACKED_KEYS) {
            return;
        }
        int toRemove = buckets.size() - MAX_TRACKED_KEYS;
        buckets.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().lastAccessMs))
                .limit(toRemove)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(buckets::remove);
    }

    private static boolean isExpired(long lastAccessMs, long nowMs) {
        return (nowMs - lastAccessMs) > BUCKET_IDLE_TTL.toMillis();
    }

    private Bucket newBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(authRequestsPerMinute)
                .refillGreedy(authRequestsPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    private static String resolveClientKey(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String category = KNOWN_AUTH_PATHS.contains(uri) ? uri : "/api/v1/auth/other";
        return request.getRemoteAddr() + ":" + category;
    }

    private static final class TrackedBucket {
        final Bucket bucket;
        volatile long lastAccessMs;

        TrackedBucket(Bucket bucket, long lastAccessMs) {
            this.bucket = bucket;
            this.lastAccessMs = lastAccessMs;
        }
    }
}
