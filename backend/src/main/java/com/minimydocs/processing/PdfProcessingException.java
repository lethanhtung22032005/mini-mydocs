package com.minimydocs.processing;

import lombok.Getter;

/** Lỗi xử lý PDF. Thông điệp chỉ nêu loại lỗi: không chứa đường dẫn hay nội dung tài liệu. */
@Getter
public class PdfProcessingException extends RuntimeException {

    private final PdfFailure failure;

    public PdfProcessingException(PdfFailure failure) {
        super(failure.name());
        this.failure = failure;
    }
}
