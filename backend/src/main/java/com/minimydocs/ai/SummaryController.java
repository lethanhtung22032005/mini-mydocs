package com.minimydocs.ai;

import com.minimydocs.ai.SummaryService.SummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents/{id}/summary")
@RequiredArgsConstructor
class SummaryController {
    private final SummaryService summaries;

    @GetMapping
    SummaryResponse show(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return summaries.show(Long.parseLong(jwt.getSubject()), id);
    }

    /** Tạo mới, hoặc tạo lại và thay bản cũ. */
    @PostMapping
    SummaryResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return summaries.create(Long.parseLong(jwt.getSubject()), id);
    }
}
