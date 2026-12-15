package com.minimydocs.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalStorageServiceTest {

    @TempDir
    Path temp;

    Path root;
    StorageService storage;

    @BeforeEach
    void setUp() {
        root = temp.resolve("storage");
        storage = new LocalStorageService(root.toString());
    }

    private static InputStream bytes(String text) {
        return new ByteArrayInputStream(text.getBytes());
    }

    private long fileCount() throws IOException {
        if (!Files.exists(temp)) {
            return 0;
        }
        try (var files = Files.walk(temp)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void luuTheoUserIdVaUuidRoiDocLaiDuoc() throws IOException {
        var path = storage.store(7, bytes("%PDF noi dung"));

        assertThat(path).matches("7/[0-9a-f-]{36}\\.pdf");
        assertThat(root.resolve(path)).hasContent("%PDF noi dung");
        assertThat(storage.load(path).getContentAsByteArray()).isEqualTo("%PDF noi dung".getBytes());
    }

    @Test
    void haiLanLuuRaHaiFileKhacNhau() throws IOException {
        assertThat(storage.store(7, bytes("a"))).isNotEqualTo(storage.store(7, bytes("a")));
        assertThat(fileCount()).isEqualTo(2);
    }

    @Test
    void xoaFileVaXoaLaiKhongLoi() {
        var path = storage.store(7, bytes("a"));

        storage.delete(path);
        storage.delete(path);

        assertThat(root.resolve(path)).doesNotExist();
    }

    @Test
    void docFileKhongConThiBaoNotFound() {
        assertThatThrownBy(() -> storage.load("7/khong-co.pdf"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void loiGiuaChungKhongDeLaiFileDoDang() throws IOException {
        var broken = new InputStream() {
            int sent;

            @Override
            public int read() throws IOException {
                if (sent++ < 10) {
                    return 'a';
                }
                throw new IOException("đứt kết nối");
            }
        };

        assertThatThrownBy(() -> storage.store(7, broken)).isInstanceOf(UncheckedIOException.class);
        assertThat(fileCount()).isZero();
    }

    @Test
    void chanDuongDanRaNgoaiThuMucLuuTru() throws IOException {
        var outside = Files.writeString(temp.resolve("bi-mat.txt"), "x");
        for (var path : new String[] {"../bi-mat.txt", "7/../../bi-mat.txt", outside.toString(), ""}) {
            assertThatThrownBy(() -> storage.load(path)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> storage.delete(path)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(outside).exists();
    }

    @Test
    void luuVoiDuoiTuyChonVaTuChoiDuoiLa() throws IOException {
        var path = storage.store(7, bytes("png"), "png");

        assertThat(path).matches("7/[0-9a-f-]{36}\\.png");
        assertThat(Files.readString(root.resolve(path))).isEqualTo("png");
        for (var bad : new String[] {"", "../x", "p/ng", "PNG", "a.b"}) {
            assertThatThrownBy(() -> storage.store(7, bytes("x"), bad))
                    .as(bad).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
