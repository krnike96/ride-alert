package com.ridealert.auth.api;

import com.ridealert.auth.application.AdminAuthService;
import com.ridealert.common.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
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
    private final boolean secureCookie;

    public AuthController(AdminAuthService adminAuthService, AppProperties appProperties) {
        this.adminAuthService = adminAuthService;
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
