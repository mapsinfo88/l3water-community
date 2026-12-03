package com.l3water.security.pwd;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {

    public static final String PREFIX = "pbkdf2$";

    private static final int ITERATIONS = 120_000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    public static String hash(String raw) {
        if (raw == null || raw.isEmpty()) {
            throw new IllegalArgumentException("口令不能为空");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] dk = pbkdf2(raw.toCharArray(), salt, ITERATIONS, KEY_BITS);
        return PREFIX + ITERATIONS + "$" + b64(salt) + "$" + b64(dk);
    }

    public static boolean verify(String raw, String stored) {
        if (raw == null || raw.isEmpty() || stored == null || stored.isEmpty()) {
            return false;
        }
        if (stored.startsWith(PREFIX)) {
            try {
                String[] parts = stored.split("\\$");

                if (parts.length != 4) {
                    return false;
                }
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = Base64.getDecoder().decode(parts[2]);
                byte[] expected = Base64.getDecoder().decode(parts[3]);
                byte[] actual = pbkdf2(raw.toCharArray(), salt, iterations, expected.length * 8);
                return MessageDigest.isEqual(expected, actual);
            } catch (RuntimeException e) {

                return false;
            }
        }
        String plain = stored.startsWith("{plain}") ? stored.substring("{plain}".length()) : stored;
        return MessageDigest.isEqual(
                plain.getBytes(StandardCharsets.UTF_8),
                raw.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean needsUpgrade(String stored) {
        return stored == null || !stored.startsWith(PREFIX);
    }

    public static void validate(String raw, int minLength, String username) {
        if (raw == null || raw.isEmpty()) {
            throw new IllegalArgumentException("新密码不能为空");
        }
        int min = minLength <= 0 ? 8 : minLength;
        if (raw.length() < min) {
            throw new IllegalArgumentException("新密码至少 " + min + " 位");
        }
        if (raw.length() > 64) {
            throw new IllegalArgumentException("新密码不能超过 64 位");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : raw.toCharArray()) {
            if (Character.isLetter(c)) {
                hasLetter = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            }
        }
        if (!hasLetter || !hasDigit) {
            throw new IllegalArgumentException("新密码需同时包含字母和数字");
        }
        if (username != null && !username.isBlank() && raw.equalsIgnoreCase(username.trim())) {
            throw new IllegalArgumentException("新密码不能与登录名相同");
        }
    }

    public static String randomPassword(int length) {
        int len = Math.max(8, length);
        String alphabet = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(len);

        sb.append(alphabet.charAt(RANDOM.nextInt(24)));
        sb.append(alphabet.charAt(48 + RANDOM.nextInt(8)));
        for (int i = 2; i < len; i++) {
            sb.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        }

        char[] chars = sb.toString().toCharArray();
        for (int i = chars.length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char t = chars[i];
            chars[i] = chars[j];
            chars[j] = t;
        }
        return new String(chars);
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyBits) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyBits);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {

            throw new IllegalStateException("PBKDF2WithHmacSHA256 不可用: " + e.getMessage(), e);
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }
}
