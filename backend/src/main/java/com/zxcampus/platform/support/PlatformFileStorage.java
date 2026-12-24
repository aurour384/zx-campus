package com.zxcampus.platform.support;

import com.zxcampus.common.api.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** 私有文件存储：数据库只保存存储键，不把目录作为公开静态资源。 */
@Component
public class PlatformFileStorage {

    private static final Pattern STORAGE_KEY = Pattern.compile("[a-f0-9-]{36}");

    private final Path root;

    public PlatformFileStorage(@Value("${platform.file.storage-root:./data/platform-files}") String root) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FILE", "上传文件不能为空");
        }
        String key = UUID.randomUUID().toString();
        try {
            Files.createDirectories(root);
            Path target = root.resolve(key).normalize();
            if (!target.startsWith(root)) {
                throw new IOException("invalid storage path");
            }
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return new StoredFile(key, file.getSize());
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "FILE_STORE_FAILED", "文件保存失败，请稍后重试");
        }
    }

    public Path resolve(String storageKey) {
        if (storageKey == null || !STORAGE_KEY.matcher(storageKey).matches()) {
            throw ApiException.notFound("FILE_NOT_FOUND", "未找到该文件");
        }
        Path path = root.resolve(storageKey).normalize();
        if (!path.startsWith(root) || !Files.isRegularFile(path)) {
            throw ApiException.notFound("FILE_NOT_FOUND", "未找到该文件");
        }
        return path;
    }

    public void deleteQuietly(String storageKey) {
        if (storageKey == null || !STORAGE_KEY.matcher(storageKey).matches()) {
            return;
        }
        try {
            Files.deleteIfExists(root.resolve(storageKey).normalize());
        } catch (IOException ignored) {
            // 失败清理不掩盖原始业务异常；启动后可人工核对私有目录。
        }
    }

    public record StoredFile(String storageKey, long sizeBytes) {
    }
}
