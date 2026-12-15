package com.minimydocs.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** Mã lỗi trả ra API. Task nào cần mã nghiệp vụ mới (SRS 6.2) thì thêm vào đây. */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dữ liệu chưa hợp lệ. Hãy sửa các trường được liệt kê rồi gửi lại."),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Yêu cầu sai cú pháp hoặc thiếu tham số. Hãy kiểm tra lại dữ liệu gửi lên."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Bạn chưa đăng nhập hoặc phiên đã hết hạn. Hãy đăng nhập lại."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy nội dung yêu cầu. Có thể nó đã bị xóa."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Đường dẫn này không hỗ trợ phương thức đã dùng."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Định dạng dữ liệu gửi lên không được hỗ trợ."),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "File vượt quá 20 MB. Hãy nén hoặc tách file rồi tải lại."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Hệ thống gặp lỗi. Vui lòng thử lại sau."),
    EMAIL_EXISTS(HttpStatus.CONFLICT, "Email đã được sử dụng. Hãy đăng nhập hoặc dùng email khác."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không đúng."),
    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Đăng nhập tạm khóa vì sai mật khẩu 5 lần. Hãy thử lại sau 15 phút."),
    PASSWORD_ATTEMPTS_LOCKED(HttpStatus.LOCKED,
            "Bạn đã nhập sai mật khẩu hiện tại quá nhiều lần. Hãy thử lại sau 15 phút.");

    private final HttpStatus status;
    private final String message;
}
