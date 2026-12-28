package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Tag và yêu thích (FR-DOC-07). */
@SpringBootTest
@AutoConfigureMockMvc
class TagApiTest extends MySqlTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;

    User user;
    long first;
    long second;

    @BeforeEach
    void duLieu() {
        user = user();
        first = document(user, "Một");
        second = document(user, "Hai");
    }

    private User user() {
        var u = new User();
        u.setEmail(UUID.randomUUID() + "@example.com");
        u.setFullName("A");
        u.setPasswordHash("x");
        return users.save(u);
    }

    private long document(User owner, String title) {
        var d = new Document();
        d.setUser(owner);
        d.setTitle(title);
        d.setOriginalName("t.pdf");
        d.setStoragePath("1/" + UUID.randomUUID() + ".pdf");
        d.setSizeBytes(1);
        d.setChecksumSha256("a".repeat(64));
        return documents.save(d).getId();
    }

    private MockHttpServletResponse send(User who, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(jwt().jwt(j -> j.subject(String.valueOf(who.getId()))))).andReturn()
                .getResponse();
    }

    private MockHttpServletResponse change(User who, long id, Object body) throws Exception {
        return send(who, patch("/api/documents/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body)));
    }

    private JsonNode tag(long id, String... names) throws Exception {
        var response = change(user, id, Map.of("tags", names));
        assertThat(response.getStatus()).isEqualTo(200);
        return json.readTree(response.getContentAsByteArray());
    }

    private JsonNode read(User who, String url) throws Exception {
        var response = send(who, get(url));
        assertThat(response.getStatus()).as(url).isEqualTo(200);
        return json.readTree(response.getContentAsByteArray());
    }

    private static List<String> names(JsonNode tags) {
        return tags.findValuesAsText("name");
    }

    private List<Long> listed(User who, String query) throws Exception {
        var ids = new ArrayList<Long>();
        read(who, "/api/documents?" + query).path("items").forEach(d -> ids.add(d.path("id").asLong()));
        return ids;
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/tags")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void ganBoTagVaDemSoTaiLieu() throws Exception {
        assertThat(names(tag(first, "  thi   cuối kỳ ", "Java").path("tags"))).containsExactly("Java", "thi cuối kỳ");
        tag(second, "java"); // trùng không phân biệt hoa thường: dùng lại tag cũ

        var tags = read(user, "/api/tags").path("items");
        assertThat(names(tags)).containsExactly("Java", "thi cuối kỳ");
        assertThat(tags.get(0).path("documentCount").asInt()).isEqualTo(2);

        // gửi lại danh sách là thay toàn bộ; tag không còn ai dùng thì biến mất
        assertThat(names(tag(first, "Java").path("tags"))).containsExactly("Java");
        assertThat(names(read(user, "/api/tags").path("items"))).containsExactly("Java");
        tag(first);
        tag(second);
        assertThat(read(user, "/api/tags").path("items")).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from tags where user_id = ?", Integer.class, user.getId()))
                .isZero();
    }

    @Test
    void trungNhauTrongMotLanGuiThiGopVaPhanBietDau() throws Exception {
        assertThat(names(tag(first, "Toán", "toán", "Toan").path("tags"))).containsExactlyInAnyOrder("Toán", "Toan");
    }

    @Test
    void locTheoTagKetHopBoLocKhac() throws Exception {
        long java = tag(first, "Java", "SQL").path("tags").get(0).path("id").asLong();
        tag(second, "SQL");

        assertThat(listed(user, "tagId=" + java)).containsExactly(first);
        assertThat(listed(user, "tagId=" + java + "&q=Hai")).isEmpty();
        assertThat(read(user, "/api/documents?size=1&tagId=" + java).path("totalItems").asInt()).isEqualTo(1);
        // lọc theo một tag vẫn trả đủ các tag khác của tài liệu
        assertThat(names(read(user, "/api/documents?tagId=" + java).path("items").get(0).path("tags")))
                .containsExactly("Java", "SQL");
        assertThat(listed(user(), "tagId=" + java)).isEmpty();
    }

    @Test
    void danhDauVaLocYeuThich() throws Exception {
        assertThat(read(user, "/api/documents/" + first).path("favorite").asBoolean(true)).isFalse();
        assertThat(change(user, first, Map.of("favorite", true)).getStatus()).isEqualTo(200);

        assertThat(read(user, "/api/documents/" + first).path("favorite").asBoolean()).isTrue();
        assertThat(listed(user, "favorite=true")).containsExactly(first);
        assertThat(listed(user, "")).containsExactlyInAnyOrder(first, second);

        change(user, first, Map.of("favorite", false));
        assertThat(listed(user, "favorite=true")).isEmpty();
    }

    @Test
    void truongKhongGuiThiGiuNguyen() throws Exception {
        tag(first, "Java");
        change(user, first, Map.of("favorite", true));
        change(user, first, Map.of("title", "Tên mới"));

        var doc = read(user, "/api/documents/" + first);
        assertThat(names(doc.path("tags"))).containsExactly("Java");
        assertThat(doc.path("favorite").asBoolean()).isTrue();
        assertThat(doc.path("title").asText()).isEqualTo("Tên mới");
    }

    @Test
    void duLieuSaiTra400VaKhongDoiGi() throws Exception {
        tag(first, "Java");
        var eleven = IntStream.range(0, 11).mapToObj(i -> "t" + i).toList();
        for (var body : List.of(Map.of("tags", "Java"), Map.of("tags", List.of(1)), Map.of("tags", List.of(" \u200B")),
                Map.of("tags", List.of("x".repeat(31))), Map.of("tags", eleven), Map.of("favorite", "true"),
                Map.of("favorite", 1))) {
            assertThat(change(user, first, body).getStatus()).as(body.toString()).isEqualTo(400);
        }
        assertThat(change(user, first, json.readTree("{\"tags\":null}")).getStatus()).isEqualTo(400);
        assertThat(change(user, first, json.readTree("{\"favorite\":null}")).getStatus()).isEqualTo(400);
        for (var query : List.of("tagId=abc", "tagId=-1", "favorite=co", "tagId=1&tagId=2")) {
            assertThat(send(user, get("/api/documents?" + query)).getStatus()).as(query).isEqualTo(400);
        }
        assertThat(names(read(user, "/api/tags").path("items"))).containsExactly("Java");
        assertThat(change(user, first, Map.of("tags", eleven.subList(0, 10))).getStatus()).isEqualTo(200);
    }

    @Test
    void nguoiKhacKhongSuaVaKhongThayTagCuaMinh() throws Exception {
        tag(first, "Riêng tư");
        var other = user();
        long theirs = document(other, "Của họ");

        assertThat(change(other, first, Map.of("tags", List.of("x"))).getStatus()).isEqualTo(404);
        assertThat(change(other, first, Map.of("favorite", true)).getStatus()).isEqualTo(404);
        assertThat(read(other, "/api/tags").path("items")).isEmpty();

        // cùng tên nhưng là tag riêng của mỗi người
        assertThat(change(other, theirs, Map.of("tags", List.of("Riêng tư"))).getStatus()).isEqualTo(200);
        assertThat(read(user, "/api/tags").path("items").get(0).path("documentCount").asInt()).isEqualTo(1);
    }

    @Test
    void xoaTaiLieuThiTagKhongConAiDungCungMat() throws Exception {
        tag(first, "Java", "SQL");
        tag(second, "SQL");

        assertThat(send(user, delete("/api/documents/" + first)).getStatus()).isEqualTo(204);

        assertThat(names(read(user, "/api/tags").path("items"))).containsExactly("SQL");
    }

    @Test
    void ganCungTagMoiSongSongKhongLoi() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 5; round++) {
                var name = "t" + round;
                Callable<Integer> one = () -> change(user, first, Map.of("tags", List.of(name))).getStatus();
                Callable<Integer> two = () -> change(user, second, Map.of("tags", List.of(name))).getStatus();
                for (var result : pool.invokeAll(List.of(one, two))) assertThat(result.get()).isEqualTo(200);
                assertThat(read(user, "/api/tags").path("items")).hasSize(1);
            }
        }
    }

    @Test
    void goLaiTenKhacHoaThuongThiDoiTen() throws Exception {
        long id = tag(first, "java").path("tags").get(0).path("id").asLong();

        var changed = tag(first, "Java").path("tags").get(0);

        assertThat(changed.path("name").asText()).isEqualTo("Java");
        assertThat(changed.path("id").asLong()).isEqualTo(id);
        // tài liệu khác gõ kiểu khác chỉ là dùng lại tag, không đổi tên của tài liệu đang có
        assertThat(names(tag(second, "JAVA").path("tags"))).containsExactly("Java");
    }

    @Test
    void tenDangToHopVaDungSanLaMotTagLuuDangNfc() throws Exception {
        var nfc = "Tiếng Việt";
        var nfd = java.text.Normalizer.normalize(nfc, java.text.Normalizer.Form.NFD);

        assertThat(names(tag(first, nfd, nfc).path("tags"))).containsExactly(nfc);
        // 30 ký tự sau khi ghép dấu thì vẫn trong giới hạn
        var longest = "ế".repeat(30);
        assertThat(names(tag(first, java.text.Normalizer.normalize(longest, java.text.Normalizer.Form.NFD))
                .path("tags"))).containsExactly(longest);
    }

    @Test
    void tenCoDauPhayTra400() throws Exception {
        assertThat(change(user, first, Map.of("tags", List.of("a,b"))).getStatus()).isEqualTo(400);
    }

    @Test
    void ten30EmojiDuocNhanVaEmojiKhacNhauLaTagKhacNhau() throws Exception {
        assertThat(names(tag(first, "😀".repeat(30)).path("tags"))).containsExactly("😀".repeat(30));
        assertThat(change(user, first, Map.of("tags", List.of("😀".repeat(31)))).getStatus()).isEqualTo(400);
        assertThat(names(tag(first, "😀", "🎉").path("tags"))).containsExactlyInAnyOrder("😀", "🎉");
    }

    @Test
    void soCauLenhKhongTangTheoSoTaiLieu() throws Exception {
        var statistics = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        tag(first, "a", "b");
        tag(second, "b", "c");
        statistics.clear();
        listed(user, "size=100");
        long withTwo = statistics.getPrepareStatementCount();
        for (int i = 0; i < 6; i++) tag(document(user, "Thêm " + i), "a", "t" + i);

        statistics.clear();
        assertThat(listed(user, "size=100")).hasSize(8);

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(withTwo);
    }
}
