package com.minimydocs.processing;

/** Văn bản thô của một trang (số trang tính từ 1). Chưa chuẩn hóa khoảng trắng: việc của bước chia chunk. */
public record PageText(int pageNumber, String text) {}
