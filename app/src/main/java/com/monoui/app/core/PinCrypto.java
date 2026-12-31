package com.monoui.app.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * Pure-Java PIN hashing and hidden-app lockout state machine: 4..8 ASCII digit
 * PINs, 16-byte SecureRandom salt, 10,000-round iterated salted SHA-256, stored
 * as "&lt;iterations&gt;:&lt;saltHex&gt;:&lt;hashHex&gt;", constant-time verification
 * via MessageDigest.isEqual, and exponential failure backoff starting on the
 * 5th consecutive failure (30s, 60s, 120s, 240s, capped at 300s).
 * Zero Android imports; never stores or logs plaintext PINs.
 */
public final class PinCrypto {

    public static final int MIN_PIN_LENGTH = 4;
    public static final int MAX_PIN_LENGTH = 8;
    public static final int ITERATIONS = 10000;
    public static final int SALT_BYTES = 16;
    public static final int MIN_ITERATIONS = 1;
    public static final int MAX_ITERATIONS = 100000;
    private static final int HASH_BYTES = 32;
    private static final int HASH_HEX_LENGTH = 64;
    private static final int MAX_SALT_HEX_LENGTH = 256;
    private static final long BACKOFF_STEP_MS = 30000L;
    private static final long MAX_BACKOFF_MS = 300000L;
    /** Failures 1..4 are free; the 5th consecutive failure starts the lockout. */
    private static final int FREE_FAILURES = 4;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private PinCrypto() {
    }

    /** Returns true only for 4..8 ASCII digit characters. */
    public static boolean isValidPin(String pin) {
        if (pin == null) {
            return false;
        }
        int length = pin.length();
        if (length < MIN_PIN_LENGTH || length > MAX_PIN_LENGTH) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            char ch = pin.charAt(i);
            if (ch < '0' || ch > '9') {
                return false;
            }
        }
        return true;
    }

    /**
     * Hashes a valid PIN with a fresh 16-byte SecureRandom salt and 10,000 rounds
     * of salted SHA-256. Returns "10000:&lt;saltHex&gt;:&lt;hashHex&gt;" (lowercase
     * hex) and never embeds the plaintext PIN.
     */
    public static String hashPin(String pin) throws IllegalArgumentException {
        if (!isValidPin(pin)) {
            throw new IllegalArgumentException("PIN must be 4..8 ASCII digits");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] digest = deriveHash(pin, salt, ITERATIONS);
        return ITERATIONS + ":" + toHex(salt) + ":" + toHex(digest);
    }

    /**
     * Verifies a PIN against a stored hash with constant-time digest comparison.
     * Returns false for any invalid PIN or malformed/tampered/out-of-range stored
     * hash without throwing.
     */
    public static boolean verifyPin(String pin, String storedHash) {
        if (!isValidPin(pin) || storedHash == null) {
            return false;
        }
        try {
            String[] parts = storedHash.split(":", -1);
            if (parts.length != 3) {
                return false;
            }
            int iterations = parseIterations(parts[0]);
            if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) {
                return false;
            }
            byte[] salt = fromHex(parts[1], -1);
            if (salt == null || salt.length == 0 || salt.length * 2 > MAX_SALT_HEX_LENGTH) {
                return false;
            }
            byte[] expected = fromHex(parts[2], HASH_BYTES);
            if (expected == null) {
                return false;
            }
            byte[] computed = deriveHash(pin, salt, iterations);
            return MessageDigest.isEqual(expected, computed);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Returns lockout duration in ms for a consecutive failure count:
     * <=4 -> 0; 5 -> 30s; 6 -> 60s; 7 -> 120s; 8 -> 240s; 9+ -> 300s cap.
     */
    public static long lockoutDurationMs(int consecutiveFailures) {
        if (consecutiveFailures <= FREE_FAILURES) {
            return 0L;
        }
        int step = consecutiveFailures - FREE_FAILURES;
        if (step >= 5) {
            return MAX_BACKOFF_MS;
        }
        long duration = BACKOFF_STEP_MS << (step - 1);
        return Math.min(duration, MAX_BACKOFF_MS);
    }

    private static byte[] deriveHash(String pin, byte[] salt, int iterations) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] pinBytes = pin.getBytes(StandardCharsets.UTF_8);
            digest.update(pinBytes);
            digest.update(salt);
            byte[] result = digest.digest();
            for (int i = 1; i < iterations; i++) {
                digest.update(result);
                digest.update(salt);
                result = digest.digest();
            }
            return result;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static int parseIterations(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1;
        }
        int value = 0;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch < '0' || ch > '9') {
                return -1;
            }
            value = value * 10 + (ch - '0');
            if (value > MAX_ITERATIONS) {
                return -1;
            }
        }
        return value;
    }

    private static String toHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            chars[i * 2] = HEX[value >>> 4];
            chars[i * 2 + 1] = HEX[value & 0x0F];
        }
        return new String(chars);
    }

    private static byte[] fromHex(String hex, int expectedBytes) {
        if (hex == null || hex.isEmpty() || (hex.length() & 1) != 0) {
            return null;
        }
        int byteLength = hex.length() / 2;
        if (expectedBytes >= 0 && byteLength != expectedBytes) {
            return null;
        }
        byte[] out = new byte[byteLength];
        for (int i = 0; i < byteLength; i++) {
            int high = hexValue(hex.charAt(i * 2));
            int low = hexValue(hex.charAt(i * 2 + 1));
            if (high < 0 || low < 0) {
                return null;
            }
            out[i] = (byte) ((high << 4) | low);
        }
        return out;
    }

    private static int hexValue(char ch) {
        if (ch >= '0' && ch <= '9') {
            return ch - '0';
        }
        if (ch >= 'a' && ch <= 'f') {
            return ch - 'a' + 10;
        }
        if (ch >= 'A' && ch <= 'F') {
            return ch - 'A' + 10;
        }
        return -1;
    }

    /**
     * Pure lockout state machine persisted by the launcher preferences layer.
     * Failures 1..4 never lock; the 5th failure locks for 30s, then
     * 6th/7th/8th/9th+ apply 60s/120s/240s/300s backoff.
     */
    public static final class LockoutState {
        public int failures;
        public long lockoutUntilMs;

        public LockoutState() {
            failures = 0;
            lockoutUntilMs = 0L;
        }

        public boolean isLockedOut(long nowMs) {
            return lockoutUntilMs > nowMs;
        }

        public long remainingLockoutMs(long nowMs) {
            if (lockoutUntilMs <= nowMs) {
                return 0L;
            }
            long remaining = lockoutUntilMs - nowMs;
            if (remaining < 0L) {
                return Long.MAX_VALUE;
            }
            return remaining;
        }

        public void recordFailure(long nowMs) {
            if (failures < Integer.MAX_VALUE) {
                failures++;
            }
            long duration = lockoutDurationMs(failures);
            if (duration <= 0L) {
                lockoutUntilMs = nowMs;
                return;
            }
            if (nowMs > Long.MAX_VALUE - duration) {
                lockoutUntilMs = Long.MAX_VALUE;
            } else {
                lockoutUntilMs = nowMs + duration;
            }
        }

        public void recordSuccess() {
            failures = 0;
            lockoutUntilMs = 0L;
        }
    }
}
