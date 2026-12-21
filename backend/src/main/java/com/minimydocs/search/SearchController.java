package com.minimydocs.search;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class SearchController {
    private final SearchService search;

    @GetMapping("/api/search")
    SearchService.Result search(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer limit) {
        return search.search(Long.parseLong(jwt.getSubject()), q, limit);
    }
}
