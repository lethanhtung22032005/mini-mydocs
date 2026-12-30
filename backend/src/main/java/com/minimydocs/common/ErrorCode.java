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
    INVALID_FILE_TYPE(HttpStatus.BAD_REQUEST, "Chỉ hỗ trợ file PDF hoặc Word (.pdf, .docx, .doc), đúng định dạng theo đuôi file."),
    DUPLICATE_DOCUMENT(HttpStatus.CONFLICT,
            "Tài liệu đã tồn tại trong thư viện. Bạn có thể vẫn tải lên hoặc hủy."),
    STORAGE_QUOTA_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY,
            "Dung lượng lưu trữ không đủ (tối đa 500 MB mỗi tài khoản). Hãy xóa bớt tài liệu rồi thử lại."),
    CATEGORY_NAME_EXISTS(HttpStatus.CONFLICT, "Tên danh mục đã tồn tại. Hãy chọn tên khác."),
    CATEGORY_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY,
            "Bạn đã đạt tối đa 50 danh mục. Hãy xóa bớt danh mục không dùng rồi thử lại."),
    CARD_LIMIT_REACHED(HttpStatus.UNPROCESSABLE_ENTITY,
            "Tài liệu này đã có tối đa 300 thẻ ôn tập. Hãy xóa bớt thẻ rồi thử lại."),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT,
            "Chỉ xử lý lại được tài liệu đã xử lý xong hoặc bị lỗi. Hãy chờ tài liệu xử lý xong."),
    REPROCESS_LIMIT(HttpStatus.TOO_MANY_REQUESTS,
            "Mỗi tài liệu chỉ xử lý lại được 3 lần trong một giờ. Hãy thử lại sau."),
    SEARCH_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "Bạn tìm kiếm quá nhanh. Hãy đợi một chút rồi thử lại."),
    AI_QUOTA_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS,
            "Bạn đã dùng hết lượt AI hôm nay cho chức năng này. Lượt mới có từ 00:00 (giờ Việt Nam)."),
    SUMMARY_NOT_FOUND(HttpStatus.NOT_FOUND, "Tài liệu này chưa có bản tóm tắt."),
    SCOPE_EMPTY(HttpStatus.CONFLICT, "Phạm vi của phiên này không còn tài liệu nào sẵn sàng."),
    WIKI_BUILD_RUNNING(HttpStatus.CONFLICT, "Wiki đang được cập nhật. Hãy đợi lần này xong rồi thử lại."),
    WIKI_NO_DOCUMENTS(HttpStatus.CONFLICT, "Chưa có tài liệu nào sẵn sàng để tạo wiki."),
    DOCUMENT_NOT_READY(HttpStatus.CONFLICT, "Tài liệu chưa xử lý xong. Hãy đợi đến khi sẵn sàng rồi thử lại."),
    AI_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AI đang bận, vui lòng thử lại sau."),
    PASSWORD_ATTEMPTS_LOCKED(HttpStatus.LOCKED,
            "Bạn đã nhập sai mật khẩu hiện tại quá nhiều lần. Hãy thử lại sau 15 phút.");

    private final HttpStatus status;
    private final String message;
}
