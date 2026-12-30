package com.ridealert.common.security;

import com.ridealert.auth.domain.Role;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.error.DomainException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class JwtService {

    public static final String CLAIM_COMPANY_ID = "company_id";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_HANDLE = "handle";
    public static final String CLAIM_DEVICE_ID = "did";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final AppProperties.JwtProperties jwtProperties;
    private final Clock clock;

    public JwtService(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder, AppProperties appProperties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.jwtProperties = appProperties.jwt();
        this.clock = clock;
    }

    public IssuedToken issueAccessToken(AuthenticatedPrincipal principal, Duration ttl) {
        return issueAccessToken(principal, ttl, null);
    }

    public IssuedToken issueAccessToken(AuthenticatedPrincipal principal, Duration ttl, UUID deviceId) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(principal.subjectId().toString())
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_COMPANY_ID, principal.companyId().toString())
                .claim(CLAIM_ROLE, principal.role().name())
                .claim(CLAIM_HANDLE, principal.usernameOrCode());
        if (deviceId != null) {
            builder.claim(CLAIM_DEVICE_ID, deviceId.toString());
        }

        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, builder.build())).getTokenValue();
        return new IssuedToken(token, expiresAt, ttl.toSeconds());
    }

    public AuthenticatedPrincipal parse(String rawToken) {
        try {
            Jwt jwt = jwtDecoder.decode(rawToken);
            return fromJwt(jwt);
        } catch (JwtException | IllegalArgumentException ex) {
            throw DomainException.unauthorized("Invalid or expired access token.");
        }
    }

    public static AuthenticatedPrincipal fromJwt(Jwt jwt) {
        UUID subjectId = UUID.fromString(jwt.getSubject());
        UUID companyId = UUID.fromString(jwt.getClaimAsString(CLAIM_COMPANY_ID));
        Role role = Role.valueOf(jwt.getClaimAsString(CLAIM_ROLE));
        String handle = jwt.getClaimAsString(CLAIM_HANDLE);
        return new AuthenticatedPrincipal(subjectId, companyId, role, handle);
    }

    public static UUID deviceIdFromJwt(Jwt jwt) {
        String raw = jwt.getClaimAsString(CLAIM_DEVICE_ID);
        return (raw == null || raw.isBlank()) ? null : UUID.fromString(raw);
    }

    public record IssuedToken(String value, Instant expiresAt, long expiresInSeconds) {
    }
}
