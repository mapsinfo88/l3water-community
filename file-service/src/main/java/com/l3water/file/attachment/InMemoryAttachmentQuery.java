package com.l3water.file.attachment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryAttachmentQuery {

    @Bean
    public AttachmentQueryPort inMemoryAttachmentQueryPort() {
        return new Impl();
    }

    static class Impl implements AttachmentQueryPort {

        private final Map<Long, Map<String, Object>> rows = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong(100);

        Impl() {
            put(1, 7727, "JSPOINT", "a.png", null, "/fileUpload/e9cd.png", "png",
                    date("2016-08-12"));
            put(2, 949, "JSLINE", "dtwpc.dat", null, "/fileUpload/f125.dat", "dat",
                    date("2016-08-19"));
        }

        private static long date(String s) {
            return java.sql.Date.valueOf(s).getTime();
        }

        private synchronized void put(long id, int objectid, String layerName, String fname,
                String types, String stortPath, String extension, Long uploaddate) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("objectid", objectid);
            m.put("layerName", layerName);
            m.put("fname", fname);
            m.put("types", types);
            m.put("stortPath", stortPath);
            m.put("extension", extension);
            m.put("uploaddate", uploaddate);
            rows.put(id, m);
        }

        @Override
        public synchronized int insert(int objectid, String layerName, String fname, String types,
                String stortPath, String extension, java.sql.Date uploaddate) {
            put(seq.incrementAndGet(), objectid, layerName, fname, types, stortPath, extension,
                    uploaddate == null ? null : Long.valueOf(uploaddate.getTime()));
            return 1;
        }

        @Override
        public synchronized List<Map<String, Object>> selectByObjectidAndLayerName(int objectid, String layerName) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : rows.values()) {
                if ((int) r.get("objectid") == objectid && layerName.equals(r.get("layerName"))) {
                    out.add(new LinkedHashMap<>(r));
                }
            }
            return out;
        }

        @Override
        public synchronized Optional<Map<String, Object>> findById(long id) {
            return Optional.ofNullable(rows.get(id)).map(LinkedHashMap::new);
        }

        @Override
        public synchronized Optional<Map<String, Object>> findByPath(String stortPath) {
            return rows.values().stream()
                    .filter(row -> stortPath.equals(row.get("stortPath")))
                    .findFirst()
                    .map(LinkedHashMap::new);
        }

        @Override
        public synchronized int deleteById(long id) {
            return rows.remove(id) == null ? 0 : 1;
        }
    }
}
