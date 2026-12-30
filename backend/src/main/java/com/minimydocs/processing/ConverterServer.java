package com.minimydocs.processing;

import com.minimydocs.document.FileKind;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chạy {@link OfficeConverter} thành tiến trình riêng, nghe trên Unix socket. Nhờ vậy container chạy LibreOffice
 * không cần mạng, không thấy file người dùng, CSDL hay khóa bí mật (docs/05-bao-mat.md). Không dùng Spring.
 *
 * <p>Yêu cầu: 1 byte {@link FileKind}, nội dung file, đóng chiều gửi. Trả lời: {@code 0} + độ dài (long) + PDF,
 * hoặc {@code 1} + 1 byte {@link PdfFailure}.
 */
public final class ConverterServer implements AutoCloseable {
    static final int OK = 0;
    static final int FAILED = 1;
    /** Lớn hơn giới hạn tải lên (20 MB) một chút. */
    private static final long MAX_INPUT_BYTES = 25L * 1024 * 1024;
    /** Hai file Word và một bản scan cùng lúc. */
    private static final int THREADS = 3;
    private static final Logger log = LoggerFactory.getLogger(ConverterServer.class);

    private final ServerSocketChannel server;
    private final OfficeConverter converter;
    private final ExecutorService workers;

    private ConverterServer(ServerSocketChannel server, OfficeConverter converter, int threads) {
        this.server = server;
        this.converter = converter;
        this.workers = Executors.newFixedThreadPool(threads);
    }

    public static void main(String[] args) throws IOException {
        start(Path.of(args[0]), new OfficeConverter("", Duration.ofSeconds(120)), THREADS);
    }

    static ConverterServer start(Path socket, OfficeConverter converter, int threads) throws IOException {
        Files.deleteIfExists(socket); // còn sót từ lần chạy trước
        var channel = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
        channel.bind(UnixDomainSocketAddress.of(socket));
        var server = new ConverterServer(channel, converter, threads);
        new Thread(server::acceptAll, "converter-accept").start();
        return server;
    }

    private void acceptAll() {
        while (server.isOpen()) {
            try {
                var client = server.accept();
                workers.execute(() -> serve(client));
            } catch (IOException e) {
                if (server.isOpen()) log.warn("Không nhận được kết nối: {}", e.getClass().getName());
            }
        }
    }

    private void serve(SocketChannel client) {
        try (client) {
            var in = new DataInputStream(Channels.newInputStream(client));
            var out = new DataOutputStream(Channels.newOutputStream(client));
            var source = Files.createTempFile("nhan-", ".bin");
            Path pdf = null;
            try {
                var kind = FileKind.values()[in.readUnsignedByte()];
                try (var file = Files.newOutputStream(source)) {
                    if (copy(in, file, MAX_INPUT_BYTES + 1) > MAX_INPUT_BYTES) {
                        throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                    }
                }
                pdf = converter.toPdf(source, kind);
                out.writeByte(OK);
                out.writeLong(Files.size(pdf));
                Files.copy(pdf, out);
            } catch (PdfProcessingException e) {
                fail(out, e.getFailure());
            } catch (UncheckedIOException e) { // hết chỗ trong /tmp...: thử lại sau được
                log.warn("Đổi file lỗi: {}", e.getCause().getClass().getName());
                fail(out, PdfFailure.CONVERTER_UNAVAILABLE);
            } catch (RuntimeException e) {
                log.warn("Đổi file lỗi: {}", e.getClass().getName()); // không ghi thông báo: có thể chứa nội dung
                fail(out, PdfFailure.CORRUPT);
            } finally {
                Files.deleteIfExists(source);
                if (pdf != null) Files.deleteIfExists(pdf);
            }
        } catch (IOException e) {
            log.warn("Mất kết nối khi đổi file: {}", e.getClass().getName());
        }
    }

    private static void fail(DataOutputStream out, PdfFailure failure) throws IOException {
        out.write(new byte[] {FAILED, (byte) failure.ordinal()});
    }

    /** Chép tối đa {@code limit} byte, trả số byte đã chép. */
    static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        var buffer = new byte[64 * 1024];
        long total = 0;
        while (total < limit) {
            int n = in.read(buffer, 0, (int) Math.min(buffer.length, limit - total));
            if (n < 0) break;
            out.write(buffer, 0, n);
            total += n;
        }
        return total;
    }

    @Override
    public void close() throws IOException {
        server.close();
        workers.shutdownNow();
    }
}
