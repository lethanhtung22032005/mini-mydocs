package com.minimydocs.auth;

import com.minimydocs.auth.ProfileDtos.ChangePasswordRequest;
import com.minimydocs.auth.ProfileDtos.ProfileResponse;
import com.minimydocs.auth.ProfileDtos.UpdateProfileRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profile;

    @GetMapping
    ProfileResponse get(@AuthenticationPrincipal Jwt jwt) {
        return profile.get(userId(jwt));
    }

    @PutMapping
    ProfileResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return profile.update(userId(jwt), request);
    }

    @PutMapping("/password")
    ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request,
            @CookieValue(name = "refresh_token", required = false) String refreshToken) {
        profile.changePassword(userId(jwt), request, refreshToken);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/avatar")
    ResponseEntity<Void> uploadAvatar(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
        profile.saveAvatar(userId(jwt), file);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/avatar")
    ResponseEntity<Resource> avatar(@AuthenticationPrincipal Jwt jwt) {
        var avatar = profile.avatar(userId(jwt));
        return ResponseEntity.ok()
                .contentType(avatar.type())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(avatar.content());
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
