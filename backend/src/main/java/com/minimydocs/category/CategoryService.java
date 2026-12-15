package com.minimydocs.category;

import com.minimydocs.auth.UserRepository;
import com.minimydocs.category.CategoryDtos.CategoryListResponse;
import com.minimydocs.category.CategoryDtos.CategoryRequest;
import com.minimydocs.category.CategoryDtos.CategoryResponse;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentRepository;
import java.util.HashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Danh mục của người dùng (FR-CAT). Thao tác ghi khóa dòng người dùng để hai request song song không cùng
 * vượt giới hạn 50 hay tạo trùng tên.
 */
@Service
@RequiredArgsConstructor
public class CategoryService {

    static final int MAX_CATEGORIES = 50;

    private final CategoryRepository categories;
    private final DocumentRepository documents;
    private final UserRepository users;
    private final OwnershipService ownership;

    @Transactional(readOnly = true)
    public CategoryListResponse list(long userId) {
        var counts = new HashMap<Long, Long>();
        for (var row : documents.countByCategory(userId)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        var items = categories.findByUserIdOrderByName(userId).stream()
                .map(c -> CategoryResponse.of(c, counts.getOrDefault(c.getId(), 0L))).toList();
        return new CategoryListResponse(items, documents.countByUserIdAndCategoryIsNull(userId));
    }

    @Transactional
    public CategoryResponse create(long userId, CategoryRequest request) {
        var owner = lockOwner(userId);
        if (categories.countByUserId(userId) >= MAX_CATEGORIES) {
            throw new ApiException(ErrorCode.CATEGORY_LIMIT_REACHED);
        }
        if (categories.existsByUserIdAndName(userId, request.name())) {
            throw new ApiException(ErrorCode.CATEGORY_NAME_EXISTS);
        }
        var category = new Category();
        category.setUser(owner);
        category.setName(request.name());
        category.setColor(request.color());
        return CategoryResponse.of(categories.saveAndFlush(category), 0);
    }

    @Transactional
    public CategoryResponse update(long userId, long id, CategoryRequest request) {
        lockOwner(userId);
        var category = ownership.category(id, userId);
        if (categories.existsByUserIdAndNameAndIdNot(userId, request.name(), id)) {
            throw new ApiException(ErrorCode.CATEGORY_NAME_EXISTS);
        }
        category.setName(request.name());
        category.setColor(request.color());
        categories.saveAndFlush(category);
        var count = documents.countByCategory(userId).stream().filter(r -> r[0].equals(id)).mapToLong(r -> (Long) r[1])
                .sum();
        return CategoryResponse.of(category, count);
    }

    /** Tài liệu thuộc danh mục tự về "Chưa phân loại" nhờ khóa ngoại ON DELETE SET NULL. */
    @Transactional
    public void delete(long userId, long id) {
        lockOwner(userId);
        categories.delete(ownership.category(id, userId));
        categories.flush();
    }

    private com.minimydocs.auth.User lockOwner(long userId) {
        return users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }
}
