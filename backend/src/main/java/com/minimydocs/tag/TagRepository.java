package com.minimydocs.tag;

import com.minimydocs.tag.TagService.TagResponse;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TagRepository extends JpaRepository<Tag, Long> {
    /** So tên theo collation của cột: không phân biệt hoa thường, có phân biệt dấu. */
    Optional<Tag> findByUserIdAndName(Long userId, String name);

    @Query("select new com.minimydocs.tag.TagService$TagResponse(t.id, t.name, count(d.id)) "
            + "from Document d join d.tags t where d.user.id = :userId group by t.id, t.name order by t.name")
    List<TagResponse> findUsed(Long userId);

    @Modifying
    @Query(value = "delete t from tags t left join document_tags dt on dt.tag_id = t.id "
            + "where t.user_id = :userId and dt.tag_id is null", nativeQuery = true)
    void deleteUnused(Long userId);
}
