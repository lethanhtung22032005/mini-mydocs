package com.minimydocs.processing;

import static com.minimydocs.processing.WordFiles.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.minimydocs.document.FileKind;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** File Word dựng sẵn để máy chủ đọc file của nó hoặc gọi ra mạng. Chạy bằng LibreOffice thật. */
class OfficeConverterAttackTest {

    @TempDir Path dir;
    final OfficeConverter converter = new OfficeConverter("", Duration.ofMinutes(2));
    final List<String> requests = new CopyOnWriteArrayList<>();
    HttpServer server;
    String url;

    @BeforeEach
    void nghe() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var png = png();
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, exchange.getRequestMethod().equals("GET") ? png.length : -1);
            if (exchange.getRequestMethod().equals("GET")) exchange.getResponseBody().write(png);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tat() {
        server.stop(0);
    }

    private static byte[] png() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(37, 23, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    /** .docx chèn một đoạn HTML (altChunk) bên trong chính nó. */
    private Path altChunk(String imageUrl) throws IOException {
        var parts = new LinkedHashMap<String, String>();
        parts.put("[Content_Types].xml", "<?xml version=\"1.0\"?><Types "
                + "xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" "
                + "ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Default Extension=\"html\" ContentType=\"text/html\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
        var rels = "<?xml version=\"1.0\"?><Relationships "
                + "xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">";
        var office = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        parts.put("_rels/.rels", rels + "<Relationship Id=\"rId1\" Type=\"" + office
                + "/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
        parts.put("word/_rels/document.xml.rels", rels + "<Relationship Id=\"rId7\" Type=\"" + office
                + "/aFChunk\" Target=\"chunk.html\"/></Relationships>");
        parts.put("word/document.xml", "<?xml version=\"1.0\"?><w:document "
                + "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:r=\"" + office
                + "\"><w:body>" + paragraph("Than bai") + "<w:altChunk r:id=\"rId7\"/></w:body></w:document>");
        parts.put("word/chunk.html", "<html><body background=\"" + imageUrl + "\"><p>chen</p><img src=\""
                + imageUrl + "\" width=\"100\" height=\"100\"></body></html>");
        return Files.write(dir.resolve("alt.docx"), WordFiles.zip(parts));
    }

    private static int images(Path pdf) throws IOException {
        int count = 0;
        try (var document = Loader.loadPDF(pdf.toFile())) {
            for (var page : document.getPages()) {
                for (var name : page.getResources().getXObjectNames()) {
                    if (page.getResources().getXObject(name) instanceof PDImageXObject) count++;
                }
            }
        }
        return count;
    }

    private int convertedImages(Path source, FileKind kind) throws IOException {
        var pdf = converter.toPdf(source, kind);
        try {
            return images(pdf);
        } finally {
            Files.deleteIfExists(pdf);
        }
    }

    @Test
    void altChunkKhongNhungDuocFileCuaMayChu() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");
        var canary = Files.write(dir.resolve("canary.png"), png());

        assertThat(convertedImages(altChunk(canary.toUri().toString()), FileKind.DOCX)).isZero();
    }

    @Test
    void altChunkKhongGoiRaMang() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");

        convertedImages(altChunk(url + "/alt"), FileKind.DOCX);

        assertThat(requests).isEmpty();
    }

    @Test
    void anhLienKetTrongDocKhongGoiRaMang() throws Exception {
        assumeTrue(OfficeConverter.installed(), "Máy chưa cài LibreOffice");
        var odf = "urn:oasis:names:tc:opendocument:xmlns:";
        var flat = Files.writeString(dir.resolve("src.fodt"), "<?xml version=\"1.0\"?><office:document "
                + "xmlns:office=\"" + odf + "office:1.0\" xmlns:text=\"" + odf + "text:1.0\" xmlns:draw=\"" + odf
                + "drawing:1.0\" xmlns:svg=\"" + odf + "svg-compatible:1.0\" "
                + "xmlns:xlink=\"http://www.w3.org/1999/xlink\" office:version=\"1.2\" "
                + "office:mimetype=\"application/vnd.oasis.opendocument.text\"><office:body><office:text>"
                + "<text:p>Xin chao</text:p><text:p><draw:frame svg:width=\"3cm\" svg:height=\"3cm\" "
                + "text:anchor-type=\"as-char\"><draw:image xlink:href=\"" + url + "/doc\" xlink:type=\"simple\"/>"
                + "</draw:frame></text:p></office:text></office:body></office:document>", StandardCharsets.UTF_8);
        var command = Path.of("C:/Program Files/LibreOffice/program/soffice.com");
        var made = new ProcessBuilder(Files.isExecutable(command) ? command.toString() : "soffice",
                "-env:UserInstallation=" + dir.resolve("p").toUri(), "--headless", "--convert-to", "doc:MS Word 97",
                "--outdir", dir.toString(), flat.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        assertThat(made.waitFor(2, TimeUnit.MINUTES)).isTrue();
        requests.clear();

        convertedImages(dir.resolve("src.doc"), FileKind.DOC);

        assertThat(requests).isEmpty();
    }

    @Test
    void odfDoiLotDocxBiTuChoi() throws Exception {
        var parts = new LinkedHashMap<String, String>();
        parts.put("mimetype", "application/vnd.oasis.opendocument.text");
        parts.put("word/document.xml", "<x/>");
        var source = Files.write(dir.resolve("odf.docx"), WordFiles.zip(parts));

        assertThatThrownBy(() -> OfficeConverter.clean(source, dir.resolve("sach.docx")))
                .isInstanceOfSatisfying(PdfProcessingException.class,
                        e -> assertThat(e.getFailure()).isEqualTo(PdfFailure.CORRUPT));
    }

    @Test
    void relsKhongLoThiTuChoi() throws Exception {
        var parts = new LinkedHashMap<String, String>();
        parts.put("word/document.xml", "<x/>");
        parts.put("word/_rels/document.xml.rels", "<Relationships>" + " ".repeat(2 * 1024 * 1024) + "</Relationships>");
        var source = Files.write(dir.resolve("to.docx"), WordFiles.zip(parts));

        assertThatThrownBy(() -> OfficeConverter.clean(source, dir.resolve("sach.docx")))
                .isInstanceOfSatisfying(PdfProcessingException.class,
                        e -> assertThat(e.getFailure()).isEqualTo(PdfFailure.TOO_MUCH_TEXT));
    }
}
