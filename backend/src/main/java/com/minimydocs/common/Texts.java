package com.minimydocs.common;

/** Làm sạch chuỗi người dùng nhập, để chuỗi chỉ gồm ký tự trắng hay vô hình không qua được kiểm tra rỗng. */
public final class Texts {
    private static final int ZERO_WIDTH_JOINER = 0x200D; // giữ lại vì emoji ghép cần nó

    private Texts() {}

    /**
     * Bỏ ký tự điều khiển, ký tự định dạng vô hình và surrogate lẻ; đổi mọi loại dấu cách Unicode thành dấu cách
     * thường rồi cắt hai đầu. Giữ xuống dòng và tab.
     */
    public static String clean(String text) {
        if (text == null) return null;
        var out = new StringBuilder(text.length());
        text.codePoints().forEach(c -> {
            if (c == '\n' || c == '\t' || c == ZERO_WIDTH_JOINER) {
                out.appendCodePoint(c);
            } else if (Character.isSpaceChar(c)) {
                out.append(' ');
            } else {
                int type = Character.getType(c);
                if (type != Character.CONTROL && type != Character.FORMAT && type != Character.SURROGATE) {
                    out.appendCodePoint(c);
                }
            }
        });
        var result = out.toString().strip();
        return result.codePoints().anyMatch(Texts::visible) ? result : "";
    }

    /** Ký tự tự hiện được trên màn hình: không tính dấu cách, dấu ghép và các "chữ trống". */
    private static boolean visible(int c) {
        if (Character.isWhitespace(c) || c == ZERO_WIDTH_JOINER) return false;
        if (c == 0x115F || c == 0x1160 || c == 0x3164 || c == 0xFFA0 || c == 0x2800) return false;
        int type = Character.getType(c);
        return type != Character.NON_SPACING_MARK && type != Character.ENCLOSING_MARK
                && type != Character.COMBINING_SPACING_MARK;
    }
}
