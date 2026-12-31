package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.regex.Pattern;

import org.junit.Test;

public class PinCryptoTest {

    private static final Pattern SALT_PATTERN = Pattern.compile("^[0-9a-f]{32}$");
    private static final Pattern HASH_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

    private static void assertInvalidPinRejected(String pin) {
        try {
            PinCrypto.hashPin(pin);
            fail("Expected IllegalArgumentException for PIN: " + pin);
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<PinCrypto> constructor = PinCrypto.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void validPinFormatIsStrictlyFourToEightAsciiDigits() {
        assertTrue(PinCrypto.isValidPin("1234"));
        assertTrue(PinCrypto.isValidPin("0000"));
        assertTrue(PinCrypto.isValidPin("9999"));
        assertTrue(PinCrypto.isValidPin("12345"));
        assertTrue(PinCrypto.isValidPin("123456"));
        assertTrue(PinCrypto.isValidPin("1234567"));
        assertTrue(PinCrypto.isValidPin("12345678"));
        assertTrue(PinCrypto.isValidPin("00000000"));

        assertFalse(PinCrypto.isValidPin(null));
        assertFalse(PinCrypto.isValidPin(""));
        assertFalse(PinCrypto.isValidPin("   "));
        assertFalse(PinCrypto.isValidPin("123"));
        assertFalse(PinCrypto.isValidPin("123456789"));
        assertFalse(PinCrypto.isValidPin("12ab"));
        assertFalse(PinCrypto.isValidPin("12 4"));
        assertFalse(PinCrypto.isValidPin(" 1234"));
        assertFalse(PinCrypto.isValidPin("1234 "));
        assertFalse(PinCrypto.isValidPin("-1234"));
        assertFalse(PinCrypto.isValidPin("12.34"));
        assertFalse(PinCrypto.isValidPin("12\n34"));
        assertFalse(PinCrypto.isValidPin("\uff11\uff12\uff13\uff14"));
    }

    @Test
    public void hashPinProducesStructuredSaltedFormatWithoutPlaintextField() {
        String pin = "2468";
        String stored = PinCrypto.hashPin(pin);
        String[] parts = stored.split(":", -1);
        assertEquals(3, parts.length);
        assertEquals("10000", parts[0]);
        assertTrue("salt hex: " + parts[1], SALT_PATTERN.matcher(parts[1]).matches());
        assertTrue("hash hex: " + parts[2], HASH_PATTERN.matcher(parts[2]).matches());
        assertNotEquals(pin, stored);
        assertFalse(stored.startsWith(pin + ":"));
        assertFalse(stored.endsWith(":" + pin));
        assertFalse(stored.contains(":" + pin + ":"));
        assertFalse(stored.contains("pin="));
    }

    @Test
    public void hashPinRejectsInvalidPins() {
        assertInvalidPinRejected(null);
        assertInvalidPinRejected("");
        assertInvalidPinRejected("123");
        assertInvalidPinRejected("123456789");
        assertInvalidPinRejected("12a4");
        assertInvalidPinRejected(" 1234");
        assertInvalidPinRejected("12 34");
        assertInvalidPinRejected("\uff11\uff12\uff13\uff14");
    }

    @Test
    public void samePinHashedTwiceUsesDistinctRandomSaltAndHash() {
        String first = PinCrypto.hashPin("123456");
        String second = PinCrypto.hashPin("123456");
        assertNotEquals("salts must differ", first, second);
        String[] firstParts = first.split(":");
        String[] secondParts = second.split(":");
        assertNotEquals(firstParts[1], secondParts[1]);
        assertNotEquals(firstParts[2], secondParts[2]);
    }

    @Test
    public void verifyPinAcceptsCorrectPinAndRejectsWrongOrMalformedInputs() {
        String stored = PinCrypto.hashPin("7391");
        assertTrue(PinCrypto.verifyPin("7391", stored));
        assertFalse(PinCrypto.verifyPin("7392", stored));
        assertFalse(PinCrypto.verifyPin("0000", stored));
        assertFalse(PinCrypto.verifyPin("73910", stored));
        assertFalse(PinCrypto.verifyPin("739", stored));
        assertFalse(PinCrypto.verifyPin(null, stored));
        assertFalse(PinCrypto.verifyPin("7391", null));
        assertFalse(PinCrypto.verifyPin("7391", ""));
        assertFalse(PinCrypto.verifyPin("7391", "garbage"));
        assertFalse(PinCrypto.verifyPin("7391", "10000:onlytwo"));
    }

    @Test
    public void verifyPinRejectsTamperedOrOutOfRangeStoredFormats() {
        String stored = PinCrypto.hashPin("4826");
        String[] parts = stored.split(":");
        String salt = parts[1];
        String hash = parts[2];

        String[] malformed = {
            "0:" + salt + ":" + hash,
            "100001:" + salt + ":" + hash,
            "-1:" + salt + ":" + hash,
            "abc:" + salt + ":" + hash,
            "1.5:" + salt + ":" + hash,
            ":" + salt + ":" + hash,
            " 10000:" + salt + ":" + hash,
            "10000::" + hash,
            "10000:" + salt + ":",
            "10000:" + salt + ":" + hash + ":extra",
            "10000:zz:" + hash,
            "10000:" + salt.substring(1) + ":" + hash,
            "10000:" + salt + ":" + hash.substring(1),
            "10000:" + salt + ":" + hash.replace(hash.charAt(0),
                hash.charAt(0) == 'a' ? 'b' : 'a'),
            "10000:" + salt + ":" + hash + "00",
            "10000:" + salt + ":" + "nothex" + hash.substring(6)
        };
        for (String candidate : malformed) {
            assertFalse("must reject: " + candidate,
                PinCrypto.verifyPin("4826", candidate));
        }
        assertFalse(PinCrypto.verifyPin("4826", "  " + stored));
        assertFalse(PinCrypto.verifyPin("4826", stored + " "));
    }

    @Test
    public void verifyPinWorksAcrossAllValidLengths() {
        String[] pins = {"0000", "12345", "123456", "1234567", "12345678", "004200"};
        for (String pin : pins) {
            String stored = PinCrypto.hashPin(pin);
            assertTrue("verify " + pin, PinCrypto.verifyPin(pin, stored));
            String wrong = pin.equals("0000") ? "0001" : "0000";
            assertFalse("wrong " + pin, PinCrypto.verifyPin(wrong, stored));
        }
    }

    @Test
    public void lockoutDurationFollowsExponentialBackoffTable() {
        assertEquals(0L, PinCrypto.lockoutDurationMs(Integer.MIN_VALUE));
        assertEquals(0L, PinCrypto.lockoutDurationMs(-1));
        assertEquals(0L, PinCrypto.lockoutDurationMs(0));
        for (int failures = 1; failures <= 4; failures++) {
            assertEquals("failures=" + failures, 0L,
                PinCrypto.lockoutDurationMs(failures));
        }
        assertEquals(30000L, PinCrypto.lockoutDurationMs(5));
        assertEquals(60000L, PinCrypto.lockoutDurationMs(6));
        assertEquals(120000L, PinCrypto.lockoutDurationMs(7));
        assertEquals(240000L, PinCrypto.lockoutDurationMs(8));
        assertEquals(300000L, PinCrypto.lockoutDurationMs(9));
        assertEquals(300000L, PinCrypto.lockoutDurationMs(10));
        assertEquals(300000L, PinCrypto.lockoutDurationMs(100));
        assertEquals(300000L, PinCrypto.lockoutDurationMs(Integer.MAX_VALUE));
    }

    @Test
    public void fifthFailureStartsThirtySecondLockout() {
        assertEquals(30000L, PinCrypto.lockoutDurationMs(5));
        PinCrypto.LockoutState state = new PinCrypto.LockoutState();
        long now = 10000L;
        for (int i = 1; i <= 4; i++) {
            state.recordFailure(now);
            assertEquals(i, state.failures);
            assertFalse("no lockout before 5th failure at " + i, state.isLockedOut(now));
            assertEquals(0L, state.remainingLockoutMs(now));
        }
        state.recordFailure(now);
        assertEquals(5, state.failures);
        assertTrue("5th failure must lock out immediately", state.isLockedOut(now));
        assertEquals(now + 30000L, state.lockoutUntilMs);
        assertEquals(30000L, state.remainingLockoutMs(now));
        assertTrue(state.isLockedOut(now + 29999L));
        assertFalse(state.isLockedOut(now + 30000L));
    }

    @Test
    public void lockoutStateTracksFailuresBackoffRemainingTimeAndResetsOnSuccess() {
        PinCrypto.LockoutState state = new PinCrypto.LockoutState();
        assertEquals(0, state.failures);
        assertEquals(0L, state.lockoutUntilMs);
        assertFalse(state.isLockedOut(1000L));
        assertEquals(0L, state.remainingLockoutMs(1000L));

        long now = 1000L;
        for (int i = 1; i <= 4; i++) {
            state.recordFailure(now);
            assertEquals(i, state.failures);
            assertFalse("no lockout at failure " + i, state.isLockedOut(now));
            assertEquals(0L, state.remainingLockoutMs(now));
            now += 1000L;
        }

        long fifthAt = 5000L;
        state.recordFailure(fifthAt);
        assertEquals(5, state.failures);
        assertEquals(fifthAt + 30000L, state.lockoutUntilMs);
        assertTrue(state.isLockedOut(fifthAt));
        assertEquals(30000L, state.remainingLockoutMs(fifthAt));
        assertTrue(state.isLockedOut(fifthAt + 29999L));
        assertEquals(1L, state.remainingLockoutMs(fifthAt + 29999L));
        assertFalse(state.isLockedOut(fifthAt + 30000L));
        assertEquals(0L, state.remainingLockoutMs(fifthAt + 30000L));

        long t = 40000L;
        state.recordFailure(t);
        assertEquals(6, state.failures);
        assertEquals(t + 60000L, state.lockoutUntilMs);
        assertEquals(60000L, state.remainingLockoutMs(t));

        t = 100000L;
        state.recordFailure(t);
        assertEquals(7, state.failures);
        assertEquals(t + 120000L, state.lockoutUntilMs);

        t = 220000L;
        state.recordFailure(t);
        assertEquals(8, state.failures);
        assertEquals(t + 240000L, state.lockoutUntilMs);

        t = 460000L;
        state.recordFailure(t);
        assertEquals(9, state.failures);
        assertEquals(t + 300000L, state.lockoutUntilMs);

        t = 760000L;
        state.recordFailure(t);
        assertEquals(10, state.failures);
        assertEquals(t + 300000L, state.lockoutUntilMs);

        state.recordSuccess();
        assertEquals(0, state.failures);
        assertEquals(0L, state.lockoutUntilMs);
        assertFalse(state.isLockedOut(t));
        assertEquals(0L, state.remainingLockoutMs(t));
        state.recordFailure(t);
        assertEquals(1, state.failures);
        assertFalse(state.isLockedOut(t));
    }

    @Test
    public void lockoutStateSaturatesClockOverflowForHostileTimestamps() {
        PinCrypto.LockoutState state = new PinCrypto.LockoutState();
        long nearMax = Long.MAX_VALUE - 1000L;
        for (int i = 0; i < 5; i++) {
            state.recordFailure(nearMax);
        }
        assertEquals(5, state.failures);
        assertEquals(Long.MAX_VALUE, state.lockoutUntilMs);
        assertTrue(state.isLockedOut(Long.MAX_VALUE - 1L));
        assertEquals(1L, state.remainingLockoutMs(Long.MAX_VALUE - 1L));
        assertFalse(state.isLockedOut(Long.MAX_VALUE));
        assertEquals(0L, state.remainingLockoutMs(Long.MAX_VALUE));
        assertTrue(state.isLockedOut(Long.MIN_VALUE));
        assertTrue(state.remainingLockoutMs(Long.MIN_VALUE) > 0L);
    }
}
