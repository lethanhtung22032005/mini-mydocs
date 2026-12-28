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

    /** Tag theo tên, chưa có thì tạo. Hai tên MySQL coi là một (Toán, toán) cho ra cùng một tag. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<Tag> resolve(User owner, List<String> names) {
        var found = new LinkedHashSet<Tag>();
        for (var name : names) {
            found.add(tags.findByUserIdAndName(owner.getId(), name).orElseGet(() -> {
                var tag = new Tag();
                tag.setUser(owner);
                tag.setName(name);
                return tags.saveAndFlush(tag);
            }));
        }
        return found;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void removeUnused(long userId) {
        tags.deleteUnused(userId);
    }
}
