package com.l3water.authportal.auth;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final String HS256 = "HmacSHA256";
    private static final String HEADER_B64 = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
    private static final java.security.SecureRandom SECURE_RANDOM = new java.security.SecureRandom();

    private final byte[] secret;
    private final long ttlSeconds;
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

    private final DbTokenRevocationStore sharedRevocation;

    public JwtService(@Value("${auth.jwt.secret:}") String secret,
                      @Value("${auth.jwt.ttl-seconds:43200}") long ttlSeconds,
                      org.springframework.beans.factory.ObjectProvider<DbTokenRevocationStore> sharedRevocation) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 16) {
            throw new IllegalStateException(
                    "auth.jwt.secret must be at least 16 bytes; configure via env L3_JWT_SECRET");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = ttlSeconds;
        this.sharedRevocation = sharedRevocation.getIfAvailable();
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }

    public String revocationStoreName() {
        return sharedRevocation != null ? "sjspipe.sys_token_revoke" : "in-process";
    }

    public String issue(String userId, String userName, List<String> permissions) {
        return issue(userId, userName, permissions, ttlSeconds);
    }

    public String issueForMenuLookup(String userId, String userName) {
        return issue(userId, userName, List.of(), 30);
    }

    private String issue(String userId, String userName, List<String> permissions, long lifetimeSeconds) {
        long now = Instant.now().getEpochSecond();
        String jti = Long.toHexString(SECURE_RANDOM.nextLong()) + Long.toHexString(System.nanoTime());
        String payload = base64Url("{\"sub\":\"" + escape(userId) + "\",\"name\":\"" + escape(userName)
                + "\",\"jti\":\"" + jti + "\",\"iat\":" + now + ",\"exp\":" + (now + lifetimeSeconds)
                + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\",\"perms\":\""
                + escape(permissions == null ? "" : String.join(",", permissions)) + "\"}");
        String signingInput = HEADER_B64 + "." + payload;
        return signingInput + "." + base64Url(hmac(signingInput));
    }

    public Map<String, Object> parse(String token) {
        if (token == null || revoked.containsKey(token)) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !HEADER_B64.equals(parts[0])) {
            return null;
        }
        byte[] expected = hmac(parts[0] + "." + parts[1]);
        if (!MessageDigest.isEqual(expected, fromBase64Url(parts[2]))) {
            return null;
        }
        Map<String, Object> claims = JsonMini.parse(new String(fromBase64Url(parts[1]), StandardCharsets.UTF_8));
        if (claims == null) {
            return null;
        }
        Object exp = claims.get("exp");
        if (!(exp instanceof Number n) || n.longValue() < Instant.now().getEpochSecond()
                || !"l3-auth-portal".equals(claims.get("iss"))
                || !"l3-services".equals(claims.get("aud"))) {
            return null;
        }
        return claims;
    }

    public void revoke(String token) {
        Map<String, Object> claims = parseIgnoringRevocation(token);
        if (claims == null) {
            return;
        }
        revoked.put(token, Instant.now().getEpochSecond());
        if (sharedRevocation != null) {
            Object jti = claims.get("jti");
            Object exp = claims.get("exp");
            if (jti instanceof String j && exp instanceof Number e) {
                sharedRevocation.revoke(j, e.longValue());
            }
        }
    }

    private Map<String, Object> parseIgnoringRevocation(String token) {
        if (token == null) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !HEADER_B64.equals(parts[0])) {
            return null;
        }
        byte[] expected = hmac(parts[0] + "." + parts[1]);
        if (!MessageDigest.isEqual(expected, fromBase64Url(parts[2]))) {
            return null;
        }
        Map<String, Object> claims = JsonMini.parse(new String(fromBase64Url(parts[1]), StandardCharsets.UTF_8));
        if (claims == null) {
            return null;
        }
        Object exp = claims.get("exp");
        if (!(exp instanceof Number n) || n.longValue() < Instant.now().getEpochSecond()
                || !"l3-auth-portal".equals(claims.get("iss"))
                || !"l3-services".equals(claims.get("aud"))) {
            return null;
        }
        return claims;
    }

    private byte[] hmac(String input) {
        try {
            Mac mac = Mac.getInstance(HS256);
            mac.init(new SecretKeySpec(secret, HS256));
            return mac.doFinal(input.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HS256 unavailable", e);
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String base64Url(String s) {
        return base64Url(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String base64Url(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static byte[] fromBase64Url(String s) {
        return Base64.getUrlDecoder().decode(s);
    }

    static final class JsonMini {
        private JsonMini() {
        }

        static Map<String, Object> parse(String json) {
            Map<String, Object> out = new java.util.LinkedHashMap<>();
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
}
