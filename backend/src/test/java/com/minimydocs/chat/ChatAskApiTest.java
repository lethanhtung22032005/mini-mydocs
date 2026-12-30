package com.minimydocs.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minimydocs.MySqlTest;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AnswerGenerator;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
// không in phản hồi: đang in header mà luồng SSE còn ghi thì ConcurrentModificationException
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class ChatAskApiTest extends MySqlTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RetrievalService retrieval;
    @MockitoBean AnswerGenerator generator;
    @Autowired ChatService chat;

    record Account(long id, String bearer) {}

    Account a;
    long documentId;
    long sessionId;

    @BeforeEach
    void chuanBi() throws Exception {
        a = account();
        var response = mvc.perform(multipart("/api/documents")
                .file(new MockMultipartFile("file", "Hợp đồng.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                .param("allowDuplicate", "true").header("Authorization", a.bearer())).andReturn().getResponse();
        documentId = json.readTree(response.getContentAsByteArray()).path("id").asLong();
        jdbc.update("update documents set status = 'READY' where id = ?", documentId);
        var open = mvc.perform(get("/api/documents/" + documentId + "/chat").header("Authorization", a.bearer()))
                .andReturn().getResponse();
        sessionId = json.readTree(open.getContentAsByteArray()).path("sessionId").asLong();
        when(retrieval.retrieve(a.id(), documentId, "Bao lâu?")).thenReturn(List.of(
                new Match(1L, documentId, 2, "Thời hạn 12 tháng", 0.9),
                new Match(2L, documentId, 5, "😀".repeat(400), 0.7)));
    }

    private Account account() throws Exception {
        var email = "q" + UUID.randomUUID().toString().substring(0, 12) + "@mail.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "fullName", "An", "password", "Matkhau123"))));
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "Matkhau123"))))
                .andReturn().getResponse();
        return new Account(users.findByEmail(email).orElseThrow().getId(),
                "Bearer " + json.readTree(login.getContentAsByteArray()).path("accessToken").asText());
    }

    private MockHttpServletResponse ask(Account who, String question) throws Exception {
        return mvc.perform(post("/api/chat/sessions/" + sessionId + "/messages")
                .header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("question", question)))).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void geminiTra(String text, boolean notFound, Integer... sources) {
        when(generator.answer(any(), any(), any(), any()))
                .thenReturn(new AnswerGenerator.Answer(text, List.of(sources), notFound));
    }

    private int messageCount() {
        return jdbc.queryForObject("select count(*) from chat_messages where session_id = ?", Integer.class, sessionId);
    }

    @Test
    void trichDanLaPhanDoanUngVoiCauTraLoi() throws Exception {
        var dau = "Tiền điện tính theo giá nhà nước, tiền nước theo đồng hồ. ".repeat(8);
        var y1 = "Bên thuê phải báo bằng văn bản ít nhất 30 ngày.";
        var y2 = " Trả chậm quá mười ngày chịu phạt lãi 0,05% mỗi ngày.";
        when(retrieval.retrieve(anyLong(), anyLong(), any()))
                .thenReturn(List.of(new Match(1L, documentId, 2, dau + y1 + " Điều khoản chung.".repeat(20) + y2, 0.9)));
        // Câu hỏi không có chữ nào của đoạn: phải dựa vào câu trả lời mang ký hiệu [1]
        geminiTra("Chịu phạt lãi 0,05% mỗi ngày [1].", false, 1);

        var excerpt = body(ask(a, "Late fee?")).path("citations").get(0).path("excerpt").asText();

        assertThat(excerpt).contains("phạt lãi 0,05% mỗi ngày");
    }

    /** Số trong ký hiệu [1] không được kéo về "Điều 1", và [1] ở dòng riêng vẫn thuộc câu phía trước. */
    @Test
    void kyHieuNguonKhongPhaiTuKhoa() throws Exception {
        var text = "Bên B trả chậm chịu phạt lãi theo ngày. " + "Quy định chung ở đây. ".repeat(20)
                + "Điều 1. Bên B giữ nhà sạch. " + "Lời kết thúc. ".repeat(30);
        when(retrieval.retrieve(anyLong(), anyLong(), any()))
                .thenReturn(List.of(new Match(1L, documentId, 2, text, 0.9)));
        for (var answer : List.of("Chịu phạt lãi [1].", "Chịu phạt lãi.\n[1]", "Chịu phạt lãi.  [1] Hết.")) {
            geminiTra(answer, false, 1);
            var excerpt = body(ask(a, "Late fee?")).path("citations").get(0).path("excerpt").asText();
            assertThat(excerpt).as(answer).startsWith("Bên B trả chậm");
        }
        // Câu cần tìm ở giữa đoạn: chỉ đúng khi câu trả lời thật sự được dùng
        when(retrieval.retrieve(anyLong(), anyLong(), any())).thenReturn(List.of(new Match(1L, documentId, 2,
                "Quy định chung ở đây. ".repeat(20) + text, 0.9)));
        geminiTra("Chịu phạt lãi.\n[1]", false, 1);
        assertThat(body(ask(a, "Late fee?")).path("citations").get(0).path("excerpt").asText()).startsWith("Bên B trả chậm");
    }

    /** Tiếng Nhật không có dấu cách sau "。": câu của nguồn này không được lẫn sang nguồn kia. */
    @Test
    void cauTraLoiTiengNhatNhieuNguon() throws Exception {
        var text = "家賃は毎月五日までに支払います。".repeat(25) + "解約する場合は三十日前までに書面で通知します。"
                + "水道料金は別に計算します。".repeat(30) + "駐車場は一台です。" + "その他の規定。".repeat(50);
        when(retrieval.retrieve(anyLong(), anyLong(), any()))
                .thenReturn(List.of(new Match(1L, documentId, 2, text, 0.9), new Match(2L, documentId, 3, text, 0.8)));
        geminiTra("解約する場合は三十日前までに書面で通知します。[1]駐車場は一台です。[2]", false, 1, 2);

        var citations = body(ask(a, "Rules?")).path("citations");

        assertThat(citations.get(0).path("excerpt").asText()).startsWith("解約する場合は");
        assertThat(citations.get(1).path("excerpt").asText()).startsWith("駐車場は一台です。");
    }

    /** Dấu đóng ngoặc, dấu đậm và nhiều ký hiệu nguồn sau "。" vẫn thuộc câu phía trước. */
    @Test
    void cauTiengNhatCoDauDongTruocKyHieuNguon() throws Exception {
        var text = "解約の手続きについて定める。" + "家賃は毎月五日までに支払います。".repeat(26)
                + "契約終了の際は30日前までに書面で通知しなければなりません。" + "水道料金は別に計算します。".repeat(30);
        when(retrieval.retrieve(anyLong(), anyLong(), any()))
                .thenReturn(List.of(new Match(1L, documentId, 2, text, 0.9)));
        for (var answer : List.of("「30日前までに書面で通知しなければなりません。」[1]", "**30日前までに書面で通知します。**[1]",
                "（30日前までに書面で通知します。）[1]", "30日前までに書面で通知します。[2][3][1]解約の手続き。")) {
            geminiTra(answer, false, 1);
            assertThat(body(ask(a, "解約の手続きは?")).path("citations").get(0).path("excerpt").asText()).as(answer)
                    .contains("30日前");
        }
    }

    @Test
    void traLoiKemNguonVaLuuLichSu() throws Exception {
        geminiTra("12 tháng [1], xem thêm [2] và [7].", false, 1, 2, 7, 1, 0);

        var response = ask(a, "  Bao lâu?  ");

        assertThat(response.getStatus()).isEqualTo(200);
        var message = body(response);
        assertThat(message.path("role").asText()).isEqualTo("ASSISTANT");
        assertThat(message.path("answer").asText()).isEqualTo("12 tháng [1], xem thêm [2] và.");
        assertThat(message.path("notFound").asBoolean()).isFalse();
        var citations = message.path("citations");
        assertThat(citations).hasSize(2);
        assertThat(citations.get(0).path("sourceNo").asInt()).isEqualTo(1);
        assertThat(citations.get(0).path("page").asInt()).isEqualTo(2);
        assertThat(citations.get(0).path("documentTitle").asText()).isEqualTo("Hợp đồng");
        assertThat(citations.get(0).path("excerpt").asText()).isEqualTo("Thời hạn 12 tháng");
        assertThat(citations.get(0).path("score").asDouble()).isEqualTo(0.9);
        var excerpt = citations.get(1).path("excerpt").asText();
        assertThat(excerpt.codePointCount(0, excerpt.length())).isEqualTo(300);

        var history = body(mvc.perform(get("/api/documents/" + documentId + "/chat")
                .header("Authorization", a.bearer())).andReturn().getResponse()).path("messages");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).path("answer").asText()).isEqualTo("Bao lâu?");
        var saved = (com.fasterxml.jackson.databind.node.ObjectNode) history.get(1);
        saved.remove("createdAt"); // CSDL chỉ giữ đến micro giây
        ((com.fasterxml.jackson.databind.node.ObjectNode) message).remove("createdAt");
        assertThat(saved).isEqualTo(message);
    }

    @Test
    void nguonGhiGopTrongMotNgoacDuocTachVaLoc() throws Exception {
        geminiTra("Mười hai tháng [1, 2].", false);
        var grouped = body(ask(a, "Bao lâu?"));
        assertThat(grouped.path("answer").asText()).isEqualTo("Mười hai tháng [1][2].");
        assertThat(grouped.path("citations")).hasSize(2);

        geminiTra("期間は12か月です【1】。敷金［２］、賃料[1、2]。", false);
        var japanese = body(ask(a, "Bao lâu?"));
        assertThat(japanese.path("answer").asText()).isEqualTo("期間は12か月です[1]。敷金[2]、賃料[1][2]。");
        assertThat(japanese.path("citations")).hasSize(2);

        geminiTra("Một [1-2] hai [1; 7] ba [7, 9].", false, 1);
        var mixed = body(ask(a, "Bao lâu?"));
        assertThat(mixed.path("answer").asText()).isEqualTo("Một [1][2] hai [1] ba.");
        assertThat(mixed.path("citations")).hasSize(2);
    }

    @Test
    void khongCoDoanDatNguongThiKhongGoiGemini() throws Exception {
        jdbc.update("update users set ai_language = 'en' where id = ?", a.id());
        when(retrieval.retrieve(anyLong(), anyLong(), any())).thenReturn(List.of());

        var message = body(ask(a, "Bao lâu?"));

        assertThat(message.path("notFound").asBoolean()).isTrue();
        assertThat(message.path("answer").asText()).isEqualTo("This information was not found in the document.");
        assertThat(message.path("citations")).isEmpty();
        assertThat(messageCount()).isEqualTo(2);
        verify(generator, never()).answer(any(), any(), any(), any());

        jdbc.update("update users set ai_language = 'ja' where id = ?", a.id());
        assertThat(body(ask(a, "Bao lâu?")).path("answer").asText())
                .isEqualTo("ドキュメント内にこの情報は見つかりませんでした。");
    }

    @Test
    void geminiBaoKhongThayHoacKhongCoNguonHopLeThiTraCauCoDinh() throws Exception {
        var fixed = "Không tìm thấy thông tin này trong tài liệu.";
        geminiTra("bịa [1]", true, 1);
        assertThat(body(ask(a, "Bao lâu?")).path("answer").asText()).isEqualTo(fixed);

        geminiTra("không nguồn", false, 9);
        var message = body(ask(a, "Bao lâu?"));
        assertThat(message.path("answer").asText()).isEqualTo(fixed);
        assertThat(message.path("notFound").asBoolean()).isTrue();
        assertThat(message.path("citations")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void guiSauTinNhanGanNhat() throws Exception {
        geminiTra("ok [1]", false, 1);
        for (int i = 0; i < 5; i++) ask(a, "Bao lâu?");

        ArgumentCaptor<List<AnswerGenerator.Turn>> history = ArgumentCaptor.forClass(List.class);
        verify(generator, org.mockito.Mockito.times(5)).answer(any(), any(), history.capture(), any());

        assertThat(history.getValue()).hasSize(6).first()
                .isEqualTo(new AnswerGenerator.Turn(true, "Bao lâu?"));
        assertThat(history.getValue().getLast()).isEqualTo(new AnswerGenerator.Turn(false, "ok [1]"));
    }

    @Test
    void geminiLoiThi503VaKhongLuuGi() throws Exception {
        when(generator.answer(any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));

        var response = ask(a, "Bao lâu?");

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(body(response).path("code").asText()).isEqualTo("AI_UNAVAILABLE");
        assertThat(messageCount()).isZero();
    }

    @Test
    void cauHoiSaiChuaReadyNguoiKhacVaTaiLieuBiXoa() throws Exception {
        assertThat(ask(a, "   ").getStatus()).isEqualTo(400);
        assertThat(ask(a, "x".repeat(1001)).getStatus()).isEqualTo(400);
        assertThat(ask(account(), "Bao lâu?").getStatus()).isEqualTo(404);
        verify(retrieval, never()).retrieve(anyLong(), anyLong(), any());

        jdbc.update("update documents set status = 'PROCESSING' where id = ?", documentId);
        assertThat(body(ask(a, "Bao lâu?")).path("code").asText()).isEqualTo("DOCUMENT_NOT_READY");

        jdbc.update("update documents set status = 'READY' where id = ?", documentId);
        when(generator.answer(any(), any(), any(), any())).thenAnswer(call -> {
            jdbc.update("delete from documents where id = ?", documentId);
            return new AnswerGenerator.Answer("muộn [1]", List.of(1), false);
        });
        assertThat(ask(a, "Bao lâu?").getStatus()).isEqualTo(404);
        assertThat(messageCount()).isZero();
    }

    private MockHttpServletResponse askStream(Account who, String question) throws Exception {
        var result = mvc.perform(post("/api/chat/sessions/" + sessionId + "/messages/stream")
                .header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("question", question)))).andReturn();
        if (result.getRequest().isAsyncStarted()) result.getAsyncResult(5000);
        return result.getResponse();
    }

    /** Tên sự kiện → dữ liệu JSON, theo thứ tự nhận. */
    private List<Map.Entry<String, JsonNode>> events(MockHttpServletResponse response) throws Exception {
        var events = new java.util.ArrayList<Map.Entry<String, JsonNode>>();
        for (var block : response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).split("\n\n")) {
            String name = null;
            for (var line : block.split("\n")) {
                if (line.startsWith("event:")) name = line.substring(6);
                else if (line.startsWith("data:")) events.add(Map.entry(name, json.readTree(line.substring(5))));
            }
        }
        return events;
    }

    private void geminiTraTheoDong(boolean notFound, String... parts) {
        when(generator.stream(any(), any(), any(), any(), any())).thenAnswer(call -> {
            java.util.function.Consumer<String> onDelta = call.getArgument(4);
            for (var part : parts) onDelta.accept(part);
            return new AnswerGenerator.Answer(String.join("", parts), List.of(), notFound);
        });
    }

    @Test
    void dongGuiTungPhanRoiCauTraLoiCuoiKemNguonVaLuu() throws Exception {
        geminiTraTheoDong(false, "Mười hai ", "tháng [1] [9].");

        var response = askStream(a, "Bao lâu?");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith("text/event-stream");
        assertThat(response.getHeader("X-Accel-Buffering")).isEqualTo("no");
        var events = events(response);
        assertThat(events).extracting(Map.Entry::getKey).containsExactly("delta", "delta", "done");
        assertThat(events.get(0).getValue().path("text").asText()).isEqualTo("Mười hai ");
        var done = events.get(2).getValue();
        assertThat(done.path("answer").asText()).isEqualTo("Mười hai tháng [1].");
        assertThat(done.path("citations").get(0).path("page").asInt()).isEqualTo(2);
        assertThat(messageCount()).isEqualTo(2);
    }

    @Test
    void dongKhongTimThayVaKhongCoNguon() throws Exception {
        geminiTraTheoDong(true);

        var events = events(askStream(a, "Bao lâu?"));

        assertThat(events).extracting(Map.Entry::getKey).containsExactly("done");
        assertThat(events.get(0).getValue().path("notFound").asBoolean()).isTrue();
        assertThat(events.get(0).getValue().path("answer").asText())
                .isEqualTo("Không tìm thấy thông tin này trong tài liệu.");
    }

    @Test
    void dongLoiAiGuiSuKienLoiVaKhongLuu() throws Exception {
        when(generator.stream(any(), any(), any(), any(), any())).thenThrow(new AiUnavailableException("x"));

        var events = events(askStream(a, "Bao lâu?"));

        assertThat(events).extracting(Map.Entry::getKey).containsExactly("error");
        assertThat(events.get(0).getValue().path("code").asText()).isEqualTo("AI_UNAVAILABLE");
        assertThat(events.get(0).getValue().path("message").asText()).isNotBlank();
        assertThat(messageCount()).isZero();
    }

    @Test
    void dongCuaNguoiKhacTra404TruocKhiMoDong() throws Exception {
        var response = askStream(account(), "Bao lâu?");

        assertThat(response.getStatus()).isEqualTo(404);
        verify(generator, never()).stream(any(), any(), any(), any(), any());
    }

    @Test
    void dongLoiVanTraJsonKhiClientChiNhanEventStream() throws Exception {
        var response = mvc.perform(post("/api/chat/sessions/999999999/messages/stream")
                .header("Authorization", a.bearer()).contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .content(json.writeValueAsString(Map.of("question", "a")))).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(body(response).path("code").asText()).isEqualTo("NOT_FOUND");
    }

    @Test
    void daDungThiKhongLuuDuCauTraLoiDaXong() {
        geminiTraTheoDong(true);
        var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        var work = chat.askStream(a.id(), sessionId, "Bao lâu?", delta -> {}, cancelled::get);
        cancelled.set(true);

        assertThatThrownBy(work::get).isInstanceOf(java.util.concurrent.CancellationException.class);
        assertThat(messageCount()).isZero();
        verify(generator, never()).stream(any(), any(), any(), any(), any());
    }

    @Test
    void dungTrongLucChoGeminiThiKhongLuu() {
        var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        when(generator.stream(any(), any(), any(), any(), any())).thenAnswer(call -> {
            cancelled.set(true); // người dùng bấm Dừng khi Gemini chưa trả chữ nào
            return new AnswerGenerator.Answer("", List.of(), true);
        });

        var work = chat.askStream(a.id(), sessionId, "Bao lâu?", delta -> {}, cancelled::get);

        assertThatThrownBy(work::get).isInstanceOf(java.util.concurrent.CancellationException.class);
        assertThat(messageCount()).isZero();
    }

    private int daDung(String operation) {
        return jdbc.queryForObject("select coalesce(sum(used), 0) from ai_daily_usage where user_id = ? and operation = ?",
                Integer.class, a.id(), operation);
    }

    private void datDaDung(String operation, int used) {
        jdbc.update("insert into ai_daily_usage (user_id, usage_date, operation, used) values (?, ?, ?, ?)", a.id(),
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")), operation, used);
    }

    @Test
    void hetLuotHoiThi429KemThoiDiemResetVaKhongGoiGemini() throws Exception {
        datDaDung("CHAT", 50);

        var response = ask(a, "Bao lâu?");

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(body(response).path("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(body(response).path("details").path("resetAt").asText()).endsWith("T17:00:00Z");
        assertThat(messageCount()).isZero();
        verify(retrieval, never()).retrieve(anyLong(), anyLong(), any());

        var stream = mvc.perform(post("/api/chat/sessions/" + sessionId + "/messages/stream")
                .header("Authorization", a.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Bao lâu?\"}")).andReturn().getResponse();
        assertThat(stream.getStatus()).isEqualTo(429);
        assertThat(body(stream).path("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
    }

    @Test
    void moiCauHoiTruMotLuotGeminiLoiThiHoanLai() throws Exception {
        geminiTra("ok [1]", false, 1);
        ask(a, "Bao lâu?");
        assertThat(daDung("CHAT")).isEqualTo(1);
        chat.askStream(a.id(), sessionId, "Bao lâu?", text -> {}, () -> false);
        assertThat(daDung("CHAT")).isEqualTo(2);

        when(generator.answer(any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));
        assertThat(ask(a, "Bao lâu?").getStatus()).isEqualTo(503);
        assertThat(daDung("CHAT")).isEqualTo(2);
    }

    @Test
    void cauHoiSaiDuLieuHoacKhongCoQuyenKhongTruLuot() throws Exception {
        assertThat(ask(a, " ").getStatus()).isEqualTo(400);
        var b = account();
        assertThat(ask(b, "Bao lâu?").getStatus()).isEqualTo(404);
        jdbc.update("update documents set status = 'PROCESSING' where id = ?", documentId);
        assertThat(ask(a, "Bao lâu?").getStatus()).isEqualTo(409);

        assertThat(jdbc.queryForObject("select count(*) from ai_daily_usage where user_id in (?, ?)", Integer.class,
                a.id(), b.id())).isZero();
    }

    @Test
    void loiTruocKhiGoiGeminiThiHoanLuot() throws Exception {
        org.mockito.Mockito.doThrow(new com.minimydocs.common.ApiException(com.minimydocs.common.ErrorCode.NOT_FOUND))
                .when(retrieval).retrieve(anyLong(), anyLong(), any());

        assertThat(ask(a, "Bao lâu?").getStatus()).isEqualTo(404);

        assertThat(daDung("CHAT")).isZero();
    }

    @Test
    void traLoiDangDongGeminiLoiThiHoanLuotConNguoiDungDungThiKhong() {
        when(generator.stream(any(), any(), any(), any(), any())).thenThrow(new AiUnavailableException("503"));
        var failing = chat.askStream(a.id(), sessionId, "Bao lâu?", text -> {}, () -> false);
        assertThatThrownBy(failing::get).isInstanceOf(com.minimydocs.common.ApiException.class);
        assertThat(daDung("CHAT")).isZero();

        var stopped = chat.askStream(a.id(), sessionId, "Bao lâu?", text -> {}, () -> true);
        assertThatThrownBy(stopped::get).isInstanceOf(java.util.concurrent.CancellationException.class);
        assertThat(daDung("CHAT")).isEqualTo(1);
    }

    @Test
    void cauKhongTimThayVanTinhMotLuot() throws Exception {
        when(retrieval.retrieve(anyLong(), anyLong(), any())).thenReturn(List.of());

        assertThat(body(ask(a, "Bao lâu?")).path("notFound").asBoolean()).isTrue();

        assertThat(daDung("CHAT")).isEqualTo(1);
    }
}
