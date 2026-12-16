package com.minimydocs.ai;

import com.minimydocs.ai.SummaryService.SummaryResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents/{id}")
@RequiredArgsConstructor
class SummaryController {
    private final SummaryService summaries;

    @GetMapping("/summary")
    SummaryResponse show(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestParam(required = false) SummaryStyle style, @RequestParam(required = false) Integer from,
            @RequestParam(required = false) Integer to) {
        return summaries.show(Long.parseLong(jwt.getSubject()), id, new SummaryService.Options(style, from, to));
    }

    @GetMapping("/summaries")
    List<SummaryService.Variant> list(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return summaries.list(Long.parseLong(jwt.getSubject()), id);
    }

    /** Tạo mới, hoặc tạo lại và thay bản cùng kiểu, cùng khoảng trang. Không gửi body là bản mặc định. */
    @PostMapping("/summary")
    SummaryResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestBody(required = false) SummaryService.Options options) {
        return summaries.create(Long.parseLong(jwt.getSubject()), id,
                options == null ? new SummaryService.Options(null, null, null) : options);
    }
}
