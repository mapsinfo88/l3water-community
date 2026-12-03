package com.l3water.security.jwt;

import java.util.LinkedHashMap;
import java.util.Map;

public final class JsonMini {

    private JsonMini() {
    }

    public static Map<String, Object> parse(String json) {
        if (json == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        int i = 0;
        int n = json.length();
        while (i < n) {
            char c = json.charAt(i);
            if (c != '"') {
                i++;
                continue;
            }
            int keyEnd = json.indexOf('"', i + 1);
            if (keyEnd < 0) {
                return null;
            }
            String key = json.substring(i + 1, keyEnd);
            int colon = json.indexOf(':', keyEnd + 1);
            if (colon < 0) {
                return null;
            }
            int j = colon + 1;
            while (j < n && json.charAt(j) == ' ') {
                j++;
            }
            if (j < n && json.charAt(j) == '"') {
                int valEnd = json.indexOf('"', j + 1);
                if (valEnd < 0) {
                    return null;
                }
                out.put(key, json.substring(j + 1, valEnd));
                i = valEnd + 1;
            } else {
                int valEnd = j;
                while (valEnd < n && ",}".indexOf(json.charAt(valEnd)) < 0) {
                    valEnd++;
                }
                String num = json.substring(j, valEnd).trim();
                try {
                    out.put(key, Long.parseLong(num));
                } catch (NumberFormatException e) {
                    return null;
                }
                i = valEnd;
            }
        }
        return out;
    }
}
