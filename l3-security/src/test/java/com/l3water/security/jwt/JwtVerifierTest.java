package com.l3water.security.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class JwtVerifierTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef";

    @Test
    void acceptsTokenSignedWithSameSecret() {
        String token = mint(SECRET, Instant.now().getEpochSecond() + 600);
        Map<String, Object> claims = new JwtVerifier(SECRET).verify(token);
        assertNotNull(claims, "同密钥签发的 token 必须通过校验");
        assertEquals("u1", claims.get("sub"));
        assertEquals("tester", claims.get("name"));
    }

    @Test
    void rejectsWrongSecret() {
        String token = mint(SECRET, Instant.now().getEpochSecond() + 600);
        assertNull(new JwtVerifier("another-secret-0123456789abcdef").verify(token),
                "换密钥必须拒绝");
    }

    @Test
    void rejectsExpiredToken() {
        String token = mint(SECRET, Instant.now().getEpochSecond() - 1);
        assertNull(new JwtVerifier(SECRET).verify(token), "过期 token 必须拒绝");
    }

    @Test
    void rejectsMissingOrNonNumericExpiry() {
        String missing = mintPayload(SECRET, "{\"sub\":\"u1\",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}");
        String text = mintPayload(SECRET, "{\"sub\":\"u1\",\"exp\":\"9999999999\","
                + "\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}");
        assertNull(new JwtVerifier(SECRET).verify(missing));
        assertNull(new JwtVerifier(SECRET).verify(text));
    }

    @Test
    void rejectsWrongIssuerOrAudience() {
        String issuer = mintPayload(SECRET, "{\"sub\":\"u1\",\"exp\":9999999999,"
                + "\"iss\":\"attacker\",\"aud\":\"l3-services\"}");
        String audience = mintPayload(SECRET, "{\"sub\":\"u1\",\"exp\":9999999999,"
                + "\"iss\":\"l3-auth-portal\",\"aud\":\"other-service\"}");
        assertNull(new JwtVerifier(SECRET).verify(issuer));
        assertNull(new JwtVerifier(SECRET).verify(audience));
    }

    @Test
    void revocationStoreRejectsMissingAndRevokedJti() {
        String missing = mintPayload(SECRET, "{\"sub\":\"u1\",\"exp\":9999999999,"
                + "\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}");
        String revoked = mintPayload(SECRET, "{\"sub\":\"u1\",\"jti\":\"revoked\",\"exp\":9999999999,"
                + "\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}");
        JwtVerifier verifier = new JwtVerifier(SECRET, "revoked"::equals);
        assertNull(verifier.verify(missing));
        assertNull(verifier.verify(revoked));
    }

    @Test
    void rejectsTamperedPayload() {
        String token = mint(SECRET, Instant.now().getEpochSecond() + 600);
        String[] p = token.split("\\.");
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"attacker\",\"name\":\"x\",\"exp\":99999999999}".getBytes(StandardCharsets.UTF_8));
        assertNull(new JwtVerifier(SECRET).verify(p[0] + "." + tamperedPayload + "." + p[2]),
                "payload 被篡改但签名未重算，必须拒绝");
    }

    @Test
    void rejectsGarbage() {
        JwtVerifier v = new JwtVerifier(SECRET);
        assertNull(v.verify(null));
        assertNull(v.verify(""));
        assertNull(v.verify("abc"));
        assertNull(v.verify("a.b.c"));
    }

    @Test
    void bearerHeaderParsing() {
        assertNull(JwtVerifier.bearerOf(null));
        assertNull(JwtVerifier.bearerOf("Basic dXNlcjpwdw=="));
        assertNull(JwtVerifier.bearerOf("Bearer "));
        assertEquals("tok123", JwtVerifier.bearerOf("Bearer tok123"));
        assertEquals("tok123", JwtVerifier.bearerOf("bearer tok123"));
    }

    private static String mint(String secret, long exp) {
        return mintPayload(secret, "{\"sub\":\"u1\",\"name\":\"tester\",\"iat\":"
                + Instant.now().getEpochSecond() + ",\"exp\":" + exp
                + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}");
    }

    private static String mintPayload(String secret, String claims) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal((header + "." + payload).getBytes(StandardCharsets.US_ASCII)));
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
