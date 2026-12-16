package com.minimydocs;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.minimydocs.ai.AiOperation;
import com.minimydocs.ai.AiStatus;
import com.minimydocs.ai.AiUsageLog;
import com.minimydocs.ai.AiUsageLogRepository;
import com.minimydocs.ai.KeyPoint;
import com.minimydocs.ai.Summary;
import com.minimydocs.ai.SummaryRepository;
import com.minimydocs.auth.LoginAttempt;
import com.minimydocs.auth.LoginAttemptRepository;
import com.minimydocs.auth.RefreshToken;
import com.minimydocs.auth.RefreshTokenRepository;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.category.Category;
import com.minimydocs.category.CategoryRepository;
import com.minimydocs.chat.ChatMessage;
import com.minimydocs.chat.ChatMessageRepository;
import com.minimydocs.chat.ChatSession;
import com.minimydocs.chat.ChatSessionRepository;
import com.minimydocs.chat.MessageCitation;
import com.minimydocs.chat.MessageCitationRepository;
import com.minimydocs.chat.MessageRole;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentChunk;
import com.minimydocs.document.DocumentChunkRepository;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class RepositoryTest extends MySqlTest {

    @Autowired EntityManager em;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired LoginAttemptRepository loginAttempts;
    @Autowired CategoryRepository categories;
    @Autowired DocumentRepository documents;
    @Autowired DocumentChunkRepository chunks;
    @Autowired SummaryRepository summaries;
    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageCitationRepository citations;
    @Autowired AiUsageLogRepository usageLogs;

    User chu;
    User nguoiKhac;
    Category toan;
    Document taiLieu;

    @BeforeEach
    void duLieuMau() {
        em.createNativeQuery("DELETE FROM users").executeUpdate();
        chu = taoUser("chu@example.com");
        nguoiKhac = taoUser("khac@example.com");

        toan = new Category();
        toan.setUser(chu);
        toan.setName("Toán");
        toan.setColor("#4F46E5");
        categories.save(toan);

        taiLieu = new Document();
        taiLieu.setUser(chu);
        taiLieu.setCategory(toan);
        taiLieu.setTitle("Giáo trình");
        taiLieu.setOriginalName("gt.pdf");
        taiLieu.setStoragePath("1/gt.pdf");
        taiLieu.setSizeBytes(100);
        taiLieu.setChecksumSha256("a".repeat(64));
        documents.save(taiLieu);
    }

    private User taoUser(String email) {
        User u = new User();
        u.setEmail(email);
        u.setFullName("Người dùng");
        u.setPasswordHash("x");
        return users.save(u);
    }

    private void docLaiTuDb() {
        em.flush();
        em.clear();
    }

    @Test
    void taiLieuCoGiaTriMacDinhVaThoiGianTao() {
        docLaiTuDb();
        Document d = documents.findById(taiLieu.getId()).orElseThrow();

        assertThat(d.getStatus()).isEqualTo(DocumentStatus.UPLOADED);
        assertThat(d.getCategory().getName()).isEqualTo("Toán");
        assertThat(d.getCreatedAt()).isCloseTo(Instant.now(), org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
        assertThat(d.getUpdatedAt()).isNotNull();
        assertThat(users.findByEmail("CHU@example.com")).get().extracting(User::getAiLanguage).isEqualTo("vi");
    }

    @Test
    void chiChuSoHuuTimThayTaiLieuVaDanhMuc() {
        assertThat(documents.findByIdAndUserId(taiLieu.getId(), chu.getId())).isPresent();
        assertThat(documents.findByIdAndUserId(taiLieu.getId(), nguoiKhac.getId())).isEmpty();
        assertThat(categories.findByIdAndUserId(toan.getId(), nguoiKhac.getId())).isEmpty();
        assertThat(categories.findByUserIdOrderByName(chu.getId())).hasSize(1);
        assertThat(categories.existsByUserIdAndName(chu.getId(), "toán")).isTrue();
        assertThat(documents.findFirstByUserIdAndChecksumSha256(nguoiKhac.getId(), "a".repeat(64))).isEmpty();
        assertThat(documents.tongDungLuong(chu.getId())).isEqualTo(100);
        assertThat(documents.tongDungLuong(nguoiKhac.getId())).isZero();
    }

    @Test
    void vectorVaJsonDocLaiDungNguyen() {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocument(taiLieu);
        chunk.setPageNumber(1);
        chunk.setChunkIndex(0);
        chunk.setContent("Nội dung trang một");
        chunk.setTokenCount(4);
        float[] vector = new float[768];
        vector[0] = 0.5f;
        vector[767] = -1.25f;
        chunk.setEmbedding(vector);
        chunk.setEmbeddingModel("gemini-embedding-001");
        chunks.save(chunk);

        Summary summary = new Summary();
        summary.setDocument(taiLieu);
        summary.setLanguage("vi");
        summary.setOverview("Tổng quan");
        summary.setKeyPoints(List.of(new KeyPoint("Ý chính", List.of(1, 2))));
        summary.setKeywords(List.of("đại số"));
        summary.setModel("m");
        summary.setPromptVersion("v1");
        summaries.save(summary);
        docLaiTuDb();

        assertThat(chunks.findByDocumentIdAndDocumentUserIdOrderByChunkIndex(taiLieu.getId(), chu.getId()))
                .singleElement()
                .satisfies(c -> assertThat(c.getEmbedding()).containsExactly(vector));
        Summary s = summaries.findByDocumentIdAndDocumentUserIdAndStyleAndPageFromAndPageTo(taiLieu.getId(), chu.getId(), com.minimydocs.ai.SummaryStyle.KEY_POINTS, 0, 0).orElseThrow();
        assertThat(s.getKeyPoints()).containsExactly(new KeyPoint("Ý chính", List.of(1, 2)));
        assertThat(s.getKeywords()).containsExactly("đại số");
        assertThat(summaries.findByDocumentIdAndDocumentUserIdAndStyleAndPageFromAndPageTo(taiLieu.getId(), nguoiKhac.getId(), com.minimydocs.ai.SummaryStyle.KEY_POINTS, 0, 0)).isEmpty();
    }

    @Test
    void phienChatTinNhanVaNguon() {
        ChatSession phien = new ChatSession();
        phien.setUser(chu);
        phien.setDocument(taiLieu);
        sessions.save(phien);

        ChatMessage tin = new ChatMessage();
        tin.setSession(phien);
        tin.setRole(MessageRole.ASSISTANT);
        tin.setContent("Trả lời [1]");
        messages.save(tin);

        MessageCitation nguon = new MessageCitation();
        nguon.setMessage(tin);
        nguon.setSourceNo(1);
        nguon.setDocument(taiLieu);
        nguon.setPageNumber(3);
        nguon.setExcerpt("đoạn trích");
        nguon.setScore(0.82);
        citations.save(nguon);
        docLaiTuDb();

        assertThat(sessions.findFirstByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(taiLieu.getId(), chu.getId())).isPresent();
        assertThat(sessions.findByIdAndUserId(phien.getId(), nguoiKhac.getId())).isEmpty();
        assertThat(messages.findBySessionIdAndSessionUserIdOrderByCreatedAtAscIdAsc(phien.getId(), chu.getId()))
                .singleElement()
                .satisfies(m -> assertThat(m.isNotFound()).isFalse());
        assertThat(citations.findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(List.of(tin.getId()), chu.getId()))
                .singleElement()
                .satisfies(c -> assertThat(c.getPageNumber()).isEqualTo(3));
    }

    @Test
    void tokenDangNhapSaiVaNhatKyAi() {
        RefreshToken token = new RefreshToken();
        token.setUser(chu);
        token.setTokenHash("b".repeat(64));
        token.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        refreshTokens.save(token);

        LoginAttempt lan = new LoginAttempt();
        lan.setEmail("ai-do@example.com");
        lan.setFailedCount(2);
        loginAttempts.save(lan);

        AiUsageLog log = new AiUsageLog();
        log.setUser(chu);
        log.setOperation(AiOperation.CHAT);
        log.setModel("m");
        log.setStatus(AiStatus.SUCCESS);
        usageLogs.save(log);
        docLaiTuDb();

        assertThat(refreshTokens.findByTokenHash("b".repeat(64))).isPresent();
        assertThat(loginAttempts.findById("AI-DO@example.com")).get()
                .extracting(LoginAttempt::getFailedCount).isEqualTo(2);
        Instant tuanTruoc = Instant.now().minus(7, ChronoUnit.DAYS);
        assertThat(usageLogs.countByUserIdAndOperationAndCreatedAtAfter(chu.getId(), AiOperation.CHAT, tuanTruoc))
                .isEqualTo(1);
    }
}
