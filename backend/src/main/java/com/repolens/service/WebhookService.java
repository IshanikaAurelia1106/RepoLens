package com.repolens.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.repolens.config.AppProperties;
import com.repolens.entity.RepositoryEntity;
import com.repolens.exception.ApiException;
import com.repolens.repository.RepositoryJpaRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final AppProperties appProperties;
    private final RepositoryJpaRepository repositoryJpaRepository;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public WebhookService(
            AppProperties appProperties,
            RepositoryJpaRepository repositoryJpaRepository,
            NotificationService notificationService,
            ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> processGithubWebhook(String event, String signature256, String payload) {
        verifySignature(signature256, payload);

        try {
            JsonNode root = objectMapper.readTree(payload);
            String fullName = root.path("repository").path("full_name").asText(null);
            if (fullName == null) {
                return Map.of("accepted", true, "event", event != null ? event : "unknown", "processed", false);
            }
            RepositoryEntity repo = repositoryJpaRepository.findFirstByFullNameIgnoreCase(fullName).orElse(null);
            if (repo == null) {
                return Map.of("accepted", true, "event", event != null ? event : "unknown", "processed", false);
            }

            if ("push".equals(event)) {
                int commitCount = root.path("commits").size();
                notificationService.createNotification(
                        repo.getUser(), repo, "NEW_ACTIVITY", "INFO",
                        "New push to " + repo.getFullName(),
                        commitCount + " commit(s) pushed via GitHub webhook.",
                        "#/repositories/" + repo.getId());
            } else if ("release".equals(event)) {
                String tag = root.path("release").path("tag_name").asText("new release");
                notificationService.createNotification(
                        repo.getUser(), repo, "NEW_RELEASE", "INFO",
                        "Release event in " + repo.getFullName(),
                        "Release " + tag + " (" + root.path("action").asText("published") + ").",
                        "#/repositories/" + repo.getId());
            } else if ("issues".equals(event) || "pull_request".equals(event)) {
                String action = root.path("action").asText("updated");
                String title = "issues".equals(event)
                        ? root.path("issue").path("title").asText("Issue activity")
                        : root.path("pull_request").path("title").asText("Pull request activity");
                notificationService.createNotification(
                        repo.getUser(), repo, "ISSUE_PR_ACTIVITY", "INFO",
                        repo.getFullName() + " " + event.replace('_', ' ') + " " + action,
                        title,
                        "#/repositories/" + repo.getId());
            }
            return Map.of("accepted", true, "event", event != null ? event : "unknown", "processed", true);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Failed to parse GitHub webhook payload: {}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_PAYLOAD", "Malformed webhook JSON payload.");
        }
    }

    private void verifySignature(String signature256, String payload) {
        String secret = appProperties.getGithub().getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "WEBHOOK_SECRET_NOT_CONFIGURED",
                    "GITHUB_WEBHOOK_SECRET is not configured on the server.");
        }
        if (signature256 == null || !signature256.startsWith("sha256=")) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_WEBHOOK_SIGNATURE",
                    "Missing or malformed X-Hub-Signature-256 header.");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expected = "sha256=" + HexFormat.of().formatHex(digest);
            if (!MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signature256.getBytes(StandardCharsets.UTF_8))) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_SIGNATURE",
                        "GitHub webhook signature verification failed.");
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "WEBHOOK_VERIFICATION_ERROR",
                    "Error verifying webhook signature.");
        }
    }
}
