package com.minimydocs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@Import(ErrorHandlingTest.ThuController.class)
@ExtendWith(OutputCaptureExtension.class)
class ErrorHandlingTest extends MySqlTest {

    record ThuRequest(@NotBlank String name, @Size(min = 8) String password) {}

    /** Controller chỉ dùng trong test để ép ra từng loại lỗi. */
    @RestController
    static class ThuController {
        @PostMapping("/api/thu")
        void tao(@Valid @RequestBody ThuRequest request) {}

        @GetMapping("/api/thu")
        void xem(@RequestParam @Min(1) int page) {}

        @GetMapping("/api/thu/khong-thay")
        void khongThay() {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }

        @GetMapping("/api/thu/nghiep-vu")
        void nghiepVu() {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE, Map.of("maxBytes", 20971520));
        }

        @GetMapping("/api/thu/cam")
        void cam() {
            throw new AccessDeniedException("không đủ quyền");
        }

        @GetMapping("/api/thu/hong")
        void hong() {
            throw new IllegalStateException("noi-dung-bi-mat");
        }
    }

    @Autowired
    MockMvc mvc;

    private ResultActions goi(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user("1")));
    }

    private ResultActions loi(ResultActions result, int http, String code) throws Exception {
        return result.andExpect(status().is(http))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void duLieuSaiTra400KemTungTruongBangTiengViet() throws Exception {
        var body = "{\"name\":\" \",\"password\":\"123\"}";
        loi(goi(post("/api/thu").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US")), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details.name").value("Không được để trống"))
                .andExpect(jsonPath("$.details.password").value("Phải có ít nhất 8 ký tự"));
    }

    @Test
    void thamSoSaiRangBuocTra400() throws Exception {
        loi(goi(get("/api/thu?page=0")), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details.page").value("Phải lớn hơn hoặc bằng 1"));
    }

    @Test
    void yeuCauSaiCuPhapTra400() throws Exception {
        loi(goi(post("/api/thu").contentType(MediaType.APPLICATION_JSON).content("{")), 400, "BAD_REQUEST");
        loi(goi(get("/api/thu?page=abc")), 400, "BAD_REQUEST");
        loi(goi(get("/api/thu")), 400, "BAD_REQUEST");
    }

    @Test
    void loiHttpCuaSpringGiuDungMa() throws Exception {
        loi(goi(get("/api/khong-ton-tai")), 404, "NOT_FOUND");
        loi(goi(delete("/api/thu")), 405, "METHOD_NOT_ALLOWED");
        loi(goi(post("/api/thu").contentType(MediaType.TEXT_PLAIN).content("x")), 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void loiNghiepVuTraDungMaVaDetails() throws Exception {
        loi(goi(get("/api/thu/khong-thay")), 404, "NOT_FOUND");
        loi(goi(get("/api/thu/nghiep-vu")), 413, "FILE_TOO_LARGE")
                .andExpect(jsonPath("$.details.maxBytes").value(20971520));
    }

    @Test
    void khongDuQuyenTra403() throws Exception {
        loi(goi(get("/api/thu/cam")), 403, "FORBIDDEN");
    }

    @Test
    void chuaDangNhapTra401CungDinhDang() throws Exception {
        loi(mvc.perform(get("/api/thu/hong")), 401, "UNAUTHORIZED");
    }

    @Test
    void loiKhongLuongTruocKhongLoChiTiet(CapturedOutput log) throws Exception {
        var body = loi(goi(get("/api/thu/hong")), 500, "INTERNAL_ERROR")
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("noi-dung-bi-mat");
        assertThat(log).contains("IllegalStateException").doesNotContain("noi-dung-bi-mat");
    }

    @Test
    void swaggerKhaiBaoBearerAuth() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.info.title").value("Mini MyDocs API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").exists());
    }
}
