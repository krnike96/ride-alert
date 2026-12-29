package com.ridealert.common.security;

import com.ridealert.auth.domain.Role;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String TENANT_TOPIC_PREFIX = "/topic/companies/";
    private static final Set<String> ALLOWED_TOPIC_SUFFIXES = Set.of("events", "trips", "alerts");

    private final JwtService jwtService;

    public StompAuthChannelInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            handleConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            handleSubscribe(accessor);
        } else if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new AccessDeniedException("Client STOMP SEND frames are not permitted.");
        }
        return message;
    }

    private void handleConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new BadCredentialsException("Missing Bearer token in STOMP CONNECT Authorization header.");
        }

        String rawToken = authHeader.substring(BEARER_PREFIX.length()).trim();
        AuthenticatedPrincipal principal = jwtService.parse(rawToken);
        if (principal.role() != Role.ADMIN && principal.role() != Role.OPERATOR) {
            throw new AccessDeniedException("Only fleet admins or operators may subscribe to realtime telemetry.");
        }

        var auth = new StompPrincipalAuthentication(principal);
        accessor.setUser(auth);
    }

    private void handleSubscribe(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof StompPrincipalAuthentication auth)) {
            throw new AccessDeniedException("Unauthenticated STOMP subscription attempt.");
        }
        String destination = accessor.getDestination();
        String expectedPrefix = TENANT_TOPIC_PREFIX + auth.principal().companyId() + "/";
        if (destination == null || !destination.startsWith(expectedPrefix)) {
            throw new AccessDeniedException("Cross-tenant or unauthorized STOMP subscription denied.");
        }
        String suffix = destination.substring(expectedPrefix.length());
        if (!ALLOWED_TOPIC_SUFFIXES.contains(suffix)) {
            throw new AccessDeniedException("Subscription to unsupported topic denied.");
        }
    }

    public static final class StompPrincipalAuthentication extends org.springframework.security.authentication.AbstractAuthenticationToken {
        private final AuthenticatedPrincipal principal;

        public StompPrincipalAuthentication(AuthenticatedPrincipal principal) {
            super(List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name())));
            this.principal = principal;
            setAuthenticated(true);
        }

        public AuthenticatedPrincipal principal() {
            return principal;
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return principal;
        }
    }
}
