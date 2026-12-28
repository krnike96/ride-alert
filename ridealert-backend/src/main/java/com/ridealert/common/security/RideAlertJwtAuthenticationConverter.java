package com.ridealert.common.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Collection;
import java.util.List;

public class RideAlertJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        try {
            AuthenticatedPrincipal principal = JwtService.fromJwt(jwt);
            Collection<GrantedAuthority> authorities =
                    List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()));
            return new RideAlertAuthenticationToken(principal, jwt, authorities);
        } catch (RuntimeException ex) {
            throw new BadCredentialsException("Malformed JWT claims", ex);
        }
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
