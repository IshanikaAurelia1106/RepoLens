package com.repolens.controller;

import com.repolens.dto.SettingsDto;
import com.repolens.dto.UpdateSettingsRequest;
import com.repolens.security.UserPrincipal;
import com.repolens.service.SettingsService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public SettingsDto getSettings(@AuthenticationPrincipal UserPrincipal principal) {
        return settingsService.getSettings(principal.getUserId());
    }

    @PutMapping
    public SettingsDto updateSettings(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateSettingsRequest request) {
        return settingsService.updateSettings(principal.getUserId(), request);
    }
}
