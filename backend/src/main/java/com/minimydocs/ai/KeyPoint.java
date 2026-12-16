package com.minimydocs.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** @param answer đáp án, chỉ có ở kiểu câu hỏi ôn tập */
public record KeyPoint(String point, List<Integer> pages, @JsonInclude(JsonInclude.Include.NON_NULL) String answer) {
    public KeyPoint(String point, List<Integer> pages) {
        this(point, pages, null);
    }
}
