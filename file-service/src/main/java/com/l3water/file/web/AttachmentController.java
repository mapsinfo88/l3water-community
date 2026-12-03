package com.l3water.file.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.l3water.file.attachment.AttachmentAccessService;
import com.l3water.file.attachment.AttachmentQueryPort;
import com.l3water.file.attachment.AttachmentStorage;

@RestController
public class AttachmentController {

    private static final Logger log = LoggerFactory.getLogger(AttachmentController.class);

    private static final int MAX_EXISTS_PATHS = 200;

    private final AttachmentQueryPort query;
    private final AttachmentStorage storage;
    private final AttachmentAccessService access;

    public AttachmentController(AttachmentQueryPort query, AttachmentStorage storage,
            AttachmentAccessService access) {
        this.query = query;
        this.storage = storage;
        this.access = access;
    }

    @PostMapping({"/attachment/baiduUpload", "/attachment/baiduUpload.do", "/attachment/baiduUpload.mvc"})
    public Map<String, Object> baiduUpload(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "FID", required = false) String fid,
            @RequestParam(value = "layerName", required = false) String layerName) {

        if (file == null || file.isEmpty()) {
            return CodeEnvelope.failed("没有选择文件！").toMap();
        }
        if (fid == null || fid.isBlank() || layerName == null || layerName.isBlank()) {
            return CodeEnvelope.failed("没有选择记录！").toMap();
        }
        String[] fids = fid.split(",");
        int[] ids = new int[fids.length];
        for (int i = 0; i < fids.length; i++) {
            try {
                ids[i] = Integer.parseInt(fids[i].trim());
            } catch (NumberFormatException e) {
                return CodeEnvelope.failed("要素ID不合法：" + fids[i]).toMap();
            }
        }
        try {
            AttachmentStorage.Stored stored = storage.save(file.getInputStream(), file.getOriginalFilename());
            Date today = new Date(System.currentTimeMillis());
            for (int objectid : ids) {
                query.insert(objectid, layerName, file.getOriginalFilename(), null,
                        stored.relativePath(), stored.extension(), today);
            }
            log.info("baiduUpload：{} 个要素挂上 {}（{}）", ids.length, file.getOriginalFilename(),
                    stored.relativePath());
            return CodeEnvelope.success(null).toMap();
        } catch (IOException e) {
            log.warn("baiduUpload 落盘失败：{}", e.getMessage());
            return CodeEnvelope.failed("文件保存失败").toMap();
        }
    }

    @PostMapping({"/attachment/upload", "/attachment/upload.do", "/attachment/upload.mvc"})
    public Map<String, Object> upload(
            @RequestParam(value = "excelFile", required = false) MultipartFile excelFile,
            @RequestParam(value = "FID", required = false) Integer fid,
            @RequestParam(value = "batchNum", required = false) String batchNum) {
        if (excelFile == null || excelFile.isEmpty()) {
            return CodeEnvelope.failed("没有选择文件！").toMap();
        }
        if (fid == null || batchNum == null || batchNum.isBlank()) {
            return CodeEnvelope.failed("没有选择记录！").toMap();
        }
        try {
            AttachmentStorage.Stored stored = storage.save(excelFile.getInputStream(),
                    excelFile.getOriginalFilename());
            query.insert(fid, batchNum, excelFile.getOriginalFilename(), null, stored.relativePath(), null, null);
            log.info("upload：批次 {} 挂上 {}（{}）", batchNum, excelFile.getOriginalFilename(),
                    stored.relativePath());
            return CodeEnvelope.success(null).toMap();
        } catch (IOException e) {
            log.warn("upload 落盘失败：{}", e.getMessage());
            return CodeEnvelope.failed("文件保存失败").toMap();
        }
    }

    @PostMapping({"/attachment/mobileUpload", "/attachment/mobileUpload.do", "/attachment/mobileUpload.mvc"})
    public Map<String, Object> mobileUpload(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "batchNum", required = false) String batchNum) {
        if (file == null || file.isEmpty()) {
            return CodeEnvelope.failed("没有选择文件！").toMap();
        }
        String batch = (batchNum == null || batchNum.isBlank())
                ? java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                    .format(java.time.LocalDateTime.now())
                : batchNum.trim();

        if (!batch.matches("[0-9A-Za-z_-]{1,40}")) {
            return CodeEnvelope.failed("batchNum 只允许字母/数字/下划线/中划线且不超过 40 位").toMap();
        }
        try {
            AttachmentStorage.Stored stored = storage.saveForBatch(
                    file.getInputStream(), file.getOriginalFilename(), batch);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("batchNum", batch);
            data.put("fileName", stored.newFileName());
            data.put("path", stored.relativePath());
            log.info("mobileUpload：批次 {} 存下 {}（{}）", batch,
                    file.getOriginalFilename(), stored.relativePath());
            return CodeEnvelope.success(data).toMap();
        } catch (IOException e) {
            log.warn("mobileUpload 落盘失败：{}", e.getMessage());
            return CodeEnvelope.failed("文件保存失败").toMap();
        }
    }

    @org.springframework.web.bind.annotation.RequestMapping({
            "/attachment/selectByObjectidAndLayerName",
            "/attachment/selectByObjectidAndLayerName.do",
            "/attachment/selectByObjectidAndLayerName.mvc"})
    public Map<String, Object> selectByObjectidAndLayerName(
            @RequestParam(value = "objectid", required = false) Integer objectid,
            @RequestParam(value = "layerName", required = false) String layerName) {
        if (objectid == null || layerName == null || layerName.isBlank()) {
            return CodeEnvelope.failed("参数缺失：objectid / layerName").toMap();
        }
        return CodeEnvelope.success(query.selectByObjectidAndLayerName(objectid, layerName)).toMap();
    }

    @PostMapping({"/attachment/deleteByPrimaryKey", "/attachment/deleteByPrimaryKey.do",
            "/attachment/deleteByPrimaryKey.mvc"})
    public Map<String, Object> deleteByPrimaryKey(
            @RequestParam(value = "id", required = false) Long id) {
        if (id == null) {
            return CodeEnvelope.failed("参数缺失：id").toMap();
        }
        String storedPath = query.findById(id)
                .map(row -> row.get("stortPath"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .orElse(null);
        int rows = query.deleteById(id);
        if (rows == 1 && storedPath != null && !storedPath.isBlank()) {
            try {
                boolean gone = storage.delete(storedPath);
                if (!gone) {
                    log.info("deleteByPrimaryKey：文件不存在或已删除 {}", storedPath);
                }
            } catch (IOException | IllegalArgumentException e) {
                log.warn("deleteByPrimaryKey：物理文件删除失败 {}", e.getMessage());
            }
        }
        return CodeEnvelope.success(null).toMap();
    }

    @GetMapping({"/attachment/exists", "/attachment/exists.do", "/attachment/exists.mvc"})
    public Map<String, Object> exists(@RequestParam(value = "paths", required = false) String paths) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (paths == null || paths.isBlank()) {
            return CodeEnvelope.success(data).toMap();
        }
        String[] arr = paths.split("\\|");
        int limit = Math.min(arr.length, MAX_EXISTS_PATHS);
        for (int i = 0; i < limit; i++) {
            String key = arr[i] == null ? "" : arr[i].trim();
            if (key.isEmpty() || data.containsKey(key)) {
                continue;
            }
            boolean exists;
            try {
                exists = storage.fileOf(key) != null;
            } catch (IllegalArgumentException e) {
                exists = false;
            }
            data.put(key, exists);
        }
        if (arr.length > limit) {
            log.info("attachment/exists：入参 {} 条，超过上限 {}，其余未探测", arr.length, limit);
        }
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping({"/attachment/download", "/attachment/download.do", "/attachment/download.mvc"})
    public ResponseEntity<Object> download(
            @RequestParam("path") String path,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String range,
            HttpServletRequest request) {
        Path file;
        try {
            file = storage.fileOf(path);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(CodeEnvelope.failed("非法文件路径").toMap());
        }
        try {
            if (!access.canRead(path, request)) {
                if (!access.registered(path)) {
                    return ResponseEntity.status(404)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(CodeEnvelope.failed("文件不存在").toMap());
                }
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(CodeEnvelope.failed("无权读取该附件").toMap());
            }
        } catch (DataAccessException e) {
            log.error("附件下载授权查询失败", e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(CodeEnvelope.failed("附件授权服务暂不可用").toMap());
        }
        if (file == null) {
            return ResponseEntity.status(404)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(CodeEnvelope.failed("文件不存在").toMap());
        }

        String name = file.getFileName().toString();

        String ext = AttachmentStorage.extensionOf(name).toLowerCase(java.util.Locale.ROOT);
        MediaType media = mediaTypeOf(ext);

        boolean inline = !MediaType.APPLICATION_OCTET_STREAM.equals(media);
        String disposition = (inline ? "inline" : "attachment")
                + "; filename*=UTF-8''"
                + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8);

        if (range != null && !range.isBlank()) {
            long size;
            try {
                size = Files.size(file);
            } catch (IOException e) {
                return ResponseEntity.status(404)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(CodeEnvelope.failed("文件不存在").toMap());
            }
            long[] bounds = parseSingleRange(range, size);
            if (bounds != null && bounds[0] >= size) {

                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + size)
                        .build();
            }

            boolean partial = bounds != null && bounds[1] >= bounds[0];
            long start = partial ? bounds[0] : 0;
            long count = partial ? bounds[1] - start + 1 : size;
            if (count <= Integer.MAX_VALUE) {
                try (InputStream in = Files.newInputStream(file)) {
                    in.skipNBytes(start);
                    byte[] body = in.readNBytes((int) count);
                    if (partial && body.length == 0) {
                        return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                                .header(HttpHeaders.CONTENT_RANGE, "bytes */" + size)
                                .build();
                    }
                    ResponseEntity.BodyBuilder rb = ResponseEntity
                            .status(partial ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK)
                            .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                            .contentType(media)
                            .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                            .contentLength(body.length);
                    if (partial) {
                        rb.header(HttpHeaders.CONTENT_RANGE,
                                "bytes " + start + "-" + (start + body.length - 1) + "/" + size);
                    }
                    return rb.body(body);
                } catch (IOException e) {
                    return ResponseEntity.status(404)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(CodeEnvelope.failed("文件不存在").toMap());
                }
            }

        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(media)
                .body(new FileSystemResource(file));
    }

    private static MediaType mediaTypeOf(String ext) {
        return switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "gif" -> MediaType.IMAGE_GIF;
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            case "bmp" -> MediaType.valueOf("image/bmp");
            case "webp" -> MediaType.valueOf("image/webp");
            case "mp4" -> MediaType.valueOf("video/mp4");
            case "webm" -> MediaType.valueOf("video/webm");
            case "ogg" -> MediaType.valueOf("video/ogg");
            case "mov" -> MediaType.valueOf("video/quicktime");
            case "pdf" -> MediaType.APPLICATION_PDF;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
    }

    private static long[] parseSingleRange(String range, long size) {
        String v = range.trim();
        if (!v.startsWith("bytes=")) {
            return null;
        }
        String spec = v.substring("bytes=".length()).trim();
        if (spec.indexOf(',') >= 0) {
            return null;
        }
        int dash = spec.indexOf('-');
        if (dash < 0) {
            return null;
        }
        String left = spec.substring(0, dash).trim();
        String right = spec.substring(dash + 1).trim();
        try {
            long start;
            long end;
            if (left.isEmpty()) {
                if (right.isEmpty()) {
                    return null;
                }
                long suffix = Long.parseLong(right);
                if (suffix <= 0) {
                    return null;
                }
                start = Math.max(0, size - suffix);
                end = size - 1;
            } else {
                start = Long.parseLong(left);
                if (start < 0) {
                    return null;
                }
                end = right.isEmpty() ? size - 1 : Math.min(Long.parseLong(right), size - 1);
            }
            return new long[]{start, end};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
