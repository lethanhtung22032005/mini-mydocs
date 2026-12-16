package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
class DocumentListApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;

    record Account(long id, String bearer) {}

    private Account account() throws Exception {
        var email = "l" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        var token = json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
        return new Account(users.findByEmail(email).orElseThrow().getId(), "Bearer " + token);
    }

    private long category(Account a, String name) throws Exception {
        var response = mvc.perform(post("/api/categories").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name, "color", "#112233")))).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    /** Tải lên một PDF giả có `size` byte; tên file = title + ".pdf". */
    private long upload(Account a, String title, int size, Long categoryId) throws Exception {
        var content = new byte[size];
        Arrays.fill(content, (byte) ' ');
        var head = ("%PDF-1.4 " + UUID.randomUUID()).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(head, 0, content, 0, head.length);
        var request = multipart("/api/documents").file(new MockMultipartFile("file", title + ".pdf", "application/pdf", content));
        if (categoryId != null) {
            request.param("categoryId", String.valueOf(categoryId));
        }
        var response = mvc.perform(request.header("Authorization", a.bearer())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private void setStatus(long id, DocumentStatus status) {
        var d = documents.findById(id).orElseThrow();
        d.setStatus(status);
        documents.saveAndFlush(d);
    }

    private MockHttpServletResponse list(Account a, String... params) throws Exception {
        var request = get("/api/documents").header("Authorization", a.bearer());
        for (var i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private List<String> titles(MockHttpServletResponse response) throws Exception {
        var titles = new ArrayList<String>();
        body(response).path("items").forEach(n -> titles.add(n.path("title").asText()));
        return titles;
    }

    private void assertBadRequest(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(body(response).path("code").asText()).isIn("VALIDATION_ERROR", "BAD_REQUEST");
    }

    @Test
    void chuaDangNhapTra401() throws Exception {
        assertThat(mvc.perform(get("/api/documents")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void macDinhMoiNhatTruocVaMuoiHaiMucMotTrang() throws Exception {
        var a = account();
        for (var i = 1; i <= 14; i++) {
            upload(a, "Tài liệu " + String.format("%02d", i), 100, null);
        }

        var response = list(a);

        assertThat(response.getStatus()).isEqualTo(200);
        var result = body(response);
        assertThat(result.path("page").asInt()).isZero();
        assertThat(result.path("size").asInt()).isEqualTo(12);
        assertThat(result.path("totalItems").asInt()).isEqualTo(14);
        assertThat(result.path("totalPages").asInt()).isEqualTo(2);
        assertThat(titles(response)).hasSize(12).first().isEqualTo("Tài liệu 14");
        assertThat(titles(list(a, "page", "1"))).containsExactly("Tài liệu 02", "Tài liệu 01");
    }

    @Test
    void trangVuotQuaTraDanhSachRongVan200() throws Exception {
        var a = account();
        upload(a, "Một", 100, null);

        var response = list(a, "page", "5");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("items")).isEmpty();
        assertThat(body(response).path("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void khongCoTaiLieuTraRong() throws Exception {
        var response = list(account());

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("items")).isEmpty();
        assertThat(body(response).path("totalItems").asInt()).isZero();
        assertThat(body(response).path("totalPages").asInt()).isZero();
    }

    @Test
    void sapXepTheoBaTruongHaiChieu() throws Exception {
        var a = account();
        upload(a, "Bbb", 300, null);
        upload(a, "Aaa", 500, null);
        upload(a, "Ccc", 100, null);

        assertThat(titles(list(a, "sort", "title,asc"))).containsExactly("Aaa", "Bbb", "Ccc");
        assertThat(titles(list(a, "sort", "title,desc"))).containsExactly("Ccc", "Bbb", "Aaa");
        assertThat(titles(list(a, "sort", "sizeBytes,asc"))).containsExactly("Ccc", "Bbb", "Aaa");
        assertThat(titles(list(a, "sort", "sizeBytes,desc"))).containsExactly("Aaa", "Bbb", "Ccc");
        assertThat(titles(list(a, "sort", "createdAt,asc"))).containsExactly("Bbb", "Aaa", "Ccc");
        assertThat(titles(list(a, "sort", "createdAt"))).containsExactly("Bbb", "Aaa", "Ccc");
    }

    @Test
    void sapXepKhongHopLeTra400() throws Exception {
        var a = account();
        for (var sort : new String[] {"storagePath,asc", "password", "title,sideways", "title,asc,desc", "", ",asc",
                "title;drop", "user.email"}) {
            assertBadRequest(list(a, "sort", sort));
        }
    }

    @Test
    void phanTrangKhongHopLeTra400() throws Exception {
        var a = account();
        for (var p : new String[][] {{"page", "-1"}, {"page", "abc"}, {"size", "0"}, {"size", "101"},
                {"size", "-5"}, {"size", "x"}}) {
            assertBadRequest(list(a, p));
        }
        assertThat(list(a, "size", "100").getStatus()).isEqualTo(200);
    }

    @Test
    void timTheoTieuDeVaTenGocKhongPhanBietHoaThuong() throws Exception {
        var a = account();
        upload(a, "Báo cáo tài chính", 100, null);
        upload(a, "Hợp đồng thuê nhà", 100, null);

        assertThat(titles(list(a, "q", "TÀI CHÍNH"))).containsExactly("Báo cáo tài chính");
        assertThat(titles(list(a, "q", "  hợp đồng  "))).containsExactly("Hợp đồng thuê nhà");
        assertThat(titles(list(a, "q", ".pdf"))).hasSize(2);
        assertThat(titles(list(a, "q", "không có"))).isEmpty();
        assertThat(titles(list(a, "q", "   "))).hasSize(2);
        assertThat(titles(list(a, "q", ""))).hasSize(2);
    }

    @Test
    void kyTuDacBietCuaLikeDuocEscape() throws Exception {
        var a = account();
        upload(a, "Giảm 50% phí", 100, null);
        upload(a, "Giảm 50 phí", 100, null);
        upload(a, "file_a", 100, null);
        upload(a, "fileXa", 100, null);
        upload(a, "slash", 100, null);

        assertThat(titles(list(a, "q", "50%"))).containsExactly("Giảm 50% phí");
        assertThat(titles(list(a, "q", "%"))).containsExactly("Giảm 50% phí");
        assertThat(titles(list(a, "q", "file_a"))).containsExactly("file_a");
        assertThat(titles(list(a, "q", "_"))).containsExactly("file_a");
        // Dấu \ không phải ký tự đại diện của LIKE và tên file không chứa nó: không khớp tài liệu nào
        assertThat(titles(list(a, "q", "\\"))).isEmpty();
    }

    @Test
    void tuKhoaQuaDaiTra400() throws Exception {
        assertBadRequest(list(account(), "q", "x".repeat(101)));
    }

    @Test
    void locTheoDanhMucVaChuaPhanLoai() throws Exception {
        var a = account();
        var hoc = category(a, "Học");
        var viec = category(a, "Việc");
        upload(a, "H1", 100, hoc);
        upload(a, "H2", 100, hoc);
        upload(a, "V1", 100, viec);
        upload(a, "N1", 100, null);

        var response = list(a, "categoryId", String.valueOf(hoc));
        assertThat(titles(response)).containsExactly("H2", "H1");
        assertThat(body(response).path("items").get(0).path("category").path("name").asText()).isEqualTo("Học");
        assertThat(titles(list(a, "categoryId", "none"))).containsExactly("N1");
        assertThat(body(list(a, "categoryId", "none")).path("items").get(0).path("category").isNull()).isTrue();
    }

    @Test
    void danhMucCuaNguoiKhacHoacKhongCoTraRongKhongLoId() throws Exception {
        var a = account();
        var b = account();
        var ofB = category(b, "Của B");
        upload(b, "B1", 100, ofB);
        upload(a, "A1", 100, null);

        var response = list(a, "categoryId", String.valueOf(ofB));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).path("items")).isEmpty();
        assertThat(list(a, "categoryId", "999999999").getStatus()).isEqualTo(200);
    }

    @Test
    void danhMucSaiDinhDangTra400() throws Exception {
        var a = account();
        for (var v : new String[] {"abc", "-1", "1.5", "None", "", "1,2", "99999999999999999999"}) {
            assertBadRequest(list(a, "categoryId", v));
        }
    }

    @Test
    void locTheoTrangThai() throws Exception {
        var a = account();
        var ready = upload(a, "Sẵn sàng", 100, null);
        var failed = upload(a, "Lỗi", 100, null);
        upload(a, "Mới", 100, null);
        setStatus(ready, DocumentStatus.READY);
        setStatus(failed, DocumentStatus.FAILED);

        assertThat(titles(list(a, "status", "READY"))).containsExactly("Sẵn sàng");
        assertThat(titles(list(a, "status", "FAILED"))).containsExactly("Lỗi");
        assertThat(titles(list(a, "status", "UPLOADED"))).containsExactly("Mới");
        assertThat(titles(list(a, "status", "PROCESSING"))).isEmpty();
    }

    @Test
    void trangThaiLaTraLoi400() throws Exception {
        var a = account();
        for (var v : new String[] {"ready", "DONE", "", "1"}) {
            assertBadRequest(list(a, "status", v));
        }
    }

    @Test
    void ketHopNhieuBoLocVaTotalItemsTheoBoLoc() throws Exception {
        var a = account();
        var hoc = category(a, "Học");
        var d1 = upload(a, "Giải tích 1", 100, hoc);
        upload(a, "Giải tích 2", 100, hoc);
        upload(a, "Giải tích 3", 100, null);
        upload(a, "Vật lý", 100, hoc);
        setStatus(d1, DocumentStatus.READY);

        var response = list(a, "q", "giải tích", "categoryId", String.valueOf(hoc), "size", "1");
        assertThat(body(response).path("totalItems").asInt()).isEqualTo(2);
        assertThat(body(response).path("totalPages").asInt()).isEqualTo(2);
        assertThat(titles(response)).containsExactly("Giải tích 2");
        assertThat(titles(list(a, "q", "giải tích", "categoryId", String.valueOf(hoc), "status", "READY")))
                .containsExactly("Giải tích 1");
    }

    @Test
    void khongLanTaiLieuCuaNguoiKhacVaKhongLoNoiBo() throws Exception {
        var a = account();
        var b = account();
        upload(a, "Của A", 100, null);
        upload(b, "Của B", 100, null);

        var response = list(a);

        assertThat(titles(response)).containsExactly("Của A");
        assertThat(body(response).path("totalItems").asInt()).isEqualTo(1);
        var item = body(response).path("items").get(0);
        assertThat(item.has("storagePath")).isFalse();
        assertThat(item.has("checksumSha256")).isFalse();
        assertThat(list(a, "q", "Của B").getContentAsString(StandardCharsets.UTF_8)).doesNotContain("Của B");
    }

    @Test
    void thamSoLapLayGiaTriDauKhongLoi500() throws Exception {
        var a = account();
        upload(a, "Một", 100, null);

        var response = mvc.perform(get("/api/documents?size=5&size=7").header("Authorization", a.bearer()))
                .andReturn().getResponse();

        assertThat(response.getStatus()).isLessThan(500);
    }
}
