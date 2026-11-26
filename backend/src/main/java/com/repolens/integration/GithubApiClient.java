package com.repolens.integration;

import com.repolens.config.AppProperties;
import com.repolens.exception.GithubIntegrationException;
import com.repolens.integration.GithubModels.*;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class GithubApiClient {

    private static final Logger log = LoggerFactory.getLogger(GithubApiClient.class);
    private static final Pattern NEXT_LINK_PATTERN = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"");

    private final AppProperties appProperties;
    private final RestClient apiClient;
    private final RestClient oauthClient;

    public GithubApiClient(AppProperties appProperties) {
        this.appProperties = appProperties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(25_000);

        this.apiClient = RestClient.builder()
                .baseUrl(appProperties.getGithub().getApiBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, "RepoLens/1.0")
                .build();

        this.oauthClient = RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.USER_AGENT, "RepoLens/1.0")
                .build();
    }

    public String buildAuthorizeUrl(String state) {
        String clientId = appProperties.getGithub().getClientId().trim();

        return UriComponentsBuilder
                .fromUriString("https://github.com/login/oauth/authorize")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", appProperties.getGithub().getRedirectUri())
                .queryParam("scope", "read:user user:email repo")
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
    }

    public OAuthTokenResponse exchangeCodeForToken(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", appProperties.getGithub().getClientId());
        form.add("client_secret", appProperties.getGithub().getClientSecret());
        form.add("code", code);
        form.add("redirect_uri", appProperties.getGithub().getRedirectUri());

        OAuthTokenResponse response = executeWithRetry(() -> oauthClient.post()
                .uri(appProperties.getGithub().getOauthTokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(OAuthTokenResponse.class));

        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            String detail = response != null && response.errorDescription() != null
                    ? response.errorDescription()
                    : "GitHub did not return a valid access token.";
            throw new GithubIntegrationException(HttpStatus.BAD_GATEWAY, "GITHUB_OAUTH_EXCHANGE_FAILED", detail);
        }
        return response;
    }

    public GithubUser fetchAuthenticatedUser(String accessToken, AtomicReference<RateLimitSnapshot> rateRef) {
        ResponseEntity<GithubUser> resp = executeApiCall(() -> apiClient.get()
                .uri("/user")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .toEntity(GithubUser.class), rateRef);
        return resp.getBody();
    }

    public Optional<String> fetchPrimaryEmail(String accessToken, AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            ResponseEntity<List<GithubEmail>> resp = executeApiCall(() -> apiClient.get()
                    .uri("/user/emails")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    }), rateRef);
            List<GithubEmail> emails = resp.getBody();
            if (emails == null) {
                return Optional.empty();
            }
            return emails.stream()
                    .filter(e -> e.primary() && e.verified())
                    .map(GithubEmail::email)
                    .findFirst()
                    .or(() -> emails.stream().filter(GithubEmail::verified).map(GithubEmail::email).findFirst());
        } catch (GithubIntegrationException ex) {
            log.debug("Unable to fetch user emails (scope may exclude user:email): {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public List<GithubRepository> fetchAccessibleRepositories(String accessToken,
            AtomicReference<RateLimitSnapshot> rateRef) {
        return fetchPaginated(
                "/user/repos?affiliation=owner,collaborator,organization_member&sort=updated&per_page=100",
                accessToken,
                new ParameterizedTypeReference<>() {
                },
                5,
                rateRef);
    }

    public List<GithubRepository> fetchStarredRepositories(String accessToken,
            AtomicReference<RateLimitSnapshot> rateRef) {
        return fetchPaginated(
                "/user/starred?per_page=100",
                accessToken,
                new ParameterizedTypeReference<>() {
                },
                3,
                rateRef);
    }

    public GithubRepository fetchRepository(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        ResponseEntity<GithubRepository> resp = executeApiCall(() -> apiClient.get()
                .uri("/repos/" + fullName)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .toEntity(GithubRepository.class), rateRef);
        return resp.getBody();
    }

    public List<GithubContributor> fetchContributors(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            return fetchPaginated(
                    "/repos/" + fullName + "/contributors?per_page=100",
                    accessToken,
                    new ParameterizedTypeReference<>() {
                    },
                    2,
                    rateRef);
        } catch (GithubIntegrationException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND || ex.getStatus() == HttpStatus.NO_CONTENT) {
                return List.of();
            }
            throw ex;
        }
    }

    public List<GithubCommitItem> fetchCommits(String accessToken, String fullName, String branch,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            String uri = UriComponentsBuilder.fromPath("/repos/" + fullName + "/commits")
                    .queryParam("sha", branch)
                    .queryParam("per_page", 100)
                    .build()
                    .toUriString();
            return fetchPaginated(uri, accessToken, new ParameterizedTypeReference<>() {
            }, 2, rateRef);
        } catch (GithubIntegrationException ex) {
            if (ex.getStatus() == HttpStatus.CONFLICT || ex.getStatus() == HttpStatus.NOT_FOUND) {
                return List.of();
            }
            throw ex;
        }
    }

    public List<GithubIssue> fetchIssues(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        return fetchPaginated(
                "/repos/" + fullName + "/issues?state=all&sort=updated&direction=desc&per_page=100",
                accessToken,
                new ParameterizedTypeReference<>() {
                },
                2,
                rateRef);
    }

    public List<GithubPullRequest> fetchPullRequests(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        return fetchPaginated(
                "/repos/" + fullName + "/pulls?state=all&sort=updated&direction=desc&per_page=100",
                accessToken,
                new ParameterizedTypeReference<>() {
                },
                2,
                rateRef);
    }

    public List<GithubReview> fetchPullRequestReviews(String accessToken, String fullName, int prNumber,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            ResponseEntity<List<GithubReview>> resp = executeApiCall(() -> apiClient.get()
                    .uri("/repos/" + fullName + "/pulls/" + prNumber + "/reviews?per_page=20")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    }), rateRef);
            return resp.getBody() != null ? resp.getBody() : List.of();
        } catch (GithubIntegrationException ex) {
            return List.of();
        }
    }

    public List<GithubRelease> fetchReleases(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        return fetchPaginated(
                "/repos/" + fullName + "/releases?per_page=50",
                accessToken,
                new ParameterizedTypeReference<>() {
                },
                2,
                rateRef);
    }

    public Optional<GithubRelease> fetchLatestRelease(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            ResponseEntity<GithubRelease> resp = executeApiCall(() -> apiClient.get()
                    .uri("/repos/" + fullName + "/releases/latest")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toEntity(GithubRelease.class), rateRef);
            return Optional.ofNullable(resp.getBody());
        } catch (GithubIntegrationException ex) {
            return Optional.empty();
        }
    }

    public Optional<SbomWrapper> fetchSbom(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        ResponseEntity<SbomWrapper> resp = executeApiCall(() -> apiClient.get()
                .uri("/repos/" + fullName + "/dependency-graph/sbom")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .toEntity(SbomWrapper.class), rateRef);
        return Optional.ofNullable(resp.getBody());
    }

    public Optional<GithubContentFile> fetchFileContent(String accessToken, String fullName, String path,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            ResponseEntity<GithubContentFile> resp = executeApiCall(() -> apiClient.get()
                    .uri("/repos/" + fullName + "/contents/" + path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toEntity(GithubContentFile.class), rateRef);
            return Optional.ofNullable(resp.getBody());
        } catch (GithubIntegrationException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw ex;
        }
    }

    public Optional<List<DependabotAlert>> fetchDependabotAlerts(String accessToken, String fullName,
            AtomicReference<RateLimitSnapshot> rateRef) {
        try {
            ResponseEntity<List<DependabotAlert>> resp = executeApiCall(() -> apiClient.get()
                    .uri("/repos/" + fullName + "/dependabot/alerts?state=open&per_page=100")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    }), rateRef);
            return Optional.ofNullable(resp.getBody());
        } catch (GithubIntegrationException ex) {
            // Dependabot alerts often require security_events scope or repo admin
            // permissions
            return Optional.empty();
        }
    }

    private <T> List<T> fetchPaginated(
            String initialUri,
            String accessToken,
            ParameterizedTypeReference<List<T>> typeRef,
            int maxPages,
            AtomicReference<RateLimitSnapshot> rateRef) {

        List<T> results = new ArrayList<>();
        String nextUrl = initialUri;
        int page = 0;

        while (nextUrl != null && page < maxPages) {
            String target = nextUrl;
            ResponseEntity<List<T>> response = executeApiCall(() -> {
                RestClient.RequestHeadersSpec<?> spec = target.startsWith("http")
                        ? apiClient.get().uri(URI.create(target))
                        : apiClient.get().uri(target);
                return spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .retrieve()
                        .toEntity(typeRef);
            }, rateRef);

            if (response.getBody() != null) {
                results.addAll(response.getBody());
            }
            nextUrl = extractNextLink(response.getHeaders().getFirst(HttpHeaders.LINK));
            page++;
        }
        return results;
    }

    private String extractNextLink(String linkHeader) {
        if (linkHeader == null || linkHeader.isBlank()) {
            return null;
        }
        Matcher matcher = NEXT_LINK_PATTERN.matcher(linkHeader);
        return matcher.find() ? matcher.group(1) : null;
    }

    private <T> ResponseEntity<T> executeApiCall(
            Supplier<ResponseEntity<T>> call,
            AtomicReference<RateLimitSnapshot> rateRef) {
        ResponseEntity<T> response = executeWithRetry(call);
        updateRateLimit(response.getHeaders(), rateRef);
        return response;
    }

    private void updateRateLimit(HttpHeaders headers, AtomicReference<RateLimitSnapshot> rateRef) {
        if (rateRef == null || headers == null) {
            return;
        }
        String remStr = headers.getFirst("X-RateLimit-Remaining");
        String resetStr = headers.getFirst("X-RateLimit-Reset");
        Integer rem = null;
        Instant resetAt = null;
        try {
            if (remStr != null) {
                rem = Integer.parseInt(remStr);
            }
            if (resetStr != null) {
                resetAt = Instant.ofEpochSecond(Long.parseLong(resetStr));
            }
        } catch (NumberFormatException ignored) {
            // Ignore malformed headers
        }
        if (rem != null || resetAt != null) {
            rateRef.set(new RateLimitSnapshot(rem, resetAt));
        }
    }

    private <T> T executeWithRetry(Supplier<T> action) {
        int maxAttempts = 3;
        long delayMs = 600L;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return action.get();
            } catch (HttpClientErrorException ex) {
                int code = ex.getStatusCode().value();
                String remaining = ex.getResponseHeaders() != null
                        ? ex.getResponseHeaders().getFirst("X-RateLimit-Remaining")
                        : null;
                if ((code == 403 || code == 429) && "0".equals(remaining)) {
                    throw new GithubIntegrationException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "GITHUB_RATE_LIMIT_EXCEEDED",
                            "GitHub API rate limit exceeded. Please wait until the rate limit window resets.",
                            ex);
                }
                if (code == 401) {
                    throw new GithubIntegrationException(
                            HttpStatus.UNAUTHORIZED,
                            "GITHUB_TOKEN_INVALID",
                            "GitHub authorization expired or was revoked. Please reconnect your GitHub account.",
                            ex);
                }
                if (code == 403) {
                    throw new GithubIntegrationException(
                            HttpStatus.FORBIDDEN,
                            "GITHUB_PERMISSION_DENIED",
                            "GitHub denied access to this resource due to missing permissions or repository settings.",
                            ex);
                }
                if (code == 404) {
                    throw new GithubIntegrationException(
                            HttpStatus.NOT_FOUND,
                            "GITHUB_RESOURCE_NOT_FOUND",
                            "Requested GitHub resource was not found or is inaccessible.",
                            ex);
                }
                if (code == 409) {
                    throw new GithubIntegrationException(
                            HttpStatus.CONFLICT,
                            "GITHUB_EMPTY_REPOSITORY",
                            "Repository is empty or has no commits yet.",
                            ex);
                }
                throw new GithubIntegrationException(
                        HttpStatus.BAD_GATEWAY,
                        "GITHUB_API_CLIENT_ERROR",
                        "GitHub API error (" + code + "): " + ex.getStatusText(),
                        ex);
            } catch (HttpServerErrorException | ResourceAccessException ex) {
                if (attempt == maxAttempts) {
                    throw new GithubIntegrationException(
                            HttpStatus.BAD_GATEWAY,
                            "GITHUB_API_UNAVAILABLE",
                            "GitHub API is temporarily unavailable after retries. Please try again later.",
                            ex);
                }
                log.warn("Transient GitHub API failure (attempt {}/{}): {}", attempt, maxAttempts, ex.getMessage());
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new GithubIntegrationException(
                            HttpStatus.SERVICE_UNAVAILABLE, "SYNC_INTERRUPTED", "GitHub sync interrupted.", ie);
                }
                delayMs *= 2;
            }
        }
        throw new GithubIntegrationException(HttpStatus.BAD_GATEWAY, "GITHUB_API_ERROR", "GitHub request failed.");
    }
}
