package com.l3water.file.attachment;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface AttachmentQueryPort {

    int insert(int objectid, String layerName, String fname, String types,
            String stortPath, String extension, java.sql.Date uploaddate);

    List<Map<String, Object>> selectByObjectidAndLayerName(int objectid, String layerName);

    Optional<Map<String, Object>> findById(long id);

    Optional<Map<String, Object>> findByPath(String stortPath);

    int deleteById(long id);
}
