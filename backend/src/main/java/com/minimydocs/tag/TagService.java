package com.minimydocs.tag;

import com.minimydocs.auth.User;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tag của người dùng (FR-DOC-07). Tag sinh ra khi gắn vào tài liệu và mất khi không còn tài liệu nào dùng, nên không
 * có thao tác tạo/xóa riêng. Hai hàm ghi chỉ gọi trong giao dịch đã khóa dòng người dùng, kẻo hai request song song
 * tạo trùng tên hoặc xóa tag mà request kia vừa gắn.
 */
@Service
@RequiredArgsConstructor
public class TagService {
    public record TagResponse(long id, String name, long documentCount) {}

    private final TagRepository tags;

    @Transactional(readOnly = true)
    public List<TagResponse> list(long userId) {
        return tags.findUsed(userId);
    }

    /**
     * Tag theo tên, chưa có thì tạo. Hai tên MySQL coi là một (Toán, toán) cho ra cùng một tag. Tag tài liệu đang có
     * (`current`) mà được gõ lại khác hoa thường thì đổi tên theo; tài liệu khác gõ khác đi chỉ là dùng lại tag cũ.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<Tag> resolve(User owner, List<String> names, Set<Tag> current) {
        var found = new LinkedHashSet<Tag>();
        for (var name : names) {
            var tag = tags.findByUserIdAndName(owner.getId(), name).orElseGet(() -> {
                var created = new Tag();
                created.setUser(owner);
                created.setName(name);
                return tags.saveAndFlush(created);
            });
            if (current.contains(tag) && !names.contains(tag.getName())) {
                tag.setName(name);
            }
            found.add(tag);
        }
        return found;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void removeUnused(long userId) {
        tags.deleteUnused(userId);
    }
}
