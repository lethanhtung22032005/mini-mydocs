package com.minimydocs.wiki;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wiki")
@RequiredArgsConstructor
class WikiController {
    private final WikiService wiki;

    @PostMapping("/build")
    @ResponseStatus(HttpStatus.ACCEPTED)
    WikiDtos.Status build(@AuthenticationPrincipal Jwt jwt) {
        return wiki.build(userId(jwt));
    }

    @GetMapping
    WikiDtos.Status status(@AuthenticationPrincipal Jwt jwt) {
        return wiki.status(userId(jwt));
    }

    @GetMapping("/pages/{slug}")
    WikiDtos.Page page(@AuthenticationPrincipal Jwt jwt, @PathVariable String slug) {
        return wiki.page(userId(jwt), slug);
    }

    @GetMapping("/export")
    ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt) {
        var zip = wiki.export(userId(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("wiki.zip").build()
                        .toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .body(zip);
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
