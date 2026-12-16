package com.minimydocs.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.auth.AuthDtos.LoginRequest;
import com.minimydocs.auth.AuthDtos.RegisterRequest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Test đơn vị luật đăng ký/đăng nhập, không cần DB. */
class AuthServiceTest {

    UserRepository users = mock(UserRepository.class);
    PasswordEncoder passwords = mock(PasswordEncoder.class);
    LoginAttemptService attempts = mock(LoginAttemptService.class);
    AuthService service;

    @BeforeEach
    void setUp() {
        when(passwords.encode("khong-co-tai-khoan")).thenReturn("dummy-hash");
        when(passwords.encode("Matkhau123")).thenReturn("hash-that");
        service = new AuthService(users, passwords, attempts);
    }

    private static void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private static User user(String hash) {
        var user = new User();
        user.setEmail("an@mail.com");
        user.setPasswordHash(hash);
        return user;
    }

    @Test
    void dangKyLuuMatKhauDaBamKhongLuuBanRo() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));

        var saved = service.register(new RegisterRequest("an@mail.com", "An", "Matkhau123"));

        assertThat(saved.getPasswordHash()).isEqualTo("hash-that");
        assertThat(saved.getEmail()).isEqualTo("an@mail.com");
    }

    @Test
    void dangKyMatKhauQua72ByteBiTuChoiKhongChamDb() {
        var tooLong = "a1" + "x".repeat(71);

        assertCode(() -> service.register(new RegisterRequest("an@mail.com", "An", tooLong)),
                ErrorCode.VALIDATION_ERROR);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void dangKyEmailDaCoBaoEmailExists() {
        when(users.existsByEmail("an@mail.com")).thenReturn(true);

        assertCode(() -> service.register(new RegisterRequest("an@mail.com", "An", "Matkhau123")),
                ErrorCode.EMAIL_EXISTS);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void dangKyDuaNhauBiKhoaDuyNhatChanThanhEmailExists() {
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("uk_users_email"));

        assertCode(() -> service.register(new RegisterRequest("an@mail.com", "An", "Matkhau123")),
                ErrorCode.EMAIL_EXISTS);
    }

    @Test
    void dangNhapKhiDangBiKhoaBaoLockedVaKhongTraCuuTaiKhoan() {
        when(attempts.countAndCheckLocked("an@mail.com")).thenReturn(true);

        assertCode(() -> service.login(new LoginRequest("an@mail.com", "Matkhau123")), ErrorCode.ACCOUNT_LOCKED);
        verify(users, never()).findByEmail(any());
        verify(attempts, never()).clear(any());
    }

    @Test
    void dangNhapDungXoaBoDemVaTraNguoiDung() {
        var found = user("hash-that");
        when(users.findByEmail("an@mail.com")).thenReturn(Optional.of(found));
        when(passwords.matches("Matkhau123", "hash-that")).thenReturn(true);

        assertThat(service.login(new LoginRequest("an@mail.com", "Matkhau123"))).isSameAs(found);
        verify(attempts).clear("an@mail.com");
    }

    @Test
    void dangNhapSaiMatKhauBaoInvalidCredentialsVaKhongXoaBoDem() {
        when(users.findByEmail("an@mail.com")).thenReturn(Optional.of(user("hash-that")));
        when(passwords.matches("Sai12345", "hash-that")).thenReturn(false);

        assertCode(() -> service.login(new LoginRequest("an@mail.com", "Sai12345")), ErrorCode.INVALID_CREDENTIALS);
        verify(attempts, never()).clear(any());
    }

    @Test
    void emailKhongTonTaiVanBamBangHashGiaDeKhongLoThoiGian() {
        when(users.findByEmail("la@mail.com")).thenReturn(Optional.empty());
        when(passwords.matches("Matkhau123", "dummy-hash")).thenReturn(true); // dù khớp cũng phải từ chối

        assertCode(() -> service.login(new LoginRequest("la@mail.com", "Matkhau123")), ErrorCode.INVALID_CREDENTIALS);
        verify(passwords).matches("Matkhau123", "dummy-hash");
        verify(attempts, never()).clear(any());
    }

    @Test
    void layNguoiDungKhiTaiKhoanDaMatCoiNhuChuaDangNhap() {
        when(users.findById(7L)).thenReturn(Optional.empty());

        assertCode(() -> service.get(7L), ErrorCode.UNAUTHORIZED);
    }
}
