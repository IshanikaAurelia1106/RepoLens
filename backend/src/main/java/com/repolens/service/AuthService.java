package com.repolens.service;

import org.springframework.util.StringUtils;
import com.repolens.config.AppProperties;
import com.repolens.dto.AuthConfigDto;
import com.repolens.dto.AuthUserDto;
import com.repolens.entity.GithubAccount;
import com.repolens.entity.User;
import com.repolens.exception.GithubIntegrationException;
import com.repolens.exception.ResourceNotFoundException;
import com.repolens.integration.GithubApiClient;
import com.repolens.integration.GithubModels.GithubUser;
import com.repolens.integration.GithubModels.OAuthTokenResponse;
import com.repolens.integration.GithubModels.RateLimitSnapshot;
import com.repolens.repository.GithubAccountRepository;
import com.repolens.repository.UserRepository;
import com.repolens.security.JwtService;
import com.repolens.security.TokenEncryptionService;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppProperties appProperties;
    private final GithubApiClient githubApiClient;
    private final UserRepository userRepository;
    private final GithubAccountRepository githubAccountRepository;
    private final TokenEncryptionService tokenEncryptionService;
    private final JwtService jwtService;
    private final DemoWorkspaceService demoWorkspaceService;

    public AuthService(
            AppProperties appProperties,
            GithubApiClient githubApiClient,
            UserRepository userRepository,
            GithubAccountRepository githubAccountRepository,
            TokenEncryptionService tokenEncryptionService,
            JwtService jwtService,
            DemoWorkspaceService demoWorkspaceService) {
        this.appProperties = appProperties;
        this.githubApiClient = githubApiClient;
        this.userRepository = userRepository;
        this.githubAccountRepository = githubAccountRepository;
        this.tokenEncryptionService = tokenEncryptionService;
        this.jwtService = jwtService;
        this.demoWorkspaceService = demoWorkspaceService;
    }

    public AuthConfigDto getAuthConfig() {
        return new AuthConfigDto(
                appProperties.getGithub().isOauthConfigured(),
                appProperties.isDemoMode(),
                "/api/auth/github",
                appProperties.getGithub().getRedirectUri());
    }

    public String createOAuthState() {
        return jwtService.createOAuthStateToken();
    }

    public String buildGithubAuthorizeRedirect(String state) {
        return githubApiClient.buildAuthorizeUrl(state);
    }

    @Transactional
    public String handleGithubCallback(String code, String stateParam, String stateCookie) {
        if (!jwtService.validateOAuthStateToken(stateParam, stateCookie)) {
            throw new GithubIntegrationException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_OAUTH_STATE",
                    "Invalid or expired OAuth state parameter. Please restart GitHub login.");
        }
        if (code == null || code.isBlank()) {
            throw new GithubIntegrationException(
                    HttpStatus.BAD_REQUEST,
                    "MISSING_OAUTH_CODE",
                    "GitHub authorization code was missing from callback.");
        }

        OAuthTokenResponse tokenResponse = githubApiClient.exchangeCodeForToken(code);
        AtomicReference<RateLimitSnapshot> rateRef = new AtomicReference<>();
        GithubUser ghUser = githubApiClient.fetchAuthenticatedUser(tokenResponse.accessToken(), rateRef);
        if (ghUser == null || ghUser.id() == null || ghUser.login() == null) {
            throw new GithubIntegrationException(
                    HttpStatus.BAD_GATEWAY,
                    "GITHUB_PROFILE_UNAVAILABLE",
                    "Failed to retrieve authenticated GitHub user profile.");
        }

        String resolvedEmail = ghUser.email();
        if (resolvedEmail == null || resolvedEmail.isBlank()) {
            resolvedEmail = githubApiClient.fetchPrimaryEmail(tokenResponse.accessToken(), rateRef).orElse(null);
        }

        Optional<GithubAccount> existingAccountOpt = githubAccountRepository.findByGithubUserId(ghUser.id());
        User user;
        GithubAccount account;

        if (existingAccountOpt.isPresent()) {
            account = existingAccountOpt.get();
            user = account.getUser();
            user.setDisplayName(ghUser.name() != null ? ghUser.name() : ghUser.login());
            user.setAvatarUrl(ghUser.avatarUrl());
            if (resolvedEmail != null) {
                user.setEmail(resolvedEmail);
            }
            user = userRepository.save(user);
        } else {
            String uniqueUsername = resolveUniqueUsername(ghUser.login());
            user = new User();
            user.setUsername(uniqueUsername);
            user.setDisplayName(ghUser.name() != null ? ghUser.name() : ghUser.login());
            user.setEmail(resolvedEmail);
            user.setAvatarUrl(ghUser.avatarUrl());
            user.setDemo(false);
            user = userRepository.save(user);

            account = new GithubAccount();
            account.setUser(user);
            account.setGithubUserId(ghUser.id());
            account.setConnectedAt(Instant.now());
        }

        account.setLogin(ghUser.login());
        account.setName(ghUser.name());
        account.setEmail(resolvedEmail);
        account.setAvatarUrl(ghUser.avatarUrl());
        account.setProfileUrl(ghUser.htmlUrl());
        account.setAccessTokenEncrypted(tokenEncryptionService.encrypt(tokenResponse.accessToken()));
        account.setTokenScope(tokenResponse.scope());
        if (rateRef.get() != null) {
            account.setRateLimitRemaining(rateRef.get().remaining());
            account.setRateLimitResetAt(rateRef.get().resetAt());
        }
        githubAccountRepository.save(account);

        return jwtService.createSessionToken(user);
    }

    @Transactional
    public DemoLoginResult loginDemoUser() {
        User demoUser = demoWorkspaceService.getOrInitializeDemoUser();
        String token = jwtService.createSessionToken(demoUser);
        return new DemoLoginResult(token, getAuthenticatedUser(demoUser.getId()));
    }

    public record DemoLoginResult(String token, AuthUserDto user) {
    }

    @Transactional(readOnly = true)
    public AuthUserDto getAuthenticatedUser(Long userId) {
        if (userId == null) {
            return unauthenticatedDto();
        }
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return unauthenticatedDto();
        }
        User user = userOpt.get();
        Optional<GithubAccount> ghOpt = githubAccountRepository.findByUserId(user.getId());
        GithubAccount gh = ghOpt.orElse(null);

        return new AuthUserDto(
                true,
                user.getId(),
                user.getUsername(),
                user.getDisplayName() != null ? user.getDisplayName() : user.getUsername(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.isDemo(),
                gh != null,
                gh != null ? gh.getLogin() : null,
                gh != null ? gh.getProfileUrl() : null,
                gh != null ? gh.getLastSyncAt() : null,
                gh != null ? gh.getLastSyncStatus() : (user.isDemo() ? "DEMO" : "NEVER"),
                gh != null ? gh.getRateLimitRemaining() : null,
                gh != null ? gh.getRateLimitResetAt() : null);
    }

    @Transactional
    public void disconnectGithub(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        githubAccountRepository.findByUserId(user.getId())
                .ifPresent(githubAccountRepository::delete);
    }

    private String resolveUniqueUsername(String ghLogin) {
        if (userRepository.findByUsername(ghLogin).isEmpty()) {
            return ghLogin;
        }
        int suffix = 1;
        while (userRepository.findByUsername(ghLogin + "-" + suffix).isPresent()) {
            suffix++;
        }
        return ghLogin + "-" + suffix;
    }

    private AuthUserDto unauthenticatedDto() {
        return new AuthUserDto(false, null, null, null, null, null, false, false,
                null, null, null, null, null, null);
    }

    @Transactional
    public TokenLoginResult loginWithGithubToken(String accessToken) {
        if (!StringUtils.hasText(accessToken)) {
            throw new IllegalArgumentException("GitHub token is required.");
        }

        AtomicReference<RateLimitSnapshot> rateLimit = new AtomicReference<>();
        var githubUser = githubApiClient.fetchAuthenticatedUser(accessToken.trim(), rateLimit);

        User user = githubAccountRepository.findByGithubUserId(githubUser.id())
                .map(GithubAccount::getUser)
                .orElseGet(() -> {
                    User newUser = new User();
                    newUser.setUsername(resolveUniqueUsername(githubUser.login()));
                    newUser.setRole("USER");
                    newUser.setDemo(false);
                    return userRepository.save(newUser);
                });

        user.setEmail(githubUser.email());
        user.setDisplayName(githubUser.name());
        user.setAvatarUrl(githubUser.avatarUrl());
        user.setDemo(false);
        user = userRepository.save(user);

        GithubAccount account = githubAccountRepository.findByGithubUserId(githubUser.id())
                .orElseGet(GithubAccount::new);

        account.setUser(user);
        account.setGithubUserId(githubUser.id());
        account.setLogin(githubUser.login());
        account.setName(githubUser.name());
        account.setEmail(githubUser.email());
        account.setAvatarUrl(githubUser.avatarUrl());
        account.setProfileUrl(githubUser.htmlUrl());
        account.setAccessTokenEncrypted(tokenEncryptionService.encrypt(accessToken.trim()));
        account.setTokenScope("Personal Access Token");
        account.setConnectedAt(Instant.now());

        if (rateLimit.get() != null) {
            account.setRateLimitRemaining(rateLimit.get().remaining());
            account.setRateLimitResetAt(rateLimit.get().resetAt());
        }

        githubAccountRepository.save(account);
        return new TokenLoginResult(
                jwtService.createSessionToken(user),
                getAuthenticatedUser(user.getId()));
    }

    public record TokenLoginResult(String token, AuthUserDto user) {
    }

}
