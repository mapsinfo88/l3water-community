package com.l3water.metadata.form;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.yaml.snakeyaml.Yaml;

public final class LegacyFormUrlIndex {

    private static final String DEFAULT_RESOURCE = "form-schema/legacy-url.yaml";

    private final Map<String, String> byPath;

    public LegacyFormUrlIndex(Map<String, String> urlToFormId) {
        Map<String, String> m = new LinkedHashMap<>();
        if (urlToFormId != null) {
            for (Map.Entry<String, String> e : urlToFormId.entrySet()) {
                m.put(normalize(e.getKey()), e.getValue());
            }
        }
        this.byPath = m;
    }

    public static LegacyFormUrlIndex fromClasspath() {
        return fromClasspath(DEFAULT_RESOURCE);
    }

    public static LegacyFormUrlIndex fromClasspath(String resource) {
        try (InputStream in = LegacyFormUrlIndex.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                return new LegacyFormUrlIndex(Map.of());
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Object root = new Yaml().load(text);
            if (!(root instanceof Map<?, ?> map)) {
                return new LegacyFormUrlIndex(Map.of());
            }
            Map<String, String> m = new LinkedHashMap<>();
            if (map.get("urls") instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> e)) {
                        continue;
                    }
                    Object url = e.get("url");
                    Object formId = e.get("formId");
                    if (url != null && formId != null) {
                        m.put(String.valueOf(url), String.valueOf(formId));
                    }
                }
            }
            return new LegacyFormUrlIndex(m);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取 " + resource + " 失败", e);
        }
    }

    public int size() {
        return byPath.size();
    }

    public String formIdOf(String url) {
        if (url == null || url.isBlank() || byPath.isEmpty()) {
            return null;
        }
        String path = normalize(url);
        String best = null;
        int bestLen = -1;
        for (Map.Entry<String, String> e : byPath.entrySet()) {
            String key = e.getKey();
            if ((path.equals(key) || path.startsWith(key.endsWith("/") ? key : key + "/"))
                    && key.length() > bestLen) {
                best = e.getValue();
                bestLen = key.length();
            }
        }
        return best;
    }

    private static String normalize(String url) {
        String p = url.trim();
        int q = p.indexOf('?');
        if (q >= 0) {
            p = p.substring(0, q);
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        return p;
    }
}
