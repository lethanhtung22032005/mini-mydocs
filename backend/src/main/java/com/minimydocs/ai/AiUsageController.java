package com.minimydocs.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class AiUsageController {
    private final AiUsageService usage;

    @GetMapping("/api/ai-usage")
    AiUsageService.Usage show(@AuthenticationPrincipal Jwt jwt) {
        return usage.show(Long.parseLong(jwt.getSubject()));
    }
}
