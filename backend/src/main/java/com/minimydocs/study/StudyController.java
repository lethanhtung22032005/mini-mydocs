package com.minimydocs.study;

import com.minimydocs.study.StudyDtos.AddedResponse;
import com.minimydocs.study.StudyDtos.CardRequest;
import com.minimydocs.study.StudyDtos.CardResponse;
import com.minimydocs.study.StudyDtos.Overview;
import com.minimydocs.study.StudyDtos.PageRange;
import com.minimydocs.study.StudyDtos.ReviewRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class StudyController {
    private final StudyService study;

    @GetMapping("/study")
    Overview overview(@AuthenticationPrincipal Jwt jwt) {
        return study.overview(userId(jwt));
    }

    /** Tối đa 30 thẻ đến hạn; ôn hết thì gọi lại để lấy tiếp. */
    @GetMapping("/study/queue")
    List<CardResponse> queue(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long documentId) {
        return study.queue(userId(jwt), documentId);
    }

    @GetMapping("/documents/{id}/cards")
    List<CardResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return study.list(userId(jwt), id);
    }

    @PostMapping("/documents/{id}/cards")
    @ResponseStatus(HttpStatus.CREATED)
    CardResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody CardRequest request) {
        return study.create(userId(jwt), id, request);
    }

    @PostMapping("/documents/{id}/cards/generate")
    AddedResponse generate(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestBody(required = false) PageRange range) {
        return study.generate(userId(jwt), id, range);
    }

    @PostMapping("/documents/{id}/cards/from-quiz")
    AddedResponse fromQuiz(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @RequestBody(required = false) PageRange range) {
        return study.fromQuiz(userId(jwt), id, range);
    }

    @PutMapping("/cards/{id}")
    CardResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody CardRequest request) {
        return study.update(userId(jwt), id, request);
    }

    @DeleteMapping("/cards/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        study.delete(userId(jwt), id);
    }

    @PostMapping("/cards/{id}/review")
    CardResponse review(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @Valid @RequestBody ReviewRequest request) {
        return study.review(userId(jwt), id, request);
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
