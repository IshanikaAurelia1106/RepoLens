package com.repolens.controller;

import com.repolens.service.WebhookService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/github")
    public Map<String, Object> receiveGithubWebhook(
            @RequestHeader(name = "X-GitHub-Event", required = false) String event,
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature256,
            @RequestBody String payload) {
        return webhookService.processGithubWebhook(event, signature256, payload);
    }
}
