package com.ridealert.common.security;

import com.ridealert.auth.domain.RefreshToken;
import com.ridealert.auth.domain.RefreshTokenRepository;
import com.ridealert.auth.domain.Role;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class RideAlertJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public RideAlertJwtAuthenticationConverter(RefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        AuthenticatedPrincipal principal;
        UUID deviceId;
        try {
            principal = JwtService.fromJwt(jwt);
            deviceId = JwtService.deviceIdFromJwt(jwt);
        } catch (RuntimeException ex) {
            throw new BadCredentialsException("Malformed JWT claims", ex);
        }

        // Enforce immediate session revocation for driver access tokens.
        if (principal.role() == Role.DRIVER) {
            Instant now = clock.instant();
            boolean active = deviceId != null
                    ? refreshTokenRepository.existsActiveForSubjectAndDevice(
                            RefreshToken.SubjectType.DRIVER, principal.subjectId(), deviceId, now)
                    : refreshTokenRepository.existsActiveForSubject(
                            RefreshToken.SubjectType.DRIVER, principal.subjectId(), now);
            if (!active) {
                throw new BadCredentialsException("Driver session has been revoked.");
            }
        }

        Collection<GrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()));
        return new RideAlertAuthenticationToken(principal, jwt, authorities);
    }

    public static final class RideAlertAuthenticationToken extends AbstractAuthenticationToken {
        private final AuthenticatedPrincipal principal;
        private final Jwt jwt;

        public RideAlertAuthenticationToken(
                AuthenticatedPrincipal principal,
                Jwt jwt,
                Collection<? extends GrantedAuthority> authorities
        ) {
            super(authorities);
            this.principal = principal;
            this.jwt = jwt;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return jwt.getTokenValue();
        }

        @Override
        public AuthenticatedPrincipal getPrincipal() {
            return principal;
        }
    }
}
