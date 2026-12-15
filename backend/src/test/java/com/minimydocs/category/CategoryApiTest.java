package com.minimydocs.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.document.DocumentRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CategoryApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "c" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private MockHttpServletResponse create(Account a, String name, String color) throws Exception {
        return mvc.perform(post("/api/categories").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name, "color", color)))).andReturn().getResponse();
    }

    private MockHttpServletResponse update(Account a, long id, Object body) throws Exception {
        return mvc.perform(put("/api/categories/" + id).header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andReturn()
                .getResponse();
    }

    private MockHttpServletResponse remove(Account a, long id) throws Exception {
        return mvc.perform(delete("/api/categories/" + id).header("Authorization", a.bearer())).andReturn()
                .getResponse();
    }

    private JsonNode list(Account a) throws Exception {
        return body(mvc.perform(get("/api/categories").header("Authorization", a.bearer())).andReturn().getResponse());
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private long createdId(Account a, String name) throws Exception {
        return body(create(a, name, "#4F46E5")).path("id").asLong();
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).path("code").asText()).isEqualTo(code);
    }

    private long uploadInto(Account a, Long categoryId, String seed) throws Exception {
        var content = ("%PDF-1.4 " + seed + UUID.randomUUID()).getBytes(StandardCharsets.US_ASCII);
        var request = multipart("/api/documents").file(new MockMultipartFile("file", seed + ".pdf", "application/pdf", content));
        if (categoryId != null) {
            request.param("categoryId", String.valueOf(categoryId));
        }
        var response = mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return body(response).path("id").asLong();
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/categories")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"color\":\"#112233\"}")).andReturn().getResponse().getStatus())
                .isEqualTo(401);
    }

    @Test
    void taoThanhCongTra201VaMauVietHoa() throws Exception {
        var a = account();
        var response = create(a, "  Công việc  ", "#4f46e5");

        assertThat(response.getStatus()).isEqualTo(201);
        var created = body(response);
        assertThat(created.path("id").asLong()).isPositive();
        assertThat(created.path("name").asText()).isEqualTo("Công việc");
        assertThat(created.path("color").asText()).isEqualTo("#4F46E5");
        assertThat(created.path("documentCount").asInt()).isZero();
    }

    @Test
    void tenRongQuaDaiHoacMauSaiTra400() throws Exception {
        var a = account();
        for (var name : new String[] {"", "   ", "x".repeat(51)}) {
            assertError(create(a, name, "#112233"), 400, "VALIDATION_ERROR");
        }
        for (var color : new String[] {"", "112233", "#123", "#GGGGGG", "#1122334", "red"}) {
            assertError(create(a, "Hợp lệ", color), 400, "VALIDATION_ERROR");
        }
        assertThat(list(a).path("items")).isEmpty();
    }

    @Test
    void thieuTruongTra400() throws Exception {
        var a = account();
        var response = mvc.perform(post("/api/categories").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();

        assertError(response, 400, "VALIDATION_ERROR");
    }

    @Test
    void trungTenKhongPhanBietHoaThuongTra409() throws Exception {
        var a = account();
        create(a, "Học tập", "#112233");

        assertError(create(a, "học TẬP", "#445566"), 409, "CATEGORY_NAME_EXISTS");
        assertThat(list(a).path("items")).hasSize(1);
    }

    @Test
    void haiNguoiDungDuocDungChungTen() throws Exception {
        var a = account();
        var b = account();
        create(a, "Chung", "#112233");

        assertThat(create(b, "Chung", "#112233").getStatus()).isEqualTo(201);
    }

    @Test
    void chiTaoToiDa50DanhMuc() throws Exception {
        var a = account();
        for (var i = 0; i < 50; i++) {
            assertThat(create(a, "Mục " + i, "#112233").getStatus()).isEqualTo(201);
        }

        assertError(create(a, "Mục 51", "#112233"), 422, "CATEGORY_LIMIT_REACHED");
        assertThat(list(a).path("items")).hasSize(50);
    }

    @Test
    void taoSongSongKhongVuot50HayTrungTen() throws Exception {
        var a = account();
        for (var i = 0; i < 48; i++) {
            create(a, "Mục " + i, "#112233");
        }
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(6);
        try {
            var tasks = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (var i = 0; i < 6; i++) {
                var name = "Song song " + i;
                Callable<Integer> task = () -> {
                    start.await();
                    return create(a, name, "#112233").getStatus();
                };
                tasks.add(pool.submit(task));
            }
            start.countDown();
            var created = 0;
            for (var task : tasks) {
                if (task.get() == 201) {
                    created++;
                }
            }
            assertThat(created).isEqualTo(2);
        } finally {
            pool.shutdownNow();
        }
        assertThat(list(a).path("items")).hasSize(50);
    }

    @Test
    void taoSongSongCungTenChiMotCaiThanhCong() throws Exception {
        var a = account();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(6);
        try {
            var tasks = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (var i = 0; i < 6; i++) {
                Callable<Integer> task = () -> {
                    start.await();
                    return create(a, "Trùng", "#112233").getStatus();
                };
                tasks.add(pool.submit(task));
            }
            start.countDown();
            var created = 0;
            for (var task : tasks) {
                var status = task.get();
                assertThat(status).isIn(201, 409);
                if (status == 201) {
                    created++;
                }
            }
            assertThat(created).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void danhSachSapTheoTenVaDemTaiLieu() throws Exception {
        var a = account();
        var hoc = createdId(a, "Học tập");
        var viec = createdId(a, "Công việc");
        createdId(a, "Trống");
        uploadInto(a, hoc, "h1");
        uploadInto(a, hoc, "h2");
        uploadInto(a, viec, "v1");
        uploadInto(a, null, "n1");
        uploadInto(a, null, "n2");
        uploadInto(a, null, "n3");

        var result = list(a);

        var items = result.path("items");
        assertThat(items).hasSize(3);
        assertThat(items.get(0).path("name").asText()).isEqualTo("Công việc");
        assertThat(items.get(0).path("documentCount").asInt()).isEqualTo(1);
        assertThat(items.get(1).path("name").asText()).isEqualTo("Học tập");
        assertThat(items.get(1).path("documentCount").asInt()).isEqualTo(2);
        assertThat(items.get(2).path("name").asText()).isEqualTo("Trống");
        assertThat(items.get(2).path("documentCount").asInt()).isZero();
        assertThat(result.path("uncategorizedCount").asInt()).isEqualTo(3);
    }

    @Test
    void danhSachKhongLanDuLieuNguoiKhac() throws Exception {
        var a = account();
        var b = account();
        var ofA = createdId(a, "Của A");
        uploadInto(a, ofA, "a1");
        uploadInto(a, null, "a2");

        var result = list(b);

        assertThat(result.path("items")).isEmpty();
        assertThat(result.path("uncategorizedCount").asInt()).isZero();
    }

    @Test
    void suaTenVaMau() throws Exception {
        var a = account();
        var id = createdId(a, "Cũ");

        var response = update(a, id, Map.of("name", " Mới ", "color", "#aabbcc"));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("name").asText()).isEqualTo("Mới");
        assertThat(body(response).path("color").asText()).isEqualTo("#AABBCC");
        assertThat(list(a).path("items").get(0).path("name").asText()).isEqualTo("Mới");
    }

    @Test
    void suaGiuNguyenTenCuHoacDoiHoaThuongKhongBaoTrung() throws Exception {
        var a = account();
        var id = createdId(a, "Giữ tên");

        assertThat(update(a, id, Map.of("name", "Giữ tên", "color", "#000000")).getStatus()).isEqualTo(200);
        assertThat(update(a, id, Map.of("name", "GIỮ TÊN", "color", "#000000")).getStatus()).isEqualTo(200);
    }

    @Test
    void suaSangTenCuaDanhMucKhacTra409() throws Exception {
        var a = account();
        createdId(a, "Một");
        var hai = createdId(a, "Hai");

        assertError(update(a, hai, Map.of("name", "một", "color", "#000000")), 409, "CATEGORY_NAME_EXISTS");
        assertThat(list(a).path("items").get(0).path("name").asText()).isEqualTo("Hai");
    }

    @Test
    void suaVoiDuLieuSaiTra400() throws Exception {
        var a = account();
        var id = createdId(a, "Sửa");

        assertError(update(a, id, Map.of("name", "", "color", "#000000")), 400, "VALIDATION_ERROR");
        assertError(update(a, id, Map.of("name", "Ok", "color", "xanh")), 400, "VALIDATION_ERROR");
    }

    @Test
    void xoaDanhMucDuaTaiLieuVeChuaPhanLoai() throws Exception {
        var a = account();
        var id = createdId(a, "Sắp xóa");
        var doc = uploadInto(a, id, "d1");

        assertThat(remove(a, id).getStatus()).isEqualTo(204);

        assertThat(list(a).path("items")).isEmpty();
        assertThat(list(a).path("uncategorizedCount").asInt()).isEqualTo(1);
        assertThat(documents.findByIdAndUserId(doc, a.id()).orElseThrow().getCategory()).isNull();
        assertError(remove(a, id), 404, "NOT_FOUND");
    }

    @Test
    void nguoiKhacSuaHoacXoaTra404VaKhongDoiGi() throws Exception {
        var a = account();
        var b = account();
        var id = createdId(a, "Của A");

        assertError(update(b, id, Map.of("name", "Chiếm", "color", "#000000")), 404, "NOT_FOUND");
        assertError(remove(b, id), 404, "NOT_FOUND");

        var items = list(a).path("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).path("name").asText()).isEqualTo("Của A");
    }

    @Test
    void idKhongTonTaiTra404() throws Exception {
        var a = account();

        assertError(update(a, 999_999_999L, Map.of("name", "X", "color", "#000000")), 404, "NOT_FOUND");
        assertError(remove(a, 999_999_999L), 404, "NOT_FOUND");
    }
}
