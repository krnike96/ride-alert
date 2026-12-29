package com.ridealert.auth.application;

import com.ridealert.auth.api.AuthDtos;
import com.ridealert.auth.domain.RefreshToken;
import com.ridealert.auth.domain.Role;
import com.ridealert.auth.domain.User;
import com.ridealert.auth.domain.UserRepository;
import com.ridealert.common.audit.AuditLog;
import com.ridealert.common.audit.AuditService;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.error.DomainException;
import com.ridealert.common.security.AuthenticatedPrincipal;
import com.ridealert.common.security.JwtService;
import com.ridealert.tenant.domain.Company;
import com.ridealert.tenant.domain.CompanyRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminAuthService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final String DEFAULT_TIMEZONE = "Asia/Kolkata";

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final AppProperties.JwtProperties jwtProperties;
    private final Clock clock;
    private final String dummyHash;

    public AdminAuthService(
            CompanyRepository companyRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuditService auditService,
            AppProperties appProperties,
            Clock clock
    ) {
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.jwtProperties = appProperties.jwt();
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("timing-mitigation-placeholder-secret");
    }

    @Transactional
    public AuthResult signup(AuthDtos.AdminSignupRequest request, String ipAddress) {
        String email = request.email().trim().toLowerCase();
        String username = request.username().trim();
        String timezone = resolveTimezone(request.timezone());

        if (userRepository.existsByEmailIgnoreCase(email) || userRepository.existsByUsernameIgnoreCase(username)) {
            throw DomainException.conflict("Email or username is already registered.");
        }

        Instant now = clock.instant();
        Company company = companyRepository.save(new Company(UUID.randomUUID(), request.companyName().trim(), timezone, now));
        User user = userRepository.save(new User(
                UUID.randomUUID(),
                company.getId(),
                username,
                email,
                passwordEncoder.encode(request.password()),
                Role.ADMIN,
                now
        ));

        auditService.record(
                company.getId(),
                AuditLog.ActorType.USER,
                user.getId(),
                "ADMIN_SIGNUP",
                "COMPANY",
                company.getId().toString(),
                Map.of("companyName", company.getName()),
                ipAddress
        );

        return issueTokens(user);
    }

    @Transactional(noRollbackFor = DomainException.class)
    public AuthResult login(AuthDtos.AdminLoginRequest request, String ipAddress) {
        String identifier = request.identifier().trim();
        Instant now = clock.instant();

        User user = userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase(identifier, identifier)
                .orElse(null);

        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw DomainException.unauthorized("Invalid credentials.");
        }

        if (!user.isActive() || user.isLocked(now)) {
            auditService.record(
                    user.getCompanyId(), AuditLog.ActorType.USER, user.getId(),
                    "ADMIN_LOGIN_BLOCKED", "USER", user.getId().toString(), Map.of(), ipAddress
            );
            throw DomainException.unauthorized("Invalid credentials.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now, MAX_FAILED_ATTEMPTS, LOCK_DURATION);
            auditService.record(
                    user.getCompanyId(), AuditLog.ActorType.USER, user.getId(),
                    "ADMIN_LOGIN_FAILED", "USER", user.getId().toString(),
                    Map.of("failedAttempts", user.getFailedLoginAttempts()), ipAddress
            );
            throw DomainException.unauthorized("Invalid credentials.");
        }

        user.recordSuccessfulLogin(now);
        auditService.record(
                user.getCompanyId(), AuditLog.ActorType.USER, user.getId(),
                "ADMIN_LOGIN_SUCCESS", "USER", user.getId().toString(), Map.of(), ipAddress
        );
        return issueTokens(user);
    }

    private AuthResult issueTokens(User user) {
        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                user.getId(), user.getCompanyId(), user.getRole(), user.getUsername());
        var accessToken = jwtService.issueAccessToken(principal, jwtProperties.webAccessTokenTtl());
        var refreshToken = refreshTokenService.issue(
                user.getCompanyId(), RefreshToken.SubjectType.USER, user.getId(), null, jwtProperties.webRefreshTokenTtl());

        AuthDtos.AdminAuthResponse response = new AuthDtos.AdminAuthResponse(
                accessToken.value(),
                accessToken.expiresInSeconds(),
                new AuthDtos.UserSummary(user.getId(), user.getCompanyId(), user.getUsername(), user.getEmail(), user.getRole())
        );
        return new AuthResult(response, refreshToken.value(), jwtProperties.webRefreshTokenTtl());
    }

    private static String resolveTimezone(String requested) {
        if (requested == null || requested.isBlank()) {
            return DEFAULT_TIMEZONE;
        }
        try {
            return ZoneId.of(requested.trim()).getId();
        } catch (RuntimeException ex) {
            throw DomainException.badRequest("Invalid timezone identifier.");
        }
    }

    public record AuthResult(AuthDtos.AdminAuthResponse response, String refreshToken, Duration refreshTtl) {
    }
}
