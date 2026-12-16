package com.minimydocs.chat;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
class ChatController {
    private final ChatService chat;

    @GetMapping("/documents/{id}/chat")
    ChatDtos.ChatResponse open(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return chat.open(Long.parseLong(jwt.getSubject()), id);
    }
}
