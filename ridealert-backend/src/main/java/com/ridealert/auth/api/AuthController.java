package com.ridealert.auth.api;

import com.ridealert.auth.application.AdminAuthService;
import com.ridealert.auth.application.DriverAndTokenAuthService;
import com.ridealert.common.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "ridealert_refresh";

    private final AdminAuthService adminAuthService;
    private final DriverAndTokenAuthService driverAndTokenAuthService;
    private final boolean secureCookie;

    public AuthController(
            AdminAuthService adminAuthService,
            DriverAndTokenAuthService driverAndTokenAuthService,
            AppProperties appProperties
    ) {
        this.adminAuthService = adminAuthService;
        this.driverAndTokenAuthService = driverAndTokenAuthService;
        // Require Secure cookies unless running against plain HTTP localhost in dev
        this.secureCookie = !appProperties.openApiEnabled();
    }

    @PostMapping("/admin/signup")
    public ResponseEntity<AuthDtos.AdminAuthResponse> adminSignup(
            @Valid @RequestBody AuthDtos.AdminSignupRequest request,
            HttpServletRequest httpRequest
    ) {
        var result = adminAuthService.signup(request, clientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(result.refreshToken(), result.refreshTtl()).toString())
                .body(result.response());
    }

    @PostMapping("/admin/login")
    public ResponseEntity<AuthDtos.AdminAuthResponse> adminLogin(
            @Valid @RequestBody AuthDtos.AdminLoginRequest request,
            HttpServletRequest httpRequest
    ) {
        var result = adminAuthService.login(request, clientIp(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(result.refreshToken(), result.refreshTtl()).toString())
                .body(result.response());
    }

    @PostMapping("/driver/login")
    public ResponseEntity<AuthDtos.DriverAuthResponse> driverLogin(
            @Valid @RequestBody AuthDtos.DriverLoginRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(driverAndTokenAuthService.loginDriver(request, clientIp(httpRequest)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.TokenRefreshResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieToken,
            @RequestBody(required = false) AuthDtos.RefreshRequest bodyRequest
    ) {
        boolean fromCookie = cookieToken != null && !cookieToken.isBlank();
        String rawToken = fromCookie
                ? cookieToken
                : (bodyRequest != null ? bodyRequest.refreshToken() : null);

        var outcome = driverAndTokenAuthService.refresh(rawToken, fromCookie);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (outcome.nextCookieToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, buildRefreshCookie(outcome.nextCookieToken(), outcome.cookieTtl()).toString());
        }
        return builder.body(outcome.body());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String cookieToken,
            @RequestBody(required = false) AuthDtos.RefreshRequest bodyRequest
    ) {
        String rawToken = (cookieToken != null && !cookieToken.isBlank())
                ? cookieToken
                : (bodyRequest != null ? bodyRequest.refreshToken() : null);
        driverAndTokenAuthService.logout(rawToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseCookie buildRefreshCookie(String token, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
    }

    private static String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
