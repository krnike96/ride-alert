package com.ridealert.auth.application;

import com.ridealert.auth.domain.RefreshToken;
import com.ridealert.auth.domain.RefreshTokenRepository;
import com.ridealert.common.error.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Transactional
    public IssuedRefreshToken issue(
            UUID companyId,
            RefreshToken.SubjectType subjectType,
            UUID subjectId,
            UUID deviceId,
            Duration ttl
    ) {
        Instant now = clock.instant();
        String rawToken = generateOpaqueToken();
        String hash = sha256Hex(rawToken);
        Instant expiresAt = now.plus(ttl);

        RefreshToken entity = new RefreshToken(
                UUID.randomUUID(),
                companyId,
                subjectType,
                subjectId,
                hash,
                deviceId,
                expiresAt,
                now
        );
        refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(rawToken, expiresAt);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public RotatedRefreshToken rotate(String rawToken, Duration userTtl, Duration driverTtl, boolean fromCookie) {
        if (rawToken == null || rawToken.isBlank()) {
            throw DomainException.unauthorized("Refresh token is missing.");
        }

        Instant now = clock.instant();
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(sha256Hex(rawToken))
                .orElseThrow(() -> DomainException.unauthorized("Invalid refresh token."));

        if (existing.getRevokedAt() != null) {
            // Reuse of a rotated/revoked token indicates potential compromise: revoke all sessions
            log.warn("Detected refresh token reuse for subject {}:{}", existing.getSubjectType(), existing.getSubjectId());
            refreshTokenRepository.revokeAllForSubject(existing.getSubjectType(), existing.getSubjectId(), now);
            throw DomainException.unauthorized("Refresh token has been revoked.");
        }

        if (!existing.isActive(now)) {
            throw DomainException.unauthorized("Refresh token has expired.");
        }

        if (existing.getSubjectType() == RefreshToken.SubjectType.USER && !fromCookie) {
            throw DomainException.unauthorized("Web refresh tokens must be sent via HttpOnly cookie.");
        }
        if (existing.getSubjectType() == RefreshToken.SubjectType.DRIVER && fromCookie) {
            throw DomainException.unauthorized("Driver refresh tokens are not accepted via cookie.");
        }

        Duration effectiveTtl = existing.getSubjectType() == RefreshToken.SubjectType.DRIVER
                ? driverTtl
                : userTtl;

        existing.revoke(now);
        IssuedRefreshToken next = issue(
                existing.getCompanyId(),
                existing.getSubjectType(),
                existing.getSubjectId(),
                existing.getDeviceId(),
                effectiveTtl
        );
        return new RotatedRefreshToken(
                existing.getCompanyId(),
                existing.getSubjectType(),
                existing.getSubjectId(),
                existing.getDeviceId(),
                next,
                effectiveTtl
        );
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        refreshTokenRepository.findByTokenHash(sha256Hex(rawToken))
                .ifPresent(token -> token.revoke(now));
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> findActive(RefreshToken.SubjectType subjectType, UUID subjectId) {
        return refreshTokenRepository.findActiveForSubject(subjectType, subjectId, clock.instant());
    }

    @Transactional
    public int revokeAll(RefreshToken.SubjectType subjectType, UUID subjectId) {
        return refreshTokenRepository.revokeAllForSubject(subjectType, subjectId, clock.instant());
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record IssuedRefreshToken(String value, Instant expiresAt) {
    }

    public record RotatedRefreshToken(
            UUID companyId,
            RefreshToken.SubjectType subjectType,
            UUID subjectId,
            UUID deviceId,
            IssuedRefreshToken nextToken,
            Duration ttl
    ) {
    }
}
