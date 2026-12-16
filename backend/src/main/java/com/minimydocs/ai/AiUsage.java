package com.minimydocs.ai;

import java.util.function.Supplier;

/** Ai đang dùng AI cho tài liệu nào, để ghi ai_usage_logs; chỉ có hiệu lực trong luồng hiện tại. */
public final class AiUsage {
    public record Scope(long userId, Long documentId) {}

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private AiUsage() {}

    public static <T> T in(long userId, Long documentId, Supplier<T> call) {
        var previous = CURRENT.get();
        CURRENT.set(new Scope(userId, documentId));
        try {
            return call.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static Scope current() {
        return CURRENT.get();
    }
}
