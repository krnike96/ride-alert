package com.ridealert.common.security;

import com.ridealert.auth.domain.Role;
import com.ridealert.common.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StompAuthChannelInterceptorTest {

    private JwtService jwtService;
    private StompAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.JwtProperties(
                        Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()),
                        "ridealert-backend",
                        Duration.ofMinutes(15), Duration.ofHours(1),
                        Duration.ofDays(7), Duration.ofDays(30)
                ),
                new AppProperties.CorsProperties(List.of("http://localhost:5173")),
                new AppProperties.RetentionProperties(90),
                new AppProperties.CookieProperties(false, "Lax"),
                new AppProperties.RateLimitProperties(30),
                false
        );
        JwtCryptoConfig config = new JwtCryptoConfig();
        var key = config.jwtSecretKey(props);
        jwtService = new JwtService(config.jwtEncoder(key), config.jwtDecoder(key, props), props,
                Clock.systemUTC());
        interceptor = new StompAuthChannelInterceptor(jwtService);
    }

    @Test
    void rejectsMissingHeaderOnConnect() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msg, null)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rejectsDriverRoleOnConnect() {
        String token = jwtService.issueAccessToken(
                new AuthenticatedPrincipal(UUID.randomUUID(), UUID.randomUUID(), Role.DRIVER, "DRV-1"),
                Duration.ofMinutes(15)).value();
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(msg, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void enforcesTenantScopedSubscribeDestination() {
        UUID companyA = UUID.randomUUID();
        UUID companyB = UUID.randomUUID();
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), companyA, Role.ADMIN, "admin@a.example");
        var auth = new StompAuthChannelInterceptor.StompPrincipalAuthentication(principal);

        StompHeaderAccessor allowed = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowed.setUser(auth);
        allowed.setDestination("/topic/companies/" + companyA + "/events");
        assertThat(interceptor.preSend(MessageBuilder.createMessage(new byte[0], allowed.getMessageHeaders()), null))
                .isNotNull();

        StompHeaderAccessor forbidden = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        forbidden.setUser(auth);
        forbidden.setDestination("/topic/companies/" + companyB + "/events");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], forbidden.getMessageHeaders()), null))
                .isInstanceOf(AccessDeniedException.class);
        StompHeaderAccessor badTopic = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        badTopic.setUser(auth);
        badTopic.setDestination("/topic/companies/" + companyA + "/admin");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], badTopic.getMessageHeaders()), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsClientSendFrames() {
        UUID companyA = UUID.randomUUID();
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), companyA, Role.ADMIN, "admin@a.example");
        var auth = new StompAuthChannelInterceptor.StompPrincipalAuthentication(principal);

        StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setUser(auth);
        send.setDestination("/topic/companies/" + companyA + "/alerts");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), null))
                .isInstanceOf(AccessDeniedException.class);
    }
}
