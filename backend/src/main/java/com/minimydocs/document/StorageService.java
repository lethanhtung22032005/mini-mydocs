package com.minimydocs.document;

import java.io.InputStream;
import org.springframework.core.io.Resource;

/** Lưu file PDF. Không tự kiểm tra quyền: nơi gọi phải lấy path từ tài liệu đã lọc theo userId. */
public interface StorageService {

    /** Trả về đường dẫn tương đối {userId}/{uuid}.pdf để ghi vào documents.storage_path. */
    default String store(long userId, InputStream content) {
        return store(userId, content, "pdf");
    }

    /** Như trên nhưng với đuôi tùy chọn (chữ thường và số, ví dụ "png"), dùng cho ảnh đại diện. */
    String store(long userId, InputStream content, String extension);

    /** Ghi (hoặc ghi đè) vào đường dẫn đã biết, dùng cho bản PDF đổi từ file Word. */
    void write(String path, InputStream content);

    Resource load(String path);

    /** Xóa file; file không còn thì bỏ qua. */
    void delete(String path);
}
