package com.minimydocs.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minimydocs.MySqlTest;
import com.minimydocs.ai.Summary;
import com.minimydocs.auth.User;
import com.minimydocs.category.Category;
import com.minimydocs.chat.ChatMessage;
import com.minimydocs.chat.ChatSession;
import com.minimydocs.chat.MessageCitation;
import com.minimydocs.chat.MessageCitationRepository;
import com.minimydocs.chat.MessageRole;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunk;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** NFR-SEC-03: tài nguyên của người khác và tài nguyên không tồn tại đều chỉ trả NOT_FOUND. */
@SpringBootTest
@Transactional
class OwnershipServiceTest extends MySqlTest {

    @Autowired EntityManager em;
    @Autowired OwnershipService ownership;
    @Autowired MessageCitationRepository citations;

    User chu;
    User nguoiKhac;
    Category danhMuc;
    Document taiLieu;
    ChatSession phien;
    ChatMessage tin;

    @BeforeEach
    void duLieuMau() {
        em.createNativeQuery("DELETE FROM users").executeUpdate();
        chu = luu(user("chu@example.com"));
        nguoiKhac = luu(user("khac@example.com"));

        danhMuc = new Category();
        danhMuc.setUser(chu);
        danhMuc.setName("Toán");
        danhMuc.setColor("#4F46E5");
        luu(danhMuc);

        taiLieu = new Document();
        taiLieu.setUser(chu);
        taiLieu.setTitle("Giáo trình");
        taiLieu.setOriginalName("gt.pdf");
        taiLieu.setStoragePath("1/gt.pdf");
        taiLieu.setSizeBytes(100);
        taiLieu.setChecksumSha256("a".repeat(64));
        luu(taiLieu);

        phien = new ChatSession();
        phien.setUser(chu);
        phien.setDocument(taiLieu);
        luu(phien);

        tin = new ChatMessage();
        tin.setSession(phien);
        tin.setRole(MessageRole.USER);
        tin.setContent("Câu hỏi");
        luu(tin);

        var nguon = new MessageCitation();
        nguon.setMessage(tin);
        nguon.setSourceNo(1);
        nguon.setDocument(taiLieu);
        nguon.setPageNumber(2);
        nguon.setExcerpt("đoạn trích");
        nguon.setScore(0.8);
        luu(nguon);

        var chunk = new DocumentChunk();
        chunk.setDocument(taiLieu);
        chunk.setPageNumber(1);
        chunk.setChunkIndex(0);
        chunk.setContent("nội dung");
        chunk.setTokenCount(2);
        luu(chunk);
        em.flush();
        em.clear();
    }

    private static User user(String email) {
        var u = new User();
        u.setEmail(email);
        u.setFullName("Người dùng");
        u.setPasswordHash("x");
        return u;
    }

    private <T> T luu(T entity) {
        em.persist(entity);
        return entity;
    }

    private static void assertNotFound(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void chuSoHuuLayDuocTungLoaiTaiNguyen() {
        assertThat(ownership.document(taiLieu.getId(), chu.getId()).getTitle()).isEqualTo("Giáo trình");
        assertThat(ownership.category(danhMuc.getId(), chu.getId()).getName()).isEqualTo("Toán");
        assertThat(ownership.chatSession(phien.getId(), chu.getId()).getId()).isEqualTo(phien.getId());
        assertThat(ownership.messages(phien.getId(), chu.getId())).extracting(ChatMessage::getContent)
                .containsExactly("Câu hỏi");
        assertThat(ownership.chunks(taiLieu.getId(), chu.getId())).hasSize(1);
        assertThat(ownership.summary(taiLieu.getId(), chu.getId())).isEmpty();
    }

    @Test
    void nguoiKhacNhanNotFoundOMoiLoaiTaiNguyen() {
        var khac = nguoiKhac.getId();

        assertNotFound(() -> ownership.document(taiLieu.getId(), khac));
        assertNotFound(() -> ownership.category(danhMuc.getId(), khac));
        assertNotFound(() -> ownership.chatSession(phien.getId(), khac));
        assertNotFound(() -> ownership.messages(phien.getId(), khac));
        assertNotFound(() -> ownership.chunks(taiLieu.getId(), khac));
        assertNotFound(() -> ownership.summary(taiLieu.getId(), khac));
    }

    @Test
    void idKhongTonTaiCungChiNhanNotFound() {
        var chuId = chu.getId();

        assertNotFound(() -> ownership.document(999_999L, chuId));
        assertNotFound(() -> ownership.category(999_999L, chuId));
        assertNotFound(() -> ownership.chatSession(999_999L, chuId));
        assertNotFound(() -> ownership.messages(999_999L, chuId));
        assertNotFound(() -> ownership.chunks(999_999L, chuId));
        assertNotFound(() -> ownership.summary(999_999L, chuId));
    }

    @Test
    void tomTatCuaTaiLieuCuaMinhNhungChuaTaoThiTraRong() {
        var summary = new Summary();
        summary.setDocument(em.getReference(Document.class, taiLieu.getId()));
        summary.setLanguage("vi");
        summary.setOverview("Tổng quan");
        summary.setKeyPoints(List.of());
        summary.setKeywords(List.of());
        summary.setModel("m");
        summary.setPromptVersion("v1");
        em.persist(summary);
        em.flush();
        em.clear();

        assertThat(ownership.summary(taiLieu.getId(), chu.getId())).get()
                .extracting(Summary::getOverview).isEqualTo("Tổng quan");
        assertNotFound(() -> ownership.summary(taiLieu.getId(), nguoiKhac.getId()));
    }

    @Test
    void nguonTrichDanCuaPhienNguoiKhacKhongTraVe() {
        assertThat(citations.findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(
                List.of(tin.getId()), chu.getId())).hasSize(1);
        assertThat(citations.findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(
                List.of(tin.getId()), nguoiKhac.getId())).isEmpty();
    }
}
