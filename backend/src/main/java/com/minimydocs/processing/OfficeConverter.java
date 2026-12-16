package com.minimydocs.processing;

import com.minimydocs.document.FileKind;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Đổi Word sang PDF bằng LibreOffice. File do người dùng gửi nên: cắt liên kết ra ngoài trong .docx, tắt macro và
 * cập nhật liên kết, hồ sơ LibreOffice riêng cho mỗi lần, có giới hạn thời gian.
 */
@Component
public class OfficeConverter {
    private static final long MAX_UNZIPPED_BYTES = 200L * 1024 * 1024;
    private static final int MAX_ENTRIES = 5000;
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
            <item oor:path="/org.openoffice.Office.Writer/Content/Update">
            <prop oor:name="Link" oor:op="fuse"><value>0</value></prop>
            </item>
            </oor:items>
            """;

    private final String command;
    private final Duration timeout;

    public OfficeConverter(@Value("${app.office.path:}") String path,
            @Value("${app.office.timeout:120s}") Duration timeout) {
        this.command = path.isBlank() ? usualCommand() : path;
        this.timeout = timeout;
    }

    private static String usualCommand() {
        return USUAL_PLACES.stream().filter(Files::isExecutable).map(Path::toString).findFirst().orElse("soffice");
    }

    /** Có LibreOffice ở chỗ cài đặt thường gặp (dùng cho test chạy thật). */
    static boolean installed() {
        return USUAL_PLACES.stream().anyMatch(Files::isExecutable);
    }

    /** @return file PDF tạm, người gọi xóa sau khi dùng */
    public Path toPdf(Path source, FileKind kind) {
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
                run(work, input);
                var output = work.resolve("input.pdf");
                if (!Files.isRegularFile(output)) throw new PdfProcessingException(PdfFailure.CORRUPT);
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

    private void run(Path work, Path input) throws IOException {
        var profile = work.resolve("profile");
        Files.createDirectories(profile.resolve("user"));
        Files.writeString(profile.resolve("user/registrymodifications.xcu"), SETTINGS);
        var builder = new ProcessBuilder(command, "-env:UserInstallation=" + profile.toUri(), "--headless",
                "--norestore", "--nolockcheck", "--nodefault", "--convert-to", "pdf", "--outdir", work.toString(),
                input.toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new PdfProcessingException(PdfFailure.CONVERTER_UNAVAILABLE);
        }
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new PdfProcessingException(PdfFailure.CORRUPT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PdfProcessingException(PdfFailure.CORRUPT);
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
    }

    private static boolean startsWithOle(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            return Arrays.equals(in.readNBytes(OLE_MAGIC.length), OLE_MAGIC);
        }
    }

    /** Chép .docx, vô hiệu mọi liên kết ra ngoài (ảnh, mẫu, đối tượng liên kết...) trừ siêu liên kết để bấm. */
    static void clean(Path source, Path target) throws IOException {
        long total = 0;
        int entries = 0;
        try (var in = new ZipInputStream(Files.newInputStream(source));
                var out = new ZipOutputStream(Files.newOutputStream(target))) {
            var buffer = new byte[8192];
            for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (++entries > MAX_ENTRIES) throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
                out.putNextEntry(new ZipEntry(entry.getName()));
                boolean rels = entry.getName().toLowerCase(Locale.ROOT).endsWith(".rels");
                var held = new ByteArrayOutputStream();
                for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                    total += n; // đếm khi giải nén thật: kích thước ghi trong zip có thể nói dối
                    if (total > MAX_UNZIPPED_BYTES) throw new PdfProcessingException(PdfFailure.TOO_MUCH_TEXT);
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
            for (int i = 0; i < all.getLength(); i++) {
                var relationship = (Element) all.item(i);
                if (relationship.getAttribute("TargetMode").equalsIgnoreCase("External")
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
