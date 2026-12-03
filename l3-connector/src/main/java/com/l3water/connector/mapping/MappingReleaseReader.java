package com.l3water.connector.mapping;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SecureDirectoryStream;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

public final class MappingReleaseReader {

    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern RELEASE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Logger log = Logger.getLogger(MappingReleaseReader.class.getName());
    private static final AtomicBoolean fallbackWarned = new AtomicBoolean();

    private MappingReleaseReader() {
    }

    public static Optional<MappingRelease> readActive(Path mappingDir, String mappingId)
            throws IOException {
        Path root = rootOf(mappingDir);
        checkId(mappingId);
        Path pointer = safePath(root, root.resolve(".releases").resolve(mappingId).resolve("active.json"));
        if (Files.notExists(pointer, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }

        MappingRelease release = parseRelease(decodeUtf8(readRegularBytes(root, pointer)));
        if (!mappingId.equals(release.mappingId())) {
            throw new IllegalArgumentException("活动指针 mappingId 与请求不一致");
        }

        readVerifiedYaml(root, release);
        return Optional.of(release);
    }

    public static String readVerifiedYaml(Path mappingDir, MappingRelease release)
            throws IOException {
        Path root = rootOf(mappingDir);
        validateRelease(release);
        Path payload = safePath(root, root.resolve(".releases").resolve(release.mappingId())
                .resolve(release.releaseId() + ".yaml"));
        byte[] bytes = readRegularBytes(root, payload);
        String actualHash = sha256(bytes);
        if (!actualHash.equals(release.sha256())) {
            throw new IllegalArgumentException("活动映射 SHA-256 与发布指针不一致");
        }
        String yamlText = decodeUtf8(bytes);
        Object parsed = parseYaml(yamlText);
        if (!(parsed instanceof Map<?, ?> map)
                || !(map.get("id") instanceof String internalId)
                || !internalId.equals(release.mappingId())) {
            throw new IllegalArgumentException("活动映射内部 id 与发布指针不一致");
        }
        if (!(map.get("version") instanceof Integer internalVersion)
                || internalVersion != release.version()) {
            throw new IllegalArgumentException("活动映射内部 version 与发布指针不一致");
        }
        return yamlText;
    }

    public static boolean verify(Path mappingDir, MappingRelease release) {
        try {
            readVerifiedYaml(mappingDir, release);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static MappingRelease parseRelease(String text) {
        Object parsed = parseYaml(text);
        Set<String> fields = Set.of("mappingId", "version", "sha256", "releaseId",
                "action", "publishedAt", "publishedBy", "expectedActiveVersion", "state");
        if (!(parsed instanceof Map<?, ?> map)
                || map.size() != fields.size()
                || !fields.equals(map.keySet())
                || !"COMMITTED".equals(map.get("state"))
                || !(map.get("expectedActiveVersion") instanceof Integer expected)
                || expected < 0) {
            throw new IllegalArgumentException("活动指针必须是完整的 COMMITTED 发布记录");
        }
        String mappingId = requiredString(map, "mappingId");
        Object rawVersion = map.get("version");
        if (!(rawVersion instanceof Integer version) || version <= 0) {
            throw new IllegalArgumentException("活动指针 version 必须为正整数");
        }
        String sha256 = requiredString(map, "sha256");
        if (!SHA256.matcher(sha256).matches()) {
            throw new IllegalArgumentException("活动指针 sha256 格式非法");
        }
        String releaseId = requiredString(map, "releaseId");
        String action = requiredString(map, "action");
        if (!"PUBLISH".equals(action) && !"ROLLBACK".equals(action)) {
            throw new IllegalArgumentException("活动指针 action 必须为 PUBLISH 或 ROLLBACK");
        }
        String publishedAt = requiredString(map, "publishedAt");
        Instant instant;
        try {
            instant = Instant.parse(publishedAt);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("活动指针 publishedAt 必须是 ISO Instant", e);
        }
        String publishedBy = requiredString(map, "publishedBy");
        MappingRelease release = new MappingRelease(mappingId, version, sha256, releaseId,
                action, instant, publishedBy);
        validateRelease(release);
        return release;
    }

    private static void validateRelease(MappingRelease release) {
        if (release == null) {
            throw new IllegalArgumentException("发布元数据为空");
        }
        checkId(release.mappingId());
        if (release.version() <= 0) {
            throw new IllegalArgumentException("发布 version 必须为正整数");
        }
        if (release.sha256() == null || !SHA256.matcher(release.sha256()).matches()) {
            throw new IllegalArgumentException("发布 sha256 格式非法");
        }
        if (release.releaseId() == null || !RELEASE_ID.matcher(release.releaseId()).matches()) {
            throw new IllegalArgumentException("发布 releaseId 格式非法");
        }
        if (!"PUBLISH".equals(release.action()) && !"ROLLBACK".equals(release.action())) {
            throw new IllegalArgumentException("发布 action 必须为 PUBLISH 或 ROLLBACK");
        }
        if (release.publishedAt() == null || release.publishedBy() == null
                || release.publishedBy().isBlank()) {
            throw new IllegalArgumentException("发布 publishedAt/publishedBy 不能为空");
        }
    }

    private static Object parseYaml(String text) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try {
            return new Yaml(new SafeConstructor(options)).load(text);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("发布文件 YAML/JSON 解析失败", e);
        }
    }

    private static String requiredString(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String string) || string.isBlank()) {
            throw new IllegalArgumentException("活动指针缺少有效字段: " + key);
        }
        return string;
    }

