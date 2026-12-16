package com.minimydocs.processing;

import static com.minimydocs.processing.WordFiles.docx;
import static com.minimydocs.processing.WordFiles.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Tải lên, xử lý, xem, tải về và xóa file Word; LibreOffice được thay bằng bản giả trả về PDF. */
@SpringBootTest(properties = {"app.processing.auto-start=true", "app.ai.api-key=khoa-gia"})
@AutoConfigureMockMvc
class WordDocumentApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean EmbeddingModel embeddingModel;
    @MockitoBean OfficeConverter converter;
    @Value("${app.storage.dir}") String storageDir;

    String bearer;

    @BeforeEach
    void chuanBi() throws Exception {
        doAnswer(call -> ((List<?>) call.getArgument(0)).stream().map(t -> new float[] {0.5f, -1f}).toList())
                .when(embeddingModel).embed(anyList());
        doAnswer(call -> Files.write(Files.createTempFile("gia-", ".pdf"), pdf("Ngan thoi")))
                .when(converter).toPdf(any(), any());
        var email = "w" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        var user = json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(user));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(user))
                .andReturn().getResponse();
        bearer = "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText();
    }

    private static byte[] pdf(String text) throws Exception {
        try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
            var page = new PDPage();
            document.addPage(page);
            try (var content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                content.newLineAtOffset(20, 700);
                content.showText(text);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private MockHttpServletResponse upload(String name, byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", name, "application/octet-stream", bytes))
                .param("allowDuplicate", "true").header("Authorization", bearer)).andReturn().getResponse();
    }

    private MockHttpServletResponse file(long id, boolean download) throws Exception {
        return mvc.perform(get("/api/documents/" + id + "/file?download=" + download)
                .header("Authorization", bearer)).andReturn().getResponse();
    }

    private long uploaded(String name, byte[] bytes) throws Exception {
        var response = upload(name, bytes);
        assertThat(response.getStatus()).isEqualTo(201);
        return json.readTree(response.getContentAsByteArray()).path("id").asLong();
    }

    private String awaitDone(long id) throws Exception {
        for (int i = 0; i < 200; i++) {
            var status = jdbc.queryForObject("select status from documents where id = ?", String.class, id);
            if (status.equals("READY") || status.equals("FAILED")) return status;
            Thread.sleep(50);
        }
        throw new AssertionError("xử lý không xong");
    }

    private Path stored(long id) {
        return Path.of(storageDir).resolve(
                jdbc.queryForObject("select storage_path from documents where id = ?", String.class, id));
    }

    @Test
    void docxDuocDoiSangPdfDeXemNhungTaiVeVanLaFileGoc() throws Exception {
        var original = docx(paragraph("Ngan thoi"));

        long id = uploaded("Hợp đồng.docx", original);

        assertThat(awaitDone(id)).isEqualTo("READY"); // Word ngắn vẫn nhận, không bị coi là bản scan
        var document = jdbc.queryForMap("select title, original_name, page_count from documents where id = ?", id);
        assertThat(document).containsEntry("title", "Hợp đồng").containsEntry("original_name", "Hợp đồng.docx")
                .containsEntry("page_count", 1);
        var view = file(id, false);
        assertThat(view.getContentType()).isEqualTo("application/pdf");
        assertThat(view.getContentAsString()).startsWith("%PDF");
        var download = file(id, true);
        assertThat(download.getContentType())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(download.getContentAsByteArray()).isEqualTo(original);
        assertThat(download.getHeader("Content-Disposition")).contains("docx");
    }

    @Test
    void docCuCungNhanVaXoaThiMatCaHaiFile() throws Exception {
        long id = uploaded("cu.DOC", WordFiles.ole());
        assertThat(awaitDone(id)).isEqualTo("READY");
        var path = stored(id);
        var view = path.resolveSibling(path.getFileName() + ".pdf");
        assertThat(path).exists();
        assertThat(view).exists();
        assertThat(file(id, true).getContentType()).isEqualTo("application/msword");

        mvc.perform(delete("/api/documents/" + id).header("Authorization", bearer));

        assertThat(path).doesNotExist();
        assertThat(view).doesNotExist();
    }

    @Test
    void doiKhongDuocThiBaoLoiVaVanTaiVeDuocFileGoc() throws Exception {
        doThrow(new PdfProcessingException(PdfFailure.CONVERTER_UNAVAILABLE)).when(converter).toPdf(any(), any());

        long id = uploaded("a.docx", docx(paragraph("x")));

        assertThat(awaitDone(id)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("select error_code from documents where id = ?", String.class, id))
                .isEqualTo("CONVERTER_UNAVAILABLE");
        assertThat(file(id, false).getStatus()).isEqualTo(404);
        assertThat(file(id, true).getStatus()).isEqualTo(200);
    }

    @Test
    void wordKhongCoChuThiBaoRongChuKhongBaoScan() throws Exception {
        doAnswer(call -> Files.write(Files.createTempFile("gia-", ".pdf"), pdf("")))
                .when(converter).toPdf(any(), any());

        long id = uploaded("trong.docx", docx(""));

        assertThat(awaitDone(id)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("select error_code from documents where id = ?", String.class, id))
                .isEqualTo("EMPTY_DOCUMENT");
    }

    @Test
    void fileDoiDuoiBiTuChoi() throws Exception {
        for (var bad : List.of(
                upload("a.docx", pdf("x")),
                upload("a.docx", WordFiles.zip(Map.of("xl/workbook.xml", "<x/>"))),
                upload("a.doc", docx(paragraph("x"))),
                upload("a.pdf", docx(paragraph("x"))),
                upload("a.xlsx", WordFiles.ole()))) {
            assertThat(bad.getStatus()).isEqualTo(400);
            assertThat(json.readTree(bad.getContentAsByteArray()).path("code").asText())
                    .isEqualTo("INVALID_FILE_TYPE");
        }
    }
}
