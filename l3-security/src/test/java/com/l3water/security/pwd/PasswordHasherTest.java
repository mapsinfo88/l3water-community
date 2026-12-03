package com.l3water.security.pwd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void hashProducesSaltedPbkdf2AndVerifies() {
        String h1 = PasswordHasher.hash("Abc12345");
        String h2 = PasswordHasher.hash("Abc12345");
        assertTrue(h1.startsWith("pbkdf2$120000$"));

        assertNotEquals(h1, h2);
        assertTrue(PasswordHasher.verify("Abc12345", h1));
        assertTrue(PasswordHasher.verify("Abc12345", h2));
        assertFalse(PasswordHasher.verify("Abc12346", h1));
    }

    @Test
    void legacyPlaintextStillVerifiesAndIsMarkedForUpgrade() {
        assertTrue(PasswordHasher.verify("boss", "boss"));
        assertFalse(PasswordHasher.verify("boss", "bosss"));
        assertTrue(PasswordHasher.needsUpgrade("boss"));
        assertTrue(PasswordHasher.needsUpgrade(null));
        assertFalse(PasswordHasher.needsUpgrade(PasswordHasher.hash("Abc12345")));
        assertTrue(PasswordHasher.verify("p@ss", "{plain}p@ss"));
    }

    @Test
    void corruptHashFailsClosedInsteadOfThrowing() {
        assertFalse(PasswordHasher.verify("x", "pbkdf2$abc$def"));
        assertFalse(PasswordHasher.verify("x", "pbkdf2$1$%%%$%%%"));
        assertFalse(PasswordHasher.verify("x", ""));
        assertFalse(PasswordHasher.verify("", "x"));
    }

    @Test
    void validateEnforcesLengthClassAndUsername() {

        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.validate("Ab1", 8, "boss"));
        assertTrue(e1.getMessage().contains("至少 8 位"));

        assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.validate("abcdefgh", 8, "boss"));
        assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.validate("12345678", 8, "boss"));

        assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.validate("Boss1234", 8, "boss1234"));
        assertThrows(IllegalArgumentException.class,
                () -> PasswordHasher.validate("boss", 4, "boss"));

        PasswordHasher.validate("Abc12345", 8, "boss");
    }

    @Test
    void randomPasswordIsCompliantAndUnique() {
        String a = PasswordHasher.randomPassword(10);
        String b = PasswordHasher.randomPassword(10);
        assertEquals(10, a.length());
        assertNotEquals(a, b);
        PasswordHasher.validate(a, 8, null);
        PasswordHasher.validate(b, 8, null);
    }
}
