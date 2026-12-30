package com.minimydocs.processing;

import static com.minimydocs.processing.WordFiles.docx;
import static com.minimydocs.processing.WordFiles.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.minimydocs.document.FileKind;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Đổi file ở tiến trình khác qua Unix socket: bản production đặt LibreOffice trong container không có mạng. */
class ConverterServerTest {

    @TempDir Path dir;
    Path socket;
    final List<AutoCloseable> opened = new ArrayList<>();

    @BeforeEach
    void shortSocketPath() throws IOException {
        socket = Files.createTempDirectory("s").resolve("o.sock"); // đường dẫn socket tối đa khoảng 100 ký tự
    }

    @AfterEach
    void close() throws Exception {
        for (var o : opened) o.close();
    }

    private void serve(OfficeConverter local) throws IOException {
        opened.add(ConverterServer.start(socket, local, 2));
    }

    private OfficeConverter remote(Duration timeout) {
        return new OfficeConverter("", timeout, socket.toString());
    }

    private Path source() throws IOException {
        return Files.write(dir.resolve("a.docx"), docx(paragraph("Xin chào từ container khác")));
    }

    private static OfficeConverter fake(byte[] pdf) {
        return new OfficeConverter("", Duration.ofSeconds(5)) {
            @Override
            public Path toPdf(Path source, FileKind kind) {
                try {
                    assertThat(kind).isEqualTo(FileKind.DOCX);
                    assertThat(Files.size(source)).isPositive();
                    return Files.write(Files.createTempFile("gia-", ".pdf"), pdf);
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }
        };
    }

    private void assertFails(OfficeConverter converter, PdfFailure failure) throws IOException {
        var source = source();
        assertThatThrownBy(() -> converter.toPdf(source, FileKind.DOCX))
                .isInstanceOfSatisfying(PdfProcessingException.class,
                        e -> assertThat(e.getFailure()).isEqualTo(failure));
    }

    @Test
    void traDungPdfKeCaKhiNhieuFileCungLuc() throws Exception {
        var pdf = new byte[3_000_000];
        for (int i = 0; i < pdf.length; i++) pdf[i] = (byte) (i * 31);
        serve(fake(pdf));
        var source = source();

        var jobs = new ArrayList<CompletableFuture<byte[]>>();
        for (int i = 0; i < 6; i++) {
            jobs.add(CompletableFuture.supplyAsync(() -> {
                try {
                    var result = remote(Duration.ofSeconds(20)).toPdf(source, FileKind.DOCX);
                    var bytes = Files.readAllBytes(result);
                    Files.delete(result);
                    return bytes;
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }));
        }
        for (var job : jobs) assertThat(job.get()).isEqualTo(pdf);
    }

    @Test
    void giuNguyenLyDoLoi() throws Exception {
        serve(new OfficeConverter("", Duration.ofSeconds(5)) {
            @Override
            public Path toPdf(Path source, FileKind kind) {
                throw new PdfProcessingException(PdfFailure.ENCRYPTED);
            }
        });
        assertFails(remote(Duration.ofSeconds(10)), PdfFailure.ENCRYPTED);
    }

    @Test
    void loiLaBaoHongVaVanPhucVuFileSau() throws Exception {
        serve(new OfficeConverter("", Duration.ofSeconds(5)) {
            @Override
            public Path toPdf(Path source, FileKind kind) {
                throw new IllegalStateException("lạ");
            }
        });
        for (int i = 0; i < 3; i++) assertFails(remote(Duration.ofSeconds(10)), PdfFailure.CORRUPT);
    }

    @Test
    void khongCoMayChuThiBaoChuaDoiDuoc() throws Exception {
        assertFails(remote(Duration.ofSeconds(5)), PdfFailure.CONVERTER_UNAVAILABLE);
    }

    /** Container bị chiếm quyền có thể trả bất cứ gì: không treo, không đọc quá giới hạn, không nhận file cụt. */
    @Test
    void khongTinCauTraLoiSai() throws Exception {
        byte[][] replies = {
                {}, {0}, {99}, {1}, {1, 99},
                ByteBuffer.allocate(9).put((byte) 0).putLong(Long.MAX_VALUE).array(),
                ByteBuffer.allocate(9).put((byte) 0).putLong(-1).array(),
                ByteBuffer.allocate(12).put((byte) 0).putLong(500).array()};
        try (var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(socket));
            Thread.ofVirtual().start(() -> {
                try {
                    for (var reply : replies) {
                        try (var client = server.accept()) {
                            var buffer = ByteBuffer.allocate(8192);
                            while (client.read(buffer) >= 0) buffer.clear();
                            client.write(ByteBuffer.wrap(reply));
                        }
                    }
                } catch (IOException e) {
                    // test đóng server
                }
            });
            for (int i = 0; i < replies.length; i++) {
                assertFails(remote(Duration.ofSeconds(10)), PdfFailure.CONVERTER_UNAVAILABLE);
            }
        }
    }

    @Test
    void mayChuImLangThiHetGioChuKhongTreo() throws Exception {
        try (var server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(socket)); // nhận kết nối nhưng không trả lời
            var converter = new OfficeConverter("", Duration.ofMillis(200), socket.toString(), Duration.ofMillis(300));
            var start = System.nanoTime();
            assertFails(converter, PdfFailure.CONVERTER_UNAVAILABLE);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        }
    }

    @Test
    void socketCuConSotLaiVanKhoiDongDuoc() throws Exception {
        try (var old = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            old.bind(UnixDomainSocketAddress.of(socket));
        }
        assertThat(Files.exists(socket)).isTrue();
        serve(fake(new byte[] {1, 2, 3}));
        assertThat(remote(Duration.ofSeconds(10)).toPdf(source(), FileKind.DOCX)).hasBinaryContent(new byte[] {1, 2, 3});
    }

    @Test
    void doiFileThatQuaSocket() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");
        serve(new OfficeConverter("", Duration.ofMinutes(2)));
        var pdf = remote(Duration.ofMinutes(2)).toPdf(source(), FileKind.DOCX);
        try {
            assertThat(new PdfTextExtractor(300, 1_000_000).extract(pdf, true).pages().getFirst().text())
                    .contains("Xin chào từ container khác");
        } finally {
            Files.delete(pdf);
        }
    }
}