    private static Path rootOf(Path mappingDir) {
        if (mappingDir == null) {
            throw new IllegalArgumentException("映射目录不能为空");
        }
        Path root = mappingDir.toAbsolutePath().normalize();
        if (Files.isSymbolicLink(root)
                || (Files.exists(root) && !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))) {
            throw new IllegalArgumentException("映射根目录不允许是符号链接或非目录");
        }
        return root;
    }

    private static byte[] readRegularBytes(Path root, Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("发布文件不是普通文件：" + file.getFileName());
        }
        Path relative = root.relativize(file);
        try (DirectoryStream<Path> rootStream = Files.newDirectoryStream(root)) {
            if (rootStream instanceof SecureDirectoryStream<Path> secureRoot) {
                return readFromDirectory(secureRoot, relative);
            }
        } catch (UnsupportedOperationException e) {
            if (fallbackWarned.compareAndSet(false, true)) {
                log.warning("当前文件系统不支持安全目录句柄，改用文件元数据复核；必须限制映射根仅服务账号可写");
            }
        }
        if (fallbackWarned.compareAndSet(false, true)) {
            log.warning("当前文件系统不支持安全目录句柄，改用文件元数据复核；必须限制映射根仅服务账号可写");
        }
        return readWithMetadataCheck(file);
    }

    private static byte[] readWithMetadataCheck(Path file) throws IOException {
        BasicFileAttributes before = Files.readAttributes(
                file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!before.isRegularFile()) {
            throw new IOException("发布文件不是普通文件：" + file.getFileName());
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (var channel = Files.newByteChannel(
                file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
             var input = Channels.newInputStream(channel)) {
            input.transferTo(output);
        }
        BasicFileAttributes after = Files.readAttributes(
                file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!after.isRegularFile()
                || (before.fileKey() != null && !before.fileKey().equals(after.fileKey()))
                || before.size() != after.size()
                || !before.creationTime().equals(after.creationTime())
                || !before.lastModifiedTime().equals(after.lastModifiedTime())) {
            throw new IOException("发布文件读取期间发生变化：" + file.getFileName());
        }
        return output.toByteArray();
    }

    private static byte[] readFromDirectory(SecureDirectoryStream<Path> directory, Path relative)
            throws IOException {
        if (relative.getNameCount() == 0) {
            throw new IOException("发布文件路径为空");
        }
        Path name = relative.getName(0);
        if (relative.getNameCount() == 1) {
            try (var channel = directory.newByteChannel(name,
                    Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
                 var input = Channels.newInputStream(channel)) {
                return input.readAllBytes();
            }
        }
        try (DirectoryStream<Path> child = directory.newDirectoryStream(name)) {
            if (!(child instanceof SecureDirectoryStream<Path> secureChild)) {
                throw new IOException("当前文件系统不支持安全目录句柄");
            }
            return readFromDirectory(secureChild, relative.subpath(1, relative.getNameCount()));
        }
    }

    private static Path safePath(Path root, Path target) {
        Path normalized = target.toAbsolutePath().normalize();
        if (!normalized.startsWith(root)) {
            throw new IllegalArgumentException("发布文件路径越出配置目录");
        }
        Path current = root;
        for (Path part : root.relativize(normalized)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) {
                throw new IllegalArgumentException("发布文件路径不允许经过符号链接");
            }
        }
        return normalized;
    }

    private static void checkId(String mappingId) {
        if (mappingId == null || !SAFE_ID.matcher(mappingId).matches()) {
            throw new IllegalArgumentException("映射 id 非法：只允许字母、数字、下划线、连字符（1~64 位）");
        }
    }

    private static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("发布文件不是有效 UTF-8", e);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", e);
        }
    }
}
