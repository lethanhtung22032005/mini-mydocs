package com.minimydocs.processing;

import com.minimydocs.document.FileKind;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Đổi Word sang PDF bằng LibreOffice, và thêm lớp chữ cho PDF scan bằng OCRmyPDF (Tesseract). File do người dùng gửi
 * nên: cắt liên kết ra ngoài trong .docx, tắt macro và cập nhật liên kết, hồ sơ LibreOffice riêng cho mỗi lần, có giới
 * hạn thời gian.
 */
@Component
public class OfficeConverter {
    private static final Logger log = LoggerFactory.getLogger(OfficeConverter.class);
    private static final long MAX_UNZIPPED_BYTES = 200L * 1024 * 1024;
    private static final int MAX_ENTRIES = 5000;
    private static final int MAX_RELS_BYTES = 1024 * 1024;
    private static final long MAX_PDF_BYTES = 200L * 1024 * 1024;
    /** Phần nhúng mà LibreOffice sẽ mở bằng bộ đọc khác, nơi liên kết ngoài không cắt được. */
    private static final Pattern FOREIGN_PART = Pattern.compile("(?i).*\\.(html?|xht(ml)?|mht(ml)?|rtf|docx?|odt)");
    /** Biến môi trường cần để chạy; khóa API, mật khẩu... không được truyền cho tiến trình đọc file lạ. */
    private static final Set<String> KEPT_ENVIRONMENT = Set.of(
            "PATH", "HOME", "TEMP", "TMP", "TMPDIR", "LANG", "LC_ALL", "SYSTEMROOT", "WINDIR", "SYSTEMDRIVE",
            "COMSPEC", "USERPROFILE", "APPDATA", "LOCALAPPDATA", "PROGRAMDATA");
    /** Bản scan chậm hơn file Word nhiều: khoảng 1–5 giây mỗi trang. */
    private static final Duration OCR_TIMEOUT = Duration.ofMinutes(10);
    /** OCRmyPDF chỉ từ chối ảnh lớn gấp đôi số này: 40 MP đủ cho A4 600 dpi mà không làm đầy /tmp và RAM. */
    private static final String OCR_MAX_MEGAPIXELS = "20";
    /** Mặc định của OCRmyPDF (14) bỏ sót trang ngược chỉ có vài dòng; trang thật đo được 8–12. */
    private static final String ROTATE_CONFIDENCE = "5";
    /** Nhận dạng chữ tốn RAM: mỗi lúc một file, file Word vẫn đổi được song song. */
    private static final Object OCR_TURN = new Object();
    private static final int KILLED = 128 + 9;
    private static final byte[] OLE_MAGIC = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};
    private static final List<Path> USUAL_PLACES = List.of(
            Path.of("C:/Program Files/LibreOffice/program/soffice.com"), Path.of("/usr/bin/soffice"));

    /** Không chạy macro, không tải liên kết từ tài liệu không tin cậy, không cập nhật liên kết khi mở. */
    private static final String SETTINGS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <oor:items xmlns:oor="http://openoffice.org/2001/registry">
            <item oor:path="/org.openoffice.Office.Common/Security/Scripting">
            <prop oor:name="DisableMacrosExecution" oor:op="fuse"><value>true</value></prop>
            <prop oor:name="MacroSecurityLevel" oor:op="fuse"><value>3</value></prop>
            <prop oor:name="BlockUntrustedRefererLinks" oor:op="fuse"><value>true</value></prop>
            </item>
            <item oor:path="/org.openoffice.Inet/Settings">
            <prop oor:name="ooInetProxyType" oor:op="fuse"><value>2</value></prop>
            <prop oor:name="ooInetHTTPProxyName" oor:op="fuse"><value>127.0.0.1</value></prop>
            <prop oor:name="ooInetHTTPProxyPort" oor:op="fuse"><value>9</value></prop>
            <prop oor:name="ooInetHTTPSProxyName" oor:op="fuse"><value>127.0.0.1</value></prop>
            <prop oor:name="ooInetHTTPSProxyPort" oor:op="fuse"><value>9</value></prop>
            <prop oor:name="ooInetNoProxy" oor:op="fuse"><value></value></prop>
            </item>
            <item oor:path="/org.openoffice.Office.Writer/Content/Update">
            <prop oor:name="Link" oor:op="fuse"><value>0</value></prop>
            </item>
            </oor:items>
            """;

    private final String command;
    private final Duration timeout;
    /** Có thì việc đổi file do {@link ConverterServer} ở đầu kia làm, tiến trình này không chạy LibreOffice. */
    private final String socket;
    private final Duration remoteTimeout;

    @Autowired
    public OfficeConverter(@Value("${app.office.path:}") String path,
            @Value("${app.office.timeout:120s}") Duration timeout,
            @Value("${app.office.socket:}") String socket) {
        // đầu kia tự dừng sau thời hạn riêng; chờ thêm cho việc truyền file và lượt đang xếp hàng
        this(path, timeout, socket, timeout.multipliedBy(2).plusSeconds(30));
    }

    OfficeConverter(String path, Duration timeout) {
        this(path, timeout, "");
    }

    OfficeConverter(String path, Duration timeout, String socket, Duration remoteTimeout) {
        this.command = path.isBlank() ? usualCommand() : path;
        this.timeout = timeout;
        this.socket = socket;
        this.remoteTimeout = remoteTimeout;
    }

    private static String usualCommand() {
        return USUAL_PLACES.stream().filter(Files::isExecutable).map(Path::toString).findFirst().orElse("soffice");
    }

    /** Có LibreOffice ở chỗ cài đặt thường gặp (dùng cho test chạy thật). */
    static boolean installed() {
        return USUAL_PLACES.stream().anyMatch(Files::isExecutable);
    }

    /** Chỉ container converter có sẵn bộ nhận dạng chữ; chạy trực tiếp trên máy thì không. */
    public boolean canOcr() {
        return !socket.isBlank();
    }

    /**
     * File Word thành PDF; {@link FileKind#PDF} là bản scan, kết quả là chính PDF đó có thêm lớp chữ ẩn.
     *
     * @return file PDF tạm, người gọi xóa sau khi dùng
     */
    public Path toPdf(Path source, FileKind kind) {
        if (!socket.isBlank()) return remoteToPdf(source, kind);
        try {
            var work = Files.createTempDirectory("office-");
            try {
                var input = work.resolve("input." + kind.extension());
                if (kind == FileKind.DOCX) {
                    if (startsWithOle(source)) throw new PdfProcessingException(PdfFailure.ENCRYPTED);
                    clean(source, input);
                } else {
                    Files.copy(source, input);
                }
                var output = work.resolve(kind == FileKind.PDF ? "ocr.pdf" : "input.pdf");
                if (kind == FileKind.PDF) recognize(work, input, output);
                else run(work, input, kind);
                if (!Files.isRegularFile(output)) throw new PdfProcessingException(PdfFailure.CORRUPT);
                if (Files.size(output) > MAX_PDF_BYTES) throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                var result = Files.createTempFile("mydocs-", ".pdf");
                Files.move(output, result, StandardCopyOption.REPLACE_EXISTING);
                return result;
            } finally {
                deleteTree(work);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Không tin đầu kia: LibreOffice bị file lạ chiếm quyền thì có thể trả bất cứ gì. */
    private Path remoteToPdf(Path source, FileKind kind) {
        try {
            var result = Files.createTempFile("mydocs-", ".pdf");
            boolean done = false;
            try (var channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
                // đọc từ SocketChannel không có thời hạn: hết giờ thì đóng kênh, lệnh đang chờ sẽ ném lỗi
                var limit = kind == FileKind.PDF ? remoteTimeout.plus(OCR_TIMEOUT.multipliedBy(2)) : remoteTimeout;
                var deadline = CompletableFuture.runAsync(() -> closeQuietly(channel),
                        CompletableFuture.delayedExecutor(limit.toMillis(), TimeUnit.MILLISECONDS));
                try {
                    exchange(channel, source, kind, result);
                    done = true;
                } finally {
                    deadline.cancel(false);
                }
            } catch (IOException e) {
                log.warn("Không đổi được file qua socket: {}", e.getClass().getName());
                throw new PdfProcessingException(PdfFailure.CONVERTER_UNAVAILABLE);
            } finally {
                if (!done) Files.deleteIfExists(result);
            }
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void exchange(SocketChannel channel, Path source, FileKind kind, Path result) throws IOException {
        channel.connect(UnixDomainSocketAddress.of(socket));
        var out = Channels.newOutputStream(channel);
        out.write(kind.ordinal());
        Files.copy(source, out);
        channel.shutdownOutput();
        var in = new DataInputStream(Channels.newInputStream(channel));
        int status = in.readUnsignedByte();
        if (status == ConverterServer.FAILED) {
            int failure = in.readUnsignedByte();
            if (failure >= PdfFailure.values().length) throw new IOException("Mã lỗi lạ");
            throw new PdfProcessingException(PdfFailure.values()[failure]);
        }
        if (status != ConverterServer.OK) throw new IOException("Trả lời lạ");
        long length = in.readLong();
        if (length < 0 || length > MAX_PDF_BYTES) throw new IOException("Độ dài lạ");
        try (var file = Files.newOutputStream(result)) {
            if (ConverterServer.copy(in, file, length) != length) throw new IOException("PDF bị cụt");
        }
    }

    private static void closeQuietly(SocketChannel channel) {
        try {
            channel.close();
        } catch (IOException e) {
            // đang bỏ kết nối này
        }
    }

    private static void recognize(Path work, Path input, Path output) throws IOException {
        // redo-ocr: giữ nguyên chữ thật đã có trên trang (dấu của máy quét, số trang), chỉ nhận dạng phần ảnh
        var builder = new ProcessBuilder("ocrmypdf", "--quiet", "--redo-ocr", "--rotate-pages",
                "--rotate-pages-threshold", ROTATE_CONFIDENCE, "--invalidate-digital-signatures", "--language", "vie+eng+jpn",
                "--output-type", "pdf", "--optimize", "0", "--jobs", "2",
                "--max-image-mpixels", OCR_MAX_MEGAPIXELS, input.toString(), output.toString());
        builder.environment().put("TMPDIR", work.toString()); // file tạm bị xóa cùng thư mục làm việc
        synchronized (OCR_TURN) {
            execute(builder, OCR_TIMEOUT);
        }
    }

    private void run(Path work, Path input, FileKind kind) throws IOException {
        var profile = work.resolve("profile");
        Files.createDirectories(profile.resolve("user"));
        Files.writeString(profile.resolve("user/registrymodifications.xcu"), SETTINGS);
        var builder = new ProcessBuilder(command, "-env:UserInstallation=" + profile.toUri(), "--headless",
                "--norestore", "--nolockcheck", "--nodefault",
                "--infilter=" + (kind == FileKind.DOCX ? "MS Word 2007 XML" : "MS Word 97"),
                "--convert-to", "pdf", "--outdir", work.toString(),
                input.toString());
        execute(builder, timeout);
    }

    /** Chạy tới khi xong hoặc hết giờ; không truyền khóa bí mật, không cho ra mạng. */
    private static void execute(ProcessBuilder builder, Duration timeout) throws IOException {
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        var environment = builder.environment();
        environment.keySet().removeIf(name -> !KEPT_ENVIRONMENT.contains(name.toUpperCase(Locale.ROOT)));
        environment.put("http_proxy", "http://127.0.0.1:9");
        environment.put("https_proxy", "http://127.0.0.1:9");
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new PdfProcessingException(PdfFailure.CONVERTER_UNAVAILABLE);
        }
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("Đổi file quá {} giây, đã dừng", timeout.toSeconds());
                throw new PdfProcessingException(PdfFailure.CORRUPT);
            }
            // bị hệ điều hành dừng vì hết RAM: không phải lỗi của file
            if (process.exitValue() == KILLED) throw new PdfProcessingException(PdfFailure.CONVERTER_UNAVAILABLE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                process.onExit().orTimeout(10, TimeUnit.SECONDS).exceptionally(e -> null).join();
            }
        }
    }

    private static boolean startsWithOle(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            return Arrays.equals(in.readNBytes(OLE_MAGIC.length), OLE_MAGIC);
        }
    }

    /** Chép .docx, bỏ phần chèn dạng khác (altChunk) và vô hiệu mọi liên kết ra ngoài trừ siêu liên kết để bấm. */
    static void clean(Path source, Path target) throws IOException {
        long total = 0;
        int entries = 0;
        try (var in = new ZipInputStream(Files.newInputStream(source));
                var out = new ZipOutputStream(Files.newOutputStream(target))) {
            var buffer = new byte[8192];
            for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (++entries > MAX_ENTRIES) throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                // "mimetype" là dấu hiệu của file ODF đội lốt .docx
                if (entry.getName().equals("mimetype")) throw new PdfProcessingException(PdfFailure.CORRUPT);
                if (FOREIGN_PART.matcher(entry.getName()).matches()) continue;
                out.putNextEntry(new ZipEntry(entry.getName()));
                boolean rels = entry.getName().toLowerCase(Locale.ROOT).endsWith(".rels");
                var held = new ByteArrayOutputStream();
                for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                    total += n; // đếm khi giải nén thật: kích thước ghi trong zip có thể nói dối
                    if (total > MAX_UNZIPPED_BYTES) throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                    if (rels && held.size() + n > MAX_RELS_BYTES) {
                        throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                    }
                    if (rels) held.write(buffer, 0, n);
                    else out.write(buffer, 0, n);
                }
                if (rels) out.write(withoutExternalTargets(held.toByteArray()));
            }
        } catch (ZipException | IllegalArgumentException e) {
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }

    private static byte[] withoutExternalTargets(byte[] xml) throws IOException {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler()); // không in nội dung lỗi ra console
            var document = builder.parse(new ByteArrayInputStream(xml));
            var all = document.getElementsByTagNameNS("*", "Relationship");
            for (int i = all.getLength() - 1; i >= 0; i--) { // đi lùi vì có xóa phần tử
                var relationship = (Element) all.item(i);
                if (relationship.getAttribute("Type").toLowerCase(Locale.ROOT).endsWith("/afchunk")) {
                    relationship.getParentNode().removeChild(relationship);
                } else if (relationship.getAttribute("TargetMode").equalsIgnoreCase("External")
                        && !relationship.getAttribute("Type").endsWith("/hyperlink")) {
                    relationship.setAttribute("Target", "#");
                }
            }
            var result = new ByteArrayOutputStream();
            TransformerFactory.newInstance().newTransformer()
                    .transform(new DOMSource(document), new StreamResult(result));
            return result.toByteArray();
        } catch (ParserConfigurationException | SAXException | TransformerException e) {
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        }
    }

    /** Dọn thư mục tạm; file còn bị khóa (Windows) thì để hệ điều hành dọn sau. */
    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
