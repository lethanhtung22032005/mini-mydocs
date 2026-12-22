package com.minimydocs.chat;

/** Phạm vi của phiên hỏi đáp (FR-CHAT-11). */
public enum ChatScope {
    DOCUMENT, MULTI, CATEGORY,
    /** Mọi tài liệu READY của người dùng tại thời điểm hỏi (FR-CHAT-14). */
    LIBRARY
}
