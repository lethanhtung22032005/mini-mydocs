package com.minimydocs.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.category.CategoryDtos.CategoryRequest;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.DocumentRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Test đơn vị luật danh mục, không cần DB. */
class CategoryServiceTest {

    CategoryRepository categories = mock(CategoryRepository.class);
    DocumentRepository documents = mock(DocumentRepository.class);
    UserRepository users = mock(UserRepository.class);
    OwnershipService ownership = mock(OwnershipService.class);
    CategoryService service = new CategoryService(categories, documents, users, ownership);
    CategoryRequest request = new CategoryRequest("Học tập", "#4F46E5");

    @BeforeEach
    void setUp() {
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(new User()));
    }

    private static void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    /** Giả lập khóa tự tăng mà DB gán khi lưu. */
    private static Category withId(Category category) {
        ReflectionTestUtils.setField(category, "id", 1L);
        return category;
    }

    private static Category category(long id, String name) {
        var category = new Category();
        ReflectionTestUtils.setField(category, "id", id);
        category.setName(name);
        category.setColor("#000000");
        return category;
    }

    @Test
    void taoKhoaNguoiDungTruocKhiDemVaKiemTraTrung() {
        when(categories.saveAndFlush(any(Category.class))).thenAnswer(i -> withId(i.getArgument(0)));

        service.create(1L, request);

        var order = inOrder(users, categories);
        order.verify(users).findByIdForUpdate(1L);
        order.verify(categories).countByUserId(1L);
        order.verify(categories).existsByUserIdAndName(1L, "Học tập");
    }

    @Test
    void taoLuuDungTenVaMau() {
        when(categories.saveAndFlush(any(Category.class))).thenAnswer(i -> withId(i.getArgument(0)));

        var response = service.create(1L, request);

        assertThat(response.name()).isEqualTo("Học tập");
        assertThat(response.color()).isEqualTo("#4F46E5");
        assertThat(response.documentCount()).isZero();
    }

    @Test
    void taoKhiDaDu50BaoLimitReachedVaKhongLuu() {
        when(categories.countByUserId(1L)).thenReturn(50L);

        assertCode(() -> service.create(1L, request), ErrorCode.CATEGORY_LIMIT_REACHED);
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void taoVoi49DanhMucConDuocVaVoi50ThiKhong() {
        when(categories.saveAndFlush(any(Category.class))).thenAnswer(i -> withId(i.getArgument(0)));
        when(categories.countByUserId(1L)).thenReturn(49L);

        assertThat(service.create(1L, request).name()).isEqualTo("Học tập");
    }

    @Test
    void taoTrungTenBaoNameExists() {
        when(categories.existsByUserIdAndName(1L, "Học tập")).thenReturn(true);

        assertCode(() -> service.create(1L, request), ErrorCode.CATEGORY_NAME_EXISTS);
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void suaTrungTenCuaDanhMucKhacBaoNameExists() {
        var current = category(5L, "Cũ");
        when(ownership.category(5L, 1L)).thenReturn(current);
        when(categories.existsByUserIdAndNameAndIdNot(1L, "Học tập", 5L)).thenReturn(true);

        assertCode(() -> service.update(1L, 5L, request), ErrorCode.CATEGORY_NAME_EXISTS);
        assertThat(current.getName()).isEqualTo("Cũ");
    }

    @Test
    void suaDoiTenVaMau() {
        var current = category(5L, "Cũ");
        when(ownership.category(5L, 1L)).thenReturn(current);
        when(categories.saveAndFlush(current)).thenReturn(current);

        var response = service.update(1L, 5L, request);

        assertThat(response.name()).isEqualTo("Học tập");
        assertThat(current.getColor()).isEqualTo("#4F46E5");
    }

    @Test
    void suaDanhMucKhongPhaiCuaMinhThiNotFoundVaKhongLuu() {
        when(ownership.category(9L, 1L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND));

        assertCode(() -> service.update(1L, 9L, request), ErrorCode.NOT_FOUND);
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void xoaDanhMucCuaMinh() {
        var current = category(5L, "Cũ");
        when(ownership.category(5L, 1L)).thenReturn(current);

        service.delete(1L, 5L);

        verify(categories).delete(current);
    }

    @Test
    void xoaDanhMucKhongPhaiCuaMinhThiNotFoundVaKhongXoa() {
        when(ownership.category(9L, 1L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND));

        assertCode(() -> service.delete(1L, 9L), ErrorCode.NOT_FOUND);
        verify(categories, never()).delete(any());
    }

    @Test
    void khongCoNguoiDungThiUnauthorized() {
        when(users.findByIdForUpdate(2L)).thenReturn(Optional.empty());

        assertCode(() -> service.create(2L, request), ErrorCode.UNAUTHORIZED);
    }
}
