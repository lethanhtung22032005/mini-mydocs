package com.minimydocs.document;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import jakarta.persistence.criteria.JoinType;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/**
 * Tham số danh sách tài liệu đã kiểm tra. Mọi giá trị sai ném VALIDATION_ERROR (400) kèm tên tham số;
 * `sort` chỉ nhận danh sách trắng nên không lộ cột nội bộ.
 */
record DocumentQuery(String q, Long categoryId, boolean uncategorized, DocumentStatus status, Long tagId,
        Boolean favorite, int page, int size, String sortField, boolean ascending) {

    static final int DEFAULT_SIZE = 12;
    static final int MAX_SIZE = 100;
    static final int MAX_QUERY_LENGTH = 100;
    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "title", "sizeBytes");
    private static final char ESCAPE = '!';

    static DocumentQuery parse(String q, String categoryId, String status, String tagId, String favorite, String page,
            String size, String sort) {
        var text = q == null ? "" : q.strip();
        if (text.codePointCount(0, text.length()) > MAX_QUERY_LENGTH) {
            throw invalid("q");
        }
        Long category = null;
        var none = false;
        if (categoryId != null) {
            if (categoryId.equals("none")) {
                none = true;
            } else {
                category = parseNumber("categoryId", categoryId);
                if (category < 0) {
                    throw invalid("categoryId");
                }
            }
        }
        DocumentStatus parsedStatus = null;
        if (status != null) {
            try {
                parsedStatus = DocumentStatus.valueOf(status);
            } catch (IllegalArgumentException e) {
                throw invalid("status");
            }
        }
        Long tag = tagId == null ? null : Long.valueOf(parseNumber("tagId", tagId));
        if (tag != null && tag < 0) {
            throw invalid("tagId");
        }
        if (favorite != null && !favorite.equals("true") && !favorite.equals("false")) {
            throw invalid("favorite");
        }
        var pageNumber = page == null ? 0 : parseNumber("page", page);
        var pageSize = size == null ? DEFAULT_SIZE : parseNumber("size", size);
        if (pageNumber < 0 || pageNumber > Integer.MAX_VALUE / MAX_SIZE || pageSize < 1 || pageSize > MAX_SIZE) {
            throw invalid(pageNumber < 0 || pageNumber > Integer.MAX_VALUE / MAX_SIZE ? "page" : "size");
        }
        var field = "createdAt";
        var ascending = false; // mặc định createdAt,desc; có `sort` mà không ghi chiều thì tăng dần
        if (sort != null) {
            var parts = sort.split(",", -1);
            if (parts.length > 2 || !SORT_FIELDS.contains(parts[0])
                    || (parts.length == 2 && !parts[1].equals("asc") && !parts[1].equals("desc"))) {
                throw invalid("sort");
            }
            field = parts[0];
            ascending = parts.length == 1 || parts[1].equals("asc");
        }
        return new DocumentQuery(text, category, none, parsedStatus, tag,
                favorite == null ? null : Boolean.valueOf(favorite), (int) pageNumber, (int) pageSize, field, ascending);
    }

    Pageable pageable() {
        var direction = ascending ? Sort.Direction.ASC : Sort.Direction.DESC;
        return PageRequest.of(page, size, Sort.by(direction, sortField).and(Sort.by(direction, "id")));
    }

    Specification<Document> specification(long userId) {
        return (root, query, cb) -> {
            if (!Long.class.equals(query.getResultType())) {
                root.fetch("category", JoinType.LEFT);
            }
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (!q.isEmpty()) {
                var pattern = "%" + q.replace("" + ESCAPE, ESCAPE + "" + ESCAPE).replace("%", ESCAPE + "%")
                        .replace("_", ESCAPE + "_") + "%";
                predicates.add(cb.or(cb.like(root.get("title"), pattern, ESCAPE),
                        cb.like(root.get("originalName"), pattern, ESCAPE)));
            }
            if (uncategorized) {
                predicates.add(cb.isNull(root.get("category")));
            } else if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (tagId != null) {
                predicates.add(cb.equal(root.join("tags").get("id"), tagId));
            }
            if (favorite != null) {
                predicates.add(cb.equal(root.get("favorite"), favorite));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    private static long parseNumber(String name, String value) {
        if (!value.matches("-?\\d{1,18}")) {
            throw invalid(name);
        }
        return Long.parseLong(value);
    }

    private static ApiException invalid(String parameter) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("parameter", parameter));
    }
}
