package com.minimydocs.tag;

import com.minimydocs.tag.TagService.TagResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TagController {
    record TagList(List<TagResponse> items) {}

    private final TagService tags;

    /** Các tag đang dùng, kèm số tài liệu. Gắn và bỏ tag qua PATCH /api/documents/{id}. */
    @GetMapping("/api/tags")
    TagList list(@AuthenticationPrincipal Jwt jwt) {
        return new TagList(tags.list(Long.parseLong(jwt.getSubject())));
    }
}
