package com.minimydocs.chat;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageCitationRepository extends JpaRepository<MessageCitation, Long> {
    List<MessageCitation> findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(Collection<Long> messageIds, Long userId);
}
