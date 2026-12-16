package com.minimydocs.category;

import com.minimydocs.common.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;

/** Dữ liệu vào/ra của API danh mục. */
public final class CategoryDtos {

    private CategoryDtos() {}

    public record CategoryRequest(
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Pattern(regexp = "#[0-9A-Fa-f]{6}", message = "phải có dạng #RRGGBB") String color) {

        public CategoryRequest {
            name = Texts.clean(name);
            color = color == null ? null : color.strip().toUpperCase(Locale.ROOT);
        }
    }

    public record CategoryResponse(long id, String name, String color, long documentCount) {

        static CategoryResponse of(Category category, long documentCount) {
            return new CategoryResponse(category.getId(), category.getName(), category.getColor(), documentCount);
        }
    }

    public record CategoryListResponse(List<CategoryResponse> items, long uncategorizedCount) {}
}
