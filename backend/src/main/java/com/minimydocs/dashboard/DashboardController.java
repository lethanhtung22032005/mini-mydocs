package com.minimydocs.dashboard;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class DashboardController {
    private final DashboardService dashboard;

    @GetMapping("/api/dashboard")
    DashboardService.Dashboard show(@AuthenticationPrincipal Jwt jwt) {
        return dashboard.show(Long.parseLong(jwt.getSubject()));
    }
}
