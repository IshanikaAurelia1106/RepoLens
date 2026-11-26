package com.repolens.controller;

import com.repolens.config.AppProperties;
import com.repolens.dto.AuthConfigDto;
import com.repolens.dto.AuthUserDto;
import com.repolens.security.JwtService;
import com.repolens.security.UserPrincipal;
import com.repolens.service.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, AppProperties appProperties) {
        this.authService = authService;
        this.appProperties = appProperties;
    }

    @GetMapping("/config")
    public AuthConfigDto getConfig() {
        return authService.getAuthConfig();
    }

    @GetMapping("/github")
    public void redirectToGithub(HttpServletResponse response) throws IOException {
        String state = authService.createOAuthState();
        String authorizeUrl = authService.buildGithubAuthorizeRedirect(state);

        ResponseCookie stateCookie = ResponseCookie.from(JwtService.OAUTH_STATE_COOKIE_NAME, state)
                .httpOnly(true)
                .secure(appProperties.isCookieSecure())
                .path("/api/auth")
                .maxAge(600)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, stateCookie.toString());
        response.sendRedirect(authorizeUrl);
    }

    @GetMapping("/github/callback")
    public void githubCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @RequestParam(name = "error_description", required = false) String errorDescription,
            @CookieValue(name = JwtService.OAUTH_STATE_COOKIE_NAME, required = false) String stateCookie,
            HttpServletResponse response) throws IOException {

        clearCookie(response, JwtService.OAUTH_STATE_COOKIE_NAME, "/api/auth");

        if (error != null && !error.isBlank()) {
            String msg = errorDescription != null ? errorDescription : error;
            response.sendRedirect(appProperties.getFrontendUrl() + "?auth_error=" + encode(msg));
            return;
        }

        try {
            String sessionJwt = authService.handleGithubCallback(code, state, stateCookie);
            setSessionCookie(response, sessionJwt);
            response.sendRedirect(appProperties.getFrontendUrl() + "?auth=connected");
        } catch (Exception ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : "GitHub authentication failed.";
            response.sendRedirect(appProperties.getFrontendUrl() + "?auth_error=" + encode(msg));
        }
    }

    @PostMapping("/demo")
    public AuthUserDto loginDemo(HttpServletResponse response) {
        AuthService.DemoLoginResult result = authService.loginDemoUser();
        setSessionCookie(response, result.token());
        return result.user();
    }

    public record GithubTokenRequest(String token) {
    }

    @PostMapping("/github/token")
    public AuthUserDto loginWithGithubToken(
            @RequestBody GithubTokenRequest request,
            HttpServletResponse response) {

        AuthService.TokenLoginResult result = authService.loginWithGithubToken(request.token());

        setSessionCookie(response, result.token());
        return result.user();
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletResponse response) {
        clearCookie(response, JwtService.SESSION_COOKIE_NAME, "/");
        return ResponseEntity.ok(Map.of("loggedOut", true));
    }

    @PostMapping("/disconnect-github")
    public ResponseEntity<Map<String, Object>> disconnectGithub(@AuthenticationPrincipal UserPrincipal principal) {
        authService.disconnectGithub(principal.getUserId());
        return ResponseEntity.ok(Map.of("disconnected", true));
    }

    @GetMapping("/me")
    public AuthUserDto me(@AuthenticationPrincipal UserPrincipal principal) {
        Long userId = principal != null ? principal.getUserId() : null;
        return authService.getAuthenticatedUser(userId);
    }

    private void setSessionCookie(HttpServletResponse response, String jwt) {
        ResponseCookie cookie = ResponseCookie.from(JwtService.SESSION_COOKIE_NAME, jwt)
                .httpOnly(true)
                .secure(appProperties.isCookieSecure())
                .path("/")
                .maxAge(7L * 24 * 60 * 60)
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearCookie(HttpServletResponse response, String name, String path) {
        ResponseCookie cookie = ResponseCookie.from(name, "")
                .httpOnly(true)
                .secure(appProperties.isCookieSecure())
                .path(path)
                .maxAge(0)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
