package com.ridealert.auth.application;

import com.ridealert.auth.domain.RefreshToken;
import com.ridealert.auth.domain.RefreshTokenRepository;
import com.ridealert.common.error.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-28T09:00:00Z");

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesHashInsteadOfRawToken() {
        UUID companyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        var issued = service.issue(companyId, RefreshToken.SubjectType.USER, userId, null, Duration.ofDays(7));

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        assertThat(issued.value()).isNotBlank();
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
    }

    @Test
    void rotatesActiveTokenAndRevokesPrevious() {
        UUID companyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String raw = "active-raw-token";
        RefreshToken existing = new RefreshToken(
                UUID.randomUUID(), companyId, RefreshToken.SubjectType.USER, userId,
                RefreshTokenService.sha256Hex(raw), null, NOW.plus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(1)));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.sha256Hex(raw))).thenReturn(Optional.of(existing));

        var rotated = service.rotate(raw, Duration.ofDays(7), Duration.ofDays(30), true);

        assertThat(existing.getRevokedAt()).isEqualTo(NOW);
        assertThat(rotated.subjectId()).isEqualTo(userId);
        assertThat(rotated.ttl()).isEqualTo(Duration.ofDays(7));
        assertThat(rotated.nextToken().value()).isNotEqualTo(raw);
        verify(repository).save(any(RefreshToken.class));
    }

    @Test
    void rejectsUserTokenOutsideCookieChannel() {
        UUID companyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String raw = "web-raw-token";
        RefreshToken existing = new RefreshToken(
                UUID.randomUUID(), companyId, RefreshToken.SubjectType.USER, userId,
                RefreshTokenService.sha256Hex(raw), null, NOW.plus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(1)));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.sha256Hex(raw))).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.rotate(raw, Duration.ofDays(7), Duration.ofDays(30), false))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void revokesAllSessionsWhenRevokedTokenIsReused() {
        UUID companyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String raw = "stolen-revoked-token";
        RefreshToken reused = new RefreshToken(
                UUID.randomUUID(), companyId, RefreshToken.SubjectType.USER, userId,
                RefreshTokenService.sha256Hex(raw), null, NOW.plus(Duration.ofDays(1)), NOW.minus(Duration.ofDays(2)));
        reused.revoke(NOW.minus(Duration.ofHours(1)));
        when(repository.findByTokenHashForUpdate(RefreshTokenService.sha256Hex(raw))).thenReturn(Optional.of(reused));

        assertThatThrownBy(() -> service.rotate(raw, Duration.ofDays(7), Duration.ofDays(30), true))
                .isInstanceOf(DomainException.class);

        verify(repository).revokeAllForSubject(RefreshToken.SubjectType.USER, userId, NOW);
    }
}
