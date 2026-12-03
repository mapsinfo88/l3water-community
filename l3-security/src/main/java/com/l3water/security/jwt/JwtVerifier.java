package com.l3water.security.jwt;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class JwtVerifier {

    private static final String HS256 = "HmacSHA256";
    private static final String HEADER_B64 =
            Base64.getUrlEncoder().withoutPadding()
                    .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private static final String ISSUER = "l3-auth-portal";
    private static final String AUDIENCE = "l3-services";

    private final byte[] secret;

    private final RevocationStore revocationStore;

    public JwtVerifier(String secret) {
        this(secret, null);
    }

    public JwtVerifier(String secret, RevocationStore revocationStore) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 16) {
            throw new IllegalStateException(
                    "l3.jwt.secret must be at least 16 bytes (share the same value with auth-portal)");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.revocationStore = revocationStore;
    }

    public Map<String, Object> verify(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !HEADER_B64.equals(parts[0])) {
            return null;
        }
        byte[] expected;
        try {
            expected = hmac(parts[0] + "." + parts[1]);
        } catch (IllegalStateException e) {
            return null;
        }
        byte[] actual;
        try {
            actual = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!MessageDigest.isEqual(expected, actual)) {
            return null;
        }
        Map<String, Object> claims =
                JsonMini.parse(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        if (claims == null) {
            return null;
        }
        Object exp = claims.get("exp");
        if (!(exp instanceof Number n) || n.longValue() < Instant.now().getEpochSecond()) {
            return null;
        }
        if (!ISSUER.equals(claims.get("iss")) || !AUDIENCE.equals(claims.get("aud"))) {
            return null;
        }
        if (revocationStore != null) {

            Object jti = claims.get("jti");
            if (!(jti instanceof String s) || revocationStore.isRevoked(s)) {
                return null;
            }
        }
        return claims;
    }

    public static String bearerOf(String authorizationHeader) {
        if (authorizationHeader == null) {
            return null;
        }
        String h = authorizationHeader.trim();
        if (h.length() < 7 || !h.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = h.substring(7).trim();
        return token.isEmpty() ? null : token;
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
}
