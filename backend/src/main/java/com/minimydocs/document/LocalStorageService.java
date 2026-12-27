package com.minimydocs.document;

import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/** Lưu trên ổ đĩa, dưới thư mục app.storage.dir. */
@Service
public class LocalStorageService implements StorageService {

    private static final Pattern EXTENSION = Pattern.compile("[a-z0-9]{1,10}");

    private final Path root;

    // Nhận String: để Spring tự đổi sang Path thì đường dẫn "../storage" bị Tomcat hiểu nhầm và từ chối
    public LocalStorageService(@Value("${app.storage.dir}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public String store(long userId, InputStream content, String extension) {
        if (!EXTENSION.matcher(extension).matches()) {
            throw new IllegalArgumentException("Đuôi file không hợp lệ");
        }
        var path = userId + "/" + UUID.randomUUID() + "." + extension;
        write(path, content);
        return path;
    }

    @Override
    public void write(String path, InputStream content) {
        var target = resolve(path);
        try {
            Files.createDirectories(target.getParent());
            // Ghi ra file tạm rồi đổi tên, để lỗi giữa chừng không để lại file dở dang (NFR-REL-02)
            var temp = Files.createTempFile(target.getParent(), "upload-", ".tmp");
            try {
                Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Resource load(String path) {
        var file = resolve(path);
        if (!Files.isRegularFile(file)) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return new FileSystemResource(file);
    }

    @Override
    public List<String> list(String directory) {
        var dir = resolve(directory);
        if (!Files.isDirectory(dir)) return List.of();
        try (var files = Files.list(dir)) {
            return files.filter(Files::isRegularFile).map(f -> f.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(String path) {
        try {
            Files.deleteIfExists(resolve(path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Không cho đường dẫn thoát ra ngoài thư mục lưu trữ. */
    private Path resolve(String path) {
        var file = root.resolve(path).normalize();
        if (!file.startsWith(root) || file.equals(root)) {
            throw new IllegalArgumentException("Đường dẫn lưu trữ không hợp lệ");
        }
        return file;
    }
}
