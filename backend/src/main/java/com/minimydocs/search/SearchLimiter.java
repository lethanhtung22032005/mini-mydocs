package com.minimydocs.search;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Mỗi lần tìm tốn một lượt embedding Gemini dùng chung cho mọi người: giới hạn theo người dùng (cửa sổ trượt 1 phút). */
@Component
class SearchLimiter {
    private static final long WINDOW_NANOS = 60_000_000_000L;

    private final int perMinute;
    private final ConcurrentHashMap<Long, Deque<Long>> calls = new ConcurrentHashMap<>();

    SearchLimiter(@Value("${app.search.max-per-minute:30}") int perMinute) {
        this.perMinute = perMinute;
    }

    void acquire(long userId) {
        long now = System.nanoTime();
        var times = calls.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > WINDOW_NANOS) times.pollFirst();
            if (times.size() >= perMinute) throw new ApiException(ErrorCode.SEARCH_LIMIT);
            times.addLast(now);
        }
    }
}
