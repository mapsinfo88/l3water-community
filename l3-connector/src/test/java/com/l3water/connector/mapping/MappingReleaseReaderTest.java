package com.l3water.connector.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MappingReleaseReaderTest {

    private static final String ID = "demo-work-order";
    private static final String YAML = """
            schemaVersion: "1.0"
            kind: mapping
            id: demo-work-order
            version: 1
            source:
              datasource: demo
              table: work_order
            projection:
              - { column: "t.*" }
            """;

    @TempDir
    Path temp;

    @Test
    void missingPointerReturnsEmpty() throws IOException {
        assertTrue(MappingReleaseReader.readActive(temp, ID).isEmpty());
    }

    @Test
    void validPointerAndYamlAreVerified() throws Exception {
        MappingRelease expected = publish(YAML, 1, "release-1", "PUBLISH");

        MappingRelease actual = MappingReleaseReader.readActive(temp, ID).orElseThrow();

        assertEquals(expected, actual);
        assertEquals(Instant.parse("2026-11-26T00:00:00Z"), actual.publishedAt());
        assertTrue(MappingReleaseReader.verify(temp, actual));
        assertEquals(YAML, MappingReleaseReader.readVerifiedYaml(temp, actual));
    }

    @Test
    void yamlHashMismatchIsRejected() throws Exception {
        MappingRelease release = publish(YAML, 1, "release-1", "PUBLISH");
        Files.writeString(payload(), YAML + "# changed\n", StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
        assertFalse(MappingReleaseReader.verify(temp, release));
    }

    @Test
    void internalIdTamperingIsRejectedEvenWhenHashMatchesPointer() throws Exception {
        String tampered = YAML.replace("id: demo-work-order", "id: another-mapping");
        MappingRelease release = publish(tampered, 1, "release-1", "PUBLISH");

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
        assertFalse(MappingReleaseReader.verify(temp, release));
    }

    @Test
    void internalVersionMismatchIsRejectedEvenWhenHashMatchesPointer() throws Exception {
        String tampered = YAML.replace("version: 1", "version: 2");
        MappingRelease release = publish(tampered, 1, "release-1", "PUBLISH");

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
        assertFalse(MappingReleaseReader.verify(temp, release));
    }

    @Test
    void pathTraversalIsRejectedBeforeReadingOutsidePointer() throws IOException {
        Path outside = Files.createDirectories(temp.resolve("outside"));
        Files.writeString(outside.resolve("active.json"), "{}");
        Files.writeString(outside.resolve("yaml.yaml"), YAML.replace(ID, "yaml"));

        assertThrows(IllegalArgumentException.class,
                () -> MappingReleaseReader.readActive(temp, "../outside"));
        assertThrows(IllegalArgumentException.class,
                () -> MappingReleaseReader.readActive(temp, "..\\outside"));
        assertThrows(IllegalArgumentException.class,
                () -> MappingReleaseReader.readActive(temp, "."));
    }

    @Test
    void symbolicLinksInsideMappingDirectoryAreRejected() throws Exception {
        MappingRelease release = publish(YAML, 1, "release-1", "PUBLISH");
        Path outside = Files.createDirectories(temp.resolve("outside"));
        Path linkedRoot = Files.createDirectories(temp.resolve("linked"));
        Path outsideYaml = outside.resolve("release-1.yaml");
        Files.move(payload(), outsideYaml);
        Path linkedPayload = linkedRoot.resolve(".releases").resolve(ID).resolve("release-1.yaml");
        Files.createDirectories(linkedPayload.getParent());
        createSymbolicLinkOrSkip(linkedPayload, outsideYaml);

        assertThrows(IllegalArgumentException.class,
                () -> MappingReleaseReader.readVerifiedYaml(linkedRoot, release));
        assertFalse(MappingReleaseReader.verify(linkedRoot, release));

        Path outsidePointer = outside.resolve("active.json");
        Files.move(pointer(), outsidePointer);
        Files.createDirectories(linkedRoot.resolve(".releases").resolve(ID));
        createSymbolicLinkOrSkip(linkedRoot.resolve(".releases").resolve(ID).resolve("active.json"),
                outsidePointer);
        assertThrows(IllegalArgumentException.class,
                () -> MappingReleaseReader.readActive(linkedRoot, ID));
    }

    @Test
    void missingImmutablePayloadDoesNotFallBackToActiveYaml() throws Exception {
        MappingRelease release = publish(YAML, 1, "release-1", "PUBLISH");
        Files.delete(payload());

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
        assertFalse(MappingReleaseReader.verify(temp, release));
    }

    @Test
    void releaseIdTraversalIsRejected() throws Exception {
        publish(YAML, 1, "release-1", "PUBLISH");
        String pointerText = Files.readString(pointer(), StandardCharsets.UTF_8)
                .replace("release-1", "../../outside");
        Files.writeString(pointer(), pointerText, StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
    }

    @Test
    void incompleteOrInvalidMetadataIsRejected() throws Exception {
        Files.writeString(temp.resolve(ID + ".yaml"), YAML, StandardCharsets.UTF_8);
        Path pointer = pointer();
        Files.createDirectories(pointer.getParent());
        Files.writeString(pointer, """
                {"mappingId":"demo-work-order","version":1,"sha256":"%s",
                 "releaseId":"release-1","action":"DELETE","publishedAt":"2026-11-26T00:00:00Z",
                 "publishedBy":"tester","expectedActiveVersion":0,"state":"COMMITTED"}
                """.formatted(sha256(YAML)));

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
    }

    @Test
    void preparedPointerIsNotConsumable() throws Exception {
        publish(YAML, 1, "release-1", "PUBLISH");
        String pointerText = Files.readString(pointer(), StandardCharsets.UTF_8)
                .replace("\"COMMITTED\"", "\"PREPARED\"");
        Files.writeString(pointer(), pointerText, StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> MappingReleaseReader.readActive(temp, ID));
    }

    private static void createSymbolicLinkOrSkip(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            assumeTrue(false, "当前平台不支持创建符号链接");
        }
    }

    private MappingRelease publish(String yaml, int version, String releaseId, String action)
            throws Exception {
        Files.writeString(temp.resolve(ID + ".yaml"), yaml, StandardCharsets.UTF_8);
        Path pointer = pointer();
        Files.createDirectories(pointer.getParent());
        Files.writeString(pointer.getParent().resolve(releaseId + ".yaml"), yaml, StandardCharsets.UTF_8);
        Files.writeString(pointer, """
                {
                  "mappingId": "%s",
                  "version": %d,
                  "sha256": "%s",
                  "releaseId": "%s",
                  "action": "%s",
                  "publishedAt": "2026-11-26T00:00:00Z",
                  "publishedBy": "tester",
                  "expectedActiveVersion": 0,
                  "state": "COMMITTED"
                }
                """.formatted(ID, version, sha256(yaml), releaseId, action), StandardCharsets.UTF_8);
        return new MappingRelease(ID, version, sha256(yaml), releaseId, action,
                Instant.parse("2026-11-26T00:00:00Z"), "tester");
    }

    private Path payload() {
        return temp.resolve(".releases").resolve(ID).resolve("release-1.yaml");
    }

    private Path pointer() {
        return temp.resolve(".releases").resolve(ID).resolve("active.json");
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
