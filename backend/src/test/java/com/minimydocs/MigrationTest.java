package com.minimydocs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Chạy migration trên MySQL trống và kiểm tra các ràng buộc xóa, trùng. */
@SpringBootTest
class MigrationTest extends MySqlTest {

    @Autowired
    JdbcTemplate db;

    @BeforeEach
    void duLieuMau() {
        db.update("DELETE FROM users");
        db.update("DELETE FROM login_attempts");
        db.update("INSERT INTO users(id, email, full_name, password_hash) VALUES (1, 'a@example.com', 'A', 'x')");
        db.update("INSERT INTO categories(id, user_id, name, color) VALUES (1, 1, 'Toán', '#4F46E5')");
        db.update("""
                INSERT INTO documents(id, user_id, category_id, title, original_name, storage_path,
                                      size_bytes, checksum_sha256)
                VALUES (1, 1, 1, 'T', 't.pdf', '1/t.pdf', 10, REPEAT('a', 64))""");
        db.update("""
                INSERT INTO document_chunks(document_id, page_number, chunk_index, content, token_count)
                VALUES (1, 1, 0, 'noi dung', 2)""");
        db.update("""
                INSERT INTO summaries(document_id, language, overview, key_points, keywords, model, prompt_version)
                VALUES (1, 'vi', 'o', '[]', '[]', 'm', 'v1')""");
        db.update("INSERT INTO chat_sessions(id, user_id, document_id) VALUES (1, 1, 1)");
        db.update("INSERT INTO chat_messages(id, session_id, role, content) VALUES (1, 1, 'ASSISTANT', 'c')");
        db.update("""
                INSERT INTO message_citations(message_id, source_no, document_id, page_number, excerpt, score)
                VALUES (1, 1, 1, 1, 'e', 0.8)""");
        db.update("""
                INSERT INTO ai_usage_logs(user_id, document_id, operation, model, status)
                VALUES (1, 1, 'CHAT', 'm', 'SUCCESS')""");
    }

    /** Nâng cấp máy đang chạy: dữ liệu có sẵn từ V7 phải còn nguyên sau V8. */
    @Test
    void v8ChayTrenCsdlDaCoDuLieu() {
        var url = MYSQL.getJdbcUrl().replace("/" + MYSQL.getDatabaseName(), "/nang_cap");
        var source = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?") + "createDatabaseIfNotExist=true",
                "root", MYSQL.getPassword());
        Flyway.configure().dataSource(source).target("7").load().migrate();
        var old = new JdbcTemplate(source);
        old.update("INSERT INTO users(id, email, full_name, password_hash) VALUES (1, 'a@example.com', 'A', 'x')");
        old.update("""
                INSERT INTO documents(id, user_id, title, original_name, storage_path, size_bytes, checksum_sha256)
                VALUES (1, 1, 'Cũ', 't.pdf', '1/t.pdf', 10, REPEAT('a', 64))""");

        Flyway.configure().dataSource(source).load().migrate();

        assertThat(old.queryForMap("SELECT title, favorite FROM documents")).containsEntry("title", "Cũ")
                .containsEntry("favorite", false);
        old.update("INSERT INTO tags(id, user_id, name) VALUES (1, 1, 'Java')");
        old.update("INSERT INTO document_tags(document_id, tag_id) VALUES (1, 1)");
    }

    private int dem(String bang) {
        return db.queryForObject("SELECT COUNT(*) FROM " + bang, Integer.class);
    }

    @Test
    void giaTriMacDinh() {
        assertThat(db.queryForObject("SELECT ai_language FROM users WHERE id = 1", String.class)).isEqualTo("vi");
        assertThat(db.queryForObject("SELECT status FROM documents WHERE id = 1", String.class)).isEqualTo("UPLOADED");
    }

    @Test
    void xoaTaiLieuXoaDuLieuLienQuanNhungGiuNhatKyAi() {
        db.update("DELETE FROM documents WHERE id = 1");

        for (String bang : new String[] {
                "document_chunks", "summaries", "chat_sessions", "chat_messages", "message_citations" }) {
            assertThat(dem(bang)).as(bang).isZero();
        }
        assertThat(dem("ai_usage_logs")).isOne();
        assertThat(db.queryForObject("SELECT document_id FROM ai_usage_logs", Long.class)).isNull();
    }

    @Test
    void xoaDanhMucKhongXoaTaiLieu() {
        db.update("DELETE FROM categories WHERE id = 1");

        assertThat(dem("documents")).isOne();
        assertThat(db.queryForObject("SELECT category_id FROM documents WHERE id = 1", Long.class)).isNull();
    }

    @Test
    void trungTenKhongPhanBietHoaThuongNhungPhanBietDau() {
        String them = "INSERT INTO categories(user_id, name, color) VALUES (1, ?, '#4F46E5')";
        assertThatThrownBy(() -> db.update(them, "toán")).isInstanceOf(DuplicateKeyException.class);
        db.update(them, "Toan");

        assertThatThrownBy(() -> db.update(
                "INSERT INTO users(email, full_name, password_hash) VALUES ('A@Example.com', 'B', 'x')"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void xoaNguoiDungXoaHet() {
        db.update("DELETE FROM users WHERE id = 1");

        for (String bang : new String[] {
                "categories", "documents", "document_chunks", "chat_sessions", "ai_usage_logs" }) {
            assertThat(dem(bang)).as(bang).isZero();
        }
    }
}
