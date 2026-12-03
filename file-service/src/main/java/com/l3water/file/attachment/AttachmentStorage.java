package com.l3water.file.attachment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AttachmentStorage {

    public record Stored(String relativePath, String extension, String newFileName) {
    }

    public static final String PREFIX = "/fileUpload/";

    private final Path root;

    public AttachmentStorage(@Value("${l3.file.upload.dir:./fileUpload}") String dir) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
    }

    public Stored save(InputStream in, String originalName) throws IOException {
        Files.createDirectories(root);
        String ext = extensionOf(originalName);
        String newFileName = UUID.randomUUID().toString() + (ext.isEmpty() ? "" : "." + ext);
        Path target = root.resolve(newFileName).normalize();
        if (!target.startsWith(root)) {
            throw new IOException("解析出的文件路径越界：" + newFileName);
        }
        try (in) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return new Stored(PREFIX + newFileName, ext, newFileName);
    }

    public Stored saveForBatch(InputStream in, String originalName, String batchNum) throws IOException {
        String safeBatch = batchNum == null || batchNum.isBlank()
                ? DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(java.time.LocalDateTime.now())
                : batchNum.trim().replaceAll("[^0-9A-Za-z_-]", "_");
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        Path dir = root.resolve(datePath).resolve(safeBatch).normalize();
        if (!dir.startsWith(root) || dir.equals(root)) {
            throw new IOException("批次号非法：" + batchNum);
        }
        Files.createDirectories(dir);

        String name = safeName(originalName);
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(dir)) {
            throw new IOException("解析出的文件路径越界：" + name);
        }
        if (Files.exists(target)) {
            String ext = extensionOf(name);
            String base = ext.isEmpty() ? name : name.substring(0, name.length() - ext.length() - 1);
            name = base + "_" + UUID.randomUUID().toString().substring(0, 8)
                    + (ext.isEmpty() ? "" : "." + ext);
            target = dir.resolve(name).normalize();
        }
        try (in) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        String relative = PREFIX + datePath + "/" + safeBatch + "/" + name;
        return new Stored(relative, extensionOf(name), name);
    }

    private static String safeName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "file";
        }
        String base = Paths.get(originalName.replace('\\', '/')).getFileName().toString();
        base = base.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
        if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
            return "file";
        }
        return base;
    }

    public Path resolveSecure(String relativePath) {
        if (relativePath == null || !relativePath.startsWith(PREFIX)) {
            throw new IllegalArgumentException("路径必须以 " + PREFIX + " 开头");
        }
        Path p = root.resolve(relativePath.substring(PREFIX.length())).normalize();
        if (!p.startsWith(root) || p.equals(root)) {
            throw new IllegalArgumentException("非法路径");
        }
        return p;
    }

    public boolean delete(String relativePath) throws IOException {
        Path p = resolveSecure(relativePath);
        return Files.isRegularFile(p) && Files.deleteIfExists(p);
    }

    public Path fileOf(String relativePath) {
        Path p = resolveSecure(relativePath);
        return Files.isRegularFile(p) ? p : null;
    }

    public static String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1);
    }
}
