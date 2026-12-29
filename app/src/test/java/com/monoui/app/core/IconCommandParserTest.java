package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.Test;

public class IconCommandParserTest {

    private static final String[] VALID_PACKAGES = {
        "com.motorola.launcher3",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "a.b",
        "a." + repeat('b', 126)
    };

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<IconCommandParser> constructor = IconCommandParser.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void sanitizeLauncherPackageAcceptsEveryValidPackage() {
        for (String pkg : VALID_PACKAGES) {
            assertEquals(pkg, IconCommandParser.sanitizeLauncherPackage(pkg));
        }
    }

    @Test
    public void sanitizeLauncherPackageRejectsInjectionTraversalAndMalformedPayloads() {
        String[] invalid = {
            null,
            "",
            "   ",
            "single",
            "com.foo; rm -rf /",
            "com.foo && id",
            "com.foo$(id)",
            "com.foo\\id`",
            "com.foo..bar",
            "a." + repeat('b', 127),
            "com.🎨app",
            "com.foo.bar\n",
            "com.foo.bar\u0000",
            " com.foo",
            "com.foo ",
            ".com.foo",
            "com.foo.",
            "1com.foo",
            "com.1foo",
            "com.foo-bar",
            "com.foo/bar",
            "com.foo bar",
            "com.foo|id",
            "com.foo&id",
            "com.foo>out",
            "com.foo'id",
            "com.foo\"id",
            "com.foo%PATH%"
        };
        for (String candidate : invalid) {
            try {
                String result = IconCommandParser.sanitizeLauncherPackage(candidate);
                fail("Expected IllegalArgumentException for [" + candidate + "] but got [" + result + "]");
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void buildContentUpdateArgsProducesExactSixElementArgv() {
        String[] enabled = IconCommandParser.buildContentUpdateArgs("com.android.launcher3", true);
        assertArrayEquals(new String[] {
            "content",
            "update",
            "--uri",
            "content://com.android.launcher3.grid_control/icon_themed",
            "--bind",
            "boolean_value:b:true"
        }, enabled);
        assertEquals(6, enabled.length);

        String[] disabled = IconCommandParser.buildContentUpdateArgs("com.sec.android.app.launcher", false);
        assertArrayEquals(new String[] {
            "content",
            "update",
            "--uri",
            "content://com.sec.android.app.launcher.grid_control/icon_themed",
            "--bind",
            "boolean_value:b:false"
        }, disabled);
        assertEquals(6, disabled.length);
    }

    @Test
    public void buildContentUpdateArgsRejectsUnsafeLauncherBeforeBuildingArgv() {
        try {
            IconCommandParser.buildContentUpdateArgs("com.foo; rm -rf /", true);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void parseCommandOutputTreatsCleanExitZeroAsApplied() {
        assertEquals(IconCommandParser.IconToggleStatus.APPLIED,
            IconCommandParser.parseCommandOutput(0, "", ""));
        assertEquals(IconCommandParser.IconToggleStatus.APPLIED,
            IconCommandParser.parseCommandOutput(0, null, null));
        assertEquals(IconCommandParser.IconToggleStatus.APPLIED,
            IconCommandParser.parseCommandOutput(0, "Updated 1 row", ""));
    }

    @Test
    public void parseCommandOutputCatchesExitZeroProviderFailuresAsBlocked() {
        String[] failureOutputs = {
            "Error while accessing provider: java.lang.SecurityException",
            "java.lang.SecurityException: Permission Denial: writing",
            "Permission Denial: writing com.android.launcher3",
            "Error while accessing provider: com.android.launcher3",
            "java.lang.Exception: nope",
            "Could not find provider: com.miui.home",
            "Operation failed",
            "Unknown URL content://com.foo.grid_control/icon_themed"
        };
        for (String output : failureOutputs) {
            assertEquals("stdout [" + output + "]",
                IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
                IconCommandParser.parseCommandOutput(0, output, ""));
            assertEquals("stderr [" + output + "]",
                IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
                IconCommandParser.parseCommandOutput(0, "", output));
        }
    }

    @Test
    public void parseCommandOutputHandlesNonZeroExitAndNullStreams() {
        assertEquals(IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
            IconCommandParser.parseCommandOutput(1, "", "Could not find provider"));
        assertEquals(IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
            IconCommandParser.parseCommandOutput(1, "Error while accessing provider", null));
        assertEquals(IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
            IconCommandParser.parseCommandOutput(1, null, "Permission Denial"));
        assertEquals(IconCommandParser.IconToggleStatus.ERROR,
            IconCommandParser.parseCommandOutput(1, "", "generic failure without markers"));
        assertEquals(IconCommandParser.IconToggleStatus.ERROR,
            IconCommandParser.parseCommandOutput(2, null, null));
        assertEquals(IconCommandParser.IconToggleStatus.ERROR,
            IconCommandParser.parseCommandOutput(1, "", ""));
        assertEquals(IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
            IconCommandParser.parseCommandOutput(0, null, "SecurityException"));
    }

    private static String repeat(char value, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
