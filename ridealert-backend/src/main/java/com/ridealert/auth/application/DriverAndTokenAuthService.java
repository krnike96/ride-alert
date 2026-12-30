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
import com.ridealert.device.domain.Device;
import com.ridealert.device.domain.DeviceRepository;
import com.ridealert.driver.domain.Driver;
import com.ridealert.driver.domain.DriverRepository;
import com.ridealert.trip.domain.TripRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DriverAndTokenAuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final DeviceRepository deviceRepository;
    private final TripRepository tripRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final AppProperties.JwtProperties jwtProperties;
    private final Clock clock;
    private final String dummyHash;

    public DriverAndTokenAuthService(
            DriverRepository driverRepository,
            UserRepository userRepository,
            DeviceRepository deviceRepository,
            TripRepository tripRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuditService auditService,
            AppProperties appProperties,
            Clock clock
    ) {
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.deviceRepository = deviceRepository;
        this.tripRepository = tripRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.jwtProperties = appProperties.jwt();
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("timing-mitigation-driver-pin");
    }

    @Transactional(noRollbackFor = DomainException.class)
    public AuthDtos.DriverAuthResponse loginDriver(AuthDtos.DriverLoginRequest request, String ipAddress) {
        String code = request.employeeCode().trim();
        Instant now = clock.instant();
        Driver driver = resolveDriver(request.companyId(), code);
        if (driver == null) {
            passwordEncoder.matches(request.pin(), dummyHash);
            throw DomainException.unauthorized("Invalid credentials.");
        }

        if (!driver.isLoginAllowed() || driver.isLocked(now)) {
            auditService.record(
                    driver.getCompanyId(), AuditLog.ActorType.DRIVER, driver.getId(),
                    "DRIVER_LOGIN_BLOCKED", "DRIVER", driver.getId().toString(), Map.of(), ipAddress
            );
            throw DomainException.unauthorized("Invalid credentials.");
        }

        if (!passwordEncoder.matches(request.pin(), driver.getPinHash())) {
            driver.recordFailedLogin(now, MAX_FAILED_ATTEMPTS, LOCK_DURATION);
            auditService.record(
                    driver.getCompanyId(), AuditLog.ActorType.DRIVER, driver.getId(),
                    "DRIVER_LOGIN_FAILED", "DRIVER", driver.getId().toString(), Map.of(), ipAddress
            );
            throw DomainException.unauthorized("Invalid credentials.");
        }

        // Enforce single active device per driver: allow same-device re-login, block other devices.
        String trimmedDevice = (request.deviceIdentifier() != null && !request.deviceIdentifier().isBlank())
                ? request.deviceIdentifier().trim()
                : null;
        Device existingDevice = trimmedDevice != null
                ? deviceRepository.findByCompanyIdAndDeviceIdentifier(driver.getCompanyId(), trimmedDevice).orElse(null)
                : null;

        List<RefreshToken> activeTokens = refreshTokenService.findActive(RefreshToken.SubjectType.DRIVER, driver.getId());
        boolean hasOtherDeviceSession = activeTokens.stream().anyMatch(token ->
                token.getDeviceId() == null
                        || existingDevice == null
                        || !token.getDeviceId().equals(existingDevice.getId())
        );

        if (hasOtherDeviceSession) {
            boolean onActiveTrip = tripRepository.existsActiveTripForDriver(driver.getCompanyId(), driver.getId());
            auditService.record(
                    driver.getCompanyId(), AuditLog.ActorType.DRIVER, driver.getId(),
                    "DRIVER_LOGIN_CONFLICT", "DRIVER", driver.getId().toString(),
                    Map.of("activeTrip", onActiveTrip), ipAddress
            );
            String message = onActiveTrip
                    ? "Driver is currently on an active trip on another device. Login blocked to avoid interrupting active monitoring."
                    : "Driver is already signed in on another device. Sign out there or ask your fleet admin to release the session.";
            throw DomainException.conflict(message);
        }

        // Replace any previous token on the same device so only one active session exists.
        if (!activeTokens.isEmpty()) {
            refreshTokenService.revokeAll(RefreshToken.SubjectType.DRIVER, driver.getId());
        }

        driver.recordSuccessfulLogin(now);
        UUID deviceId = upsertDevice(driver, trimmedDevice, request.appVersion(), now);

        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(
                driver.getId(), driver.getCompanyId(), Role.DRIVER, driver.getEmployeeCode());
        var accessToken = jwtService.issueAccessToken(principal, jwtProperties.mobileAccessTokenTtl(), deviceId);
        var refreshToken = refreshTokenService.issue(
                driver.getCompanyId(), RefreshToken.SubjectType.DRIVER, driver.getId(), deviceId, jwtProperties.mobileRefreshTokenTtl());

        auditService.record(
                driver.getCompanyId(), AuditLog.ActorType.DRIVER, driver.getId(),
                "DRIVER_LOGIN_SUCCESS", "DRIVER", driver.getId().toString(), Map.of(), ipAddress
        );

        return new AuthDtos.DriverAuthResponse(
                accessToken.value(),
                refreshToken.value(),
                accessToken.expiresInSeconds(),
                new AuthDtos.DriverSummary(driver.getId(), driver.getCompanyId(), driver.getEmployeeCode(), driver.getName())
        );
    }

    @Transactional(noRollbackFor = DomainException.class)
    public RefreshOutcome refresh(String rawRefreshToken, boolean fromCookie) {
        var rotated = refreshTokenService.rotate(
                rawRefreshToken,
                jwtProperties.webRefreshTokenTtl(),
                jwtProperties.mobileRefreshTokenTtl(),
                fromCookie
        );

        AuthenticatedPrincipal principal = loadPrincipal(rotated.subjectType(), rotated.subjectId(), rotated.companyId());
        Duration accessTtl = rotated.subjectType() == RefreshToken.SubjectType.DRIVER
                ? jwtProperties.mobileAccessTokenTtl()
                : jwtProperties.webAccessTokenTtl();
        UUID deviceId = rotated.subjectType() == RefreshToken.SubjectType.DRIVER ? rotated.deviceId() : null;
        var accessToken = jwtService.issueAccessToken(principal, accessTtl, deviceId);

        AuthDtos.TokenRefreshResponse body = new AuthDtos.TokenRefreshResponse(
                accessToken.value(),
                fromCookie ? null : rotated.nextToken().value(),
                accessToken.expiresInSeconds()
        );
        Duration cookieTtl = fromCookie ? rotated.ttl() : Duration.ZERO;
        return new RefreshOutcome(body, fromCookie ? rotated.nextToken().value() : null, cookieTtl);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private Driver resolveDriver(UUID companyId, String employeeCode) {
        if (companyId != null) {
            return driverRepository.findByCompanyIdAndEmployeeCodeIgnoreCaseAndDeletedAtIsNull(companyId, employeeCode)
                    .orElse(null);
        }
        List<Driver> matches = driverRepository.findAllByEmployeeCodeIgnoreCaseAndDeletedAtIsNull(employeeCode);
        if (matches.size() != 1) {
            return null;
        }
        return matches.getFirst();
    }

    private UUID upsertDevice(Driver driver, String rawIdentifier, String appVersion, Instant now) {
        if (rawIdentifier == null || rawIdentifier.isBlank()) {
            return null;
        }
        String identifier = rawIdentifier.trim();
        Device device = deviceRepository.findByCompanyIdAndDeviceIdentifier(driver.getCompanyId(), identifier)
                .map(existing -> {
                    existing.recordHeartbeat(driver.getId(), appVersion, now);
                    return existing;
                })
                .orElseGet(() -> deviceRepository.save(new Device(
                        UUID.randomUUID(), driver.getCompanyId(), driver.getId(), identifier,
                        appVersion != null ? appVersion.trim() : null, now)));
        return device.getId();
    }

    private AuthenticatedPrincipal loadPrincipal(RefreshToken.SubjectType type, UUID subjectId, UUID companyId) {
        if (type == RefreshToken.SubjectType.USER) {
            User user = userRepository.findById(subjectId)
                    .filter(u -> u.isActive() && u.getCompanyId().equals(companyId))
                    .orElseThrow(() -> DomainException.unauthorized("Account is no longer active."));
            return new AuthenticatedPrincipal(user.getId(), user.getCompanyId(), user.getRole(), user.getUsername());
        }
        Driver driver = driverRepository.findByCompanyIdAndIdAndDeletedAtIsNull(companyId, subjectId)
                .filter(Driver::isLoginAllowed)
                .orElseThrow(() -> DomainException.unauthorized("Driver account is no longer active."));
        return new AuthenticatedPrincipal(driver.getId(), driver.getCompanyId(), Role.DRIVER, driver.getEmployeeCode());
    }

    public record RefreshOutcome(AuthDtos.TokenRefreshResponse body, String nextCookieToken, Duration cookieTtl) {
    }
}
