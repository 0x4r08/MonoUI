package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class HomeLayoutMathTest {

    private static final float[][] DIMENSIONS = {
        {360f, 800f},
        {412f, 915f},
        {800f, 1280f},
        {1280f, 800f}
    };

    private static void assertStrictlyInsideAndNonOverlapping(List<HomeLayoutMath.SlotRect> slots,
            String context) {
        for (int i = 0; i < slots.size(); i++) {
            HomeLayoutMath.SlotRect rect = slots.get(i);
            assertTrue(context + " left finite " + i, Float.isFinite(rect.left));
            assertTrue(context + " top finite " + i, Float.isFinite(rect.top));
            assertTrue(context + " right finite " + i, Float.isFinite(rect.right));
            assertTrue(context + " bottom finite " + i, Float.isFinite(rect.bottom));
            assertTrue(context + " left<right " + i, rect.left < rect.right);
            assertTrue(context + " top<bottom " + i, rect.top < rect.bottom);
            assertTrue(context + " left>0 " + i + " was " + rect.left, rect.left > 0f);
            assertTrue(context + " top>0 " + i + " was " + rect.top, rect.top > 0f);
            assertTrue(context + " right<1 " + i + " was " + rect.right, rect.right < 1f);
            assertTrue(context + " bottom<1 " + i + " was " + rect.bottom, rect.bottom < 1f);
        }
        for (int i = 0; i < slots.size(); i++) {
            HomeLayoutMath.SlotRect a = slots.get(i);
            for (int j = i + 1; j < slots.size(); j++) {
                HomeLayoutMath.SlotRect b = slots.get(j);
                boolean separated = a.right <= b.left || b.right <= a.left
                    || a.bottom <= b.top || b.bottom <= a.top;
                assertTrue(context + " slots " + i + " and " + j + " overlap: "
                    + rectString(a) + " vs " + rectString(b), separated);
            }
        }
    }

    private static String rectString(HomeLayoutMath.SlotRect rect) {
        return "[" + rect.left + "," + rect.top + "," + rect.right + "," + rect.bottom + "]";
    }

    private static int distinctRounded(List<Float> values) {
        Set<Integer> set = new HashSet<>();
        for (float value : values) {
            set.add(Math.round(value * 1000f));
        }
        return set.size();
    }

    private static float[] expandedTouchBoxDp(HomeLayoutMath.SlotRect rect, float widthDp,
            float heightDp) {
        float left = rect.left * widthDp;
        float top = rect.top * heightDp;
        float right = rect.right * widthDp;
        float bottom = rect.bottom * heightDp;
        float targetW = Math.max(right - left, 48f);
        float targetH = Math.max(bottom - top, 48f);
        float centerX = (left + right) * 0.5f;
        float centerY = (top + bottom) * 0.5f;
        left = centerX - targetW * 0.5f;
        right = centerX + targetW * 0.5f;
        top = centerY - targetH * 0.5f;
        bottom = centerY + targetH * 0.5f;
        if (left < 0f) {
            right -= left;
            left = 0f;
        }
        if (right > widthDp) {
            left -= (right - widthDp);
            right = widthDp;
        }
        if (top < 0f) {
            bottom -= top;
            top = 0f;
        }
        if (bottom > heightDp) {
            top -= (bottom - heightDp);
            bottom = heightDp;
        }
        left = Math.max(0f, left);
        top = Math.max(0f, top);
        right = Math.min(widthDp, right);
        bottom = Math.min(heightDp, bottom);
        return new float[] {left, top, right, bottom};
    }

    private static void assertSlotsEqual(List<HomeLayoutMath.SlotRect> expected,
            List<HomeLayoutMath.SlotRect> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            HomeLayoutMath.SlotRect a = expected.get(i);
            HomeLayoutMath.SlotRect b = actual.get(i);
            assertEquals("left " + i, a.left, b.left, 0f);
            assertEquals("top " + i, a.top, b.top, 0f);
            assertEquals("right " + i, a.right, b.right, 0f);
            assertEquals("bottom " + i, a.bottom, b.bottom, 0f);
        }
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<HomeLayoutMath> constructor =
            HomeLayoutMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void presetLabelsAndFromStringAreSafe() {
        assertEquals(4, HomeLayoutMath.HomeLayoutPreset.values().length);
        assertEquals("Left Rail", HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL.label);
        assertEquals("Classic Grid", HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID.label);
        assertEquals("Bottom Reach", HomeLayoutMath.HomeLayoutPreset.BOTTOM_CLUSTER.label);
        assertEquals("Arch Dock", HomeLayoutMath.HomeLayoutPreset.FLOWER_ARCH.label);
        assertEquals(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL,
            HomeLayoutMath.HomeLayoutPreset.fromString(null));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL,
            HomeLayoutMath.HomeLayoutPreset.fromString("unknown"));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL,
            HomeLayoutMath.HomeLayoutPreset.fromString(""));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL,
            HomeLayoutMath.HomeLayoutPreset.fromString("left_rail"));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID,
            HomeLayoutMath.HomeLayoutPreset.fromString("CLASSIC_GRID"));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.BOTTOM_CLUSTER,
            HomeLayoutMath.HomeLayoutPreset.fromString(" bottom_cluster "));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.FLOWER_ARCH,
            HomeLayoutMath.HomeLayoutPreset.fromString("flower_arch"));
        assertEquals(HomeLayoutMath.HomeLayoutPreset.FLOWER_ARCH,
            HomeLayoutMath.HomeLayoutPreset.fromString("Arch Dock"));

        assertEquals(3, HomeLayoutMath.PageId.values().length);
        assertEquals(HomeLayoutMath.PageId.WIDGETS, HomeLayoutMath.PageId.valueOf("WIDGETS"));
        assertEquals(HomeLayoutMath.PageId.HOME, HomeLayoutMath.PageId.valueOf("HOME"));
        assertEquals(HomeLayoutMath.PageId.APPS, HomeLayoutMath.PageId.valueOf("APPS"));
    }

    @Test
    public void slotRectHelpersComputeGeometryAndContains() {
        HomeLayoutMath.SlotRect rect = new HomeLayoutMath.SlotRect(0.1f, 0.2f, 0.3f, 0.5f);
        assertEquals(0.1f, rect.left, 0f);
        assertEquals(0.2f, rect.top, 0f);
        assertEquals(0.3f, rect.right, 0f);
        assertEquals(0.5f, rect.bottom, 0f);
        assertEquals(0.2f, rect.width(), 0.0001f);
        assertEquals(0.3f, rect.height(), 0.0001f);
        assertEquals(0.2f, rect.centerX(), 0.0001f);
        assertEquals(0.35f, rect.centerY(), 0.0001f);
        assertTrue(rect.contains(0.2f, 0.35f));
        assertTrue(rect.contains(0.1f, 0.2f));
        assertTrue(rect.contains(0.3f, 0.5f));
        assertFalse(rect.contains(0.31f, 0.35f));
        assertFalse(rect.contains(0.2f, 0.51f));
        assertFalse(rect.contains(0.05f, 0.35f));
    }

    @Test
    public void allPresetsReturnValidNonOverlappingSlotsOnPhoneAndTablet() {
        for (HomeLayoutMath.HomeLayoutPreset preset : HomeLayoutMath.HomeLayoutPreset.values()) {
            for (float[] dims : DIMENSIONS) {
                String context = preset + " " + dims[0] + "x" + dims[1];
                List<HomeLayoutMath.SlotRect> slots =
                    HomeLayoutMath.computeSlots(preset, 50, dims[0], dims[1]);
                assertFalse(context + " should return slots", slots.isEmpty());
                assertStrictlyInsideAndNonOverlapping(slots, context);

                assertEquals(context + " slotCount=1", 1,
                    HomeLayoutMath.computeSlots(preset, 1, dims[0], dims[1]).size());
                assertTrue(context + " slotCount=0",
                    HomeLayoutMath.computeSlots(preset, 0, dims[0], dims[1]).isEmpty());
                assertTrue(context + " slotCount=-3",
                    HomeLayoutMath.computeSlots(preset, -3, dims[0], dims[1]).isEmpty());
            }
        }
    }

    @Test
    public void leftRailHasSevenRailSlotsAndBottomTwoByFiveGrid() {
        List<HomeLayoutMath.SlotRect> slots =
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 100, 360f, 800f);
        assertEquals(17, slots.size());

        float previousTop = -1f;
        for (int i = 0; i < 7; i++) {
            HomeLayoutMath.SlotRect rail = slots.get(i);
            assertTrue("rail left " + i, rail.left >= 0.03f && rail.left <= 0.06f);
            assertTrue("rail right " + i, rail.right <= 0.20f);
            assertTrue("rail top " + i, rail.top >= 0.17f && rail.top <= 0.60f);
            assertTrue("rail bottom " + i, rail.bottom <= 0.66f);
            assertTrue("rail top increases " + i, rail.top > previousTop);
            previousTop = rail.top;
        }

        List<Float> gridLefts = new ArrayList<>();
        List<Float> gridTops = new ArrayList<>();
        float maxRight = 0f;
        for (int i = 7; i < slots.size(); i++) {
            HomeLayoutMath.SlotRect cell = slots.get(i);
            assertTrue("grid top " + i + " " + cell.top, cell.top >= 0.70f);
            assertTrue("grid bottom " + i + " " + cell.bottom, cell.bottom <= 0.95f);
            gridLefts.add(cell.left);
            gridTops.add(cell.top);
            maxRight = Math.max(maxRight, cell.right);
        }
        assertEquals(5, distinctRounded(gridLefts));
        assertEquals(2, distinctRounded(gridTops));
        assertTrue("grid spans width", gridLefts.get(0) <= 0.06f && maxRight >= 0.94f);

        assertEquals(7,
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 7, 360f, 800f)
                .size());
        List<HomeLayoutMath.SlotRect> eight =
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 8, 360f, 800f);
        assertEquals(8, eight.size());
        assertTrue(eight.get(7).top >= 0.70f);
    }

    @Test
    public void leftRailTouchBoxesStayNonOverlappingAfterMinTouchExpansion() {
        float[][] dims = {
            {360f, 709.5f}, {360f, 710f}, {360f, 800f}, {411f, 914f}, {1280f, 800f}
        };
        for (float[] dim : dims) {
            String context = dim[0] + "x" + dim[1];
            List<HomeLayoutMath.SlotRect> slots = HomeLayoutMath.computeSlots(
                HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 17, dim[0], dim[1]);
            assertEquals(17, slots.size());
            float[][] boxes = new float[slots.size()][];
            for (int i = 0; i < slots.size(); i++) {
                if (i < 7) {
                    float rawWidth = (slots.get(i).right - slots.get(i).left) * dim[0];
                    float rawHeight = (slots.get(i).bottom - slots.get(i).top) * dim[1];
                    assertTrue(context + " raw rail width " + i + "=" + rawWidth,
                        rawWidth >= 48f - 0.01f);
                    assertTrue(context + " raw rail height " + i + "=" + rawHeight,
                        rawHeight >= 48f - 0.01f);
                }
                boxes[i] = expandedTouchBoxDp(slots.get(i), dim[0], dim[1]);
                float width = boxes[i][2] - boxes[i][0];
                float height = boxes[i][3] - boxes[i][1];
                assertTrue(context + " touch width " + i + "=" + width, width >= 48f - 0.001f);
                assertTrue(context + " touch height " + i + "=" + height, height >= 48f - 0.001f);
                assertTrue(context + " inside x " + i, boxes[i][0] >= -0.001f
                    && boxes[i][2] <= dim[0] + 0.001f);
                assertTrue(context + " inside y " + i, boxes[i][1] >= -0.001f
                    && boxes[i][3] <= dim[1] + 0.001f);
            }
            for (int i = 0; i < boxes.length; i++) {
                for (int j = i + 1; j < boxes.length; j++) {
                    float[] a = boxes[i];
                    float[] b = boxes[j];
                    boolean separated = a[2] <= b[0] || b[2] <= a[0]
                        || a[3] <= b[1] || b[3] <= a[1];
                    assertTrue(context + " expanded touch boxes " + i + " and " + j
                        + " overlap: " + java.util.Arrays.toString(a) + " vs "
                        + java.util.Arrays.toString(b), separated);
                }
            }
        }
    }

    @Test
    public void allPresetsStayTouchSafeAndNonOverlappingAcrossResponsiveProfiles() {
        float[][] profiles = {
            {360f, 800f}, {411f, 914f}, {360f, 709.5f}, {1280f, 800f},
            {800f, 360f}, {915f, 412f}, {720f, 400f}, {800f, 480f},
            {2560f, 1600f}
        };
        assertEquals(68f, HomeLayoutMath.SEARCH_PILL_RESERVE_DP, 0f);
        for (float[] dim : profiles) {
            String profile = dim[0] + "x" + dim[1];
            for (HomeLayoutMath.HomeLayoutPreset preset :
                    HomeLayoutMath.HomeLayoutPreset.values()) {
                String context = preset + " " + profile;
                List<HomeLayoutMath.SlotRect> slots =
                    HomeLayoutMath.computeSlots(preset, 50, dim[0], dim[1]);
                assertTrue(context + " returns slots", !slots.isEmpty());
                assertTrue(context + " capacity <= requested", slots.size() <= 50);
                assertEquals(context + " slotCount=1", 1,
                    HomeLayoutMath.computeSlots(preset, 1, dim[0], dim[1]).size());
                assertTrue(context + " slotCount=0",
                    HomeLayoutMath.computeSlots(preset, 0, dim[0], dim[1]).isEmpty());
                assertStrictlyInsideAndNonOverlapping(slots, context);

                float[][] rawBoxes = new float[slots.size()][];
                float[][] expandedBoxes = new float[slots.size()][];
                for (int i = 0; i < slots.size(); i++) {
                    HomeLayoutMath.SlotRect rect = slots.get(i);
                    float left = rect.left * dim[0];
                    float top = rect.top * dim[1];
                    float right = rect.right * dim[0];
                    float bottom = rect.bottom * dim[1];
                    assertTrue(context + " raw width>=48 slot " + i + "=" + (right - left),
                        right - left >= 48f - 0.02f);
                    assertTrue(context + " raw height>=48 slot " + i + "=" + (bottom - top),
                        bottom - top >= 48f - 0.02f);
                    float searchPillTopDp = dim[1] - 60f;
                    float reserveBottomDp = dim[1] - HomeLayoutMath.SEARCH_PILL_RESERVE_DP;
                    assertTrue(context + " bottom clear of search pill slot " + i
                        + " bottom=" + bottom + " pillTop=" + searchPillTopDp,
                        bottom <= searchPillTopDp + 0.02f);
                    assertTrue(context + " bottom within search reserve slot " + i
                        + " bottom=" + bottom + " limit=" + reserveBottomDp,
                        bottom <= reserveBottomDp + 0.02f);
                    rawBoxes[i] = new float[] {left, top, right, bottom};
                    expandedBoxes[i] = expandedTouchBoxDp(rect, dim[0], dim[1]);
                    float[][] box = {expandedBoxes[i]};
                    assertTrue(context + " expanded width slot " + i,
                        box[0][2] - box[0][0] >= 48f - 0.001f);
                    assertTrue(context + " expanded height slot " + i,
                        box[0][3] - box[0][1] >= 48f - 0.001f);
                    assertTrue(context + " expanded inside x slot " + i,
                        box[0][0] >= -0.001f && box[0][2] <= dim[0] + 0.001f);
                    assertTrue(context + " expanded inside y slot " + i,
                        box[0][1] >= -0.001f && box[0][3] <= dim[1] + 0.001f);
                }
                for (int i = 0; i < slots.size(); i++) {
                    for (int j = i + 1; j < slots.size(); j++) {
                        float[] rawA = rawBoxes[i];
                        float[] rawB = rawBoxes[j];
                        boolean rawSeparated = rawA[2] <= rawB[0] || rawB[2] <= rawA[0]
                            || rawA[3] <= rawB[1] || rawB[3] <= rawA[1];
                        assertTrue(context + " raw overlap " + i + "/" + j, rawSeparated);
                        float[] expA = expandedBoxes[i];
                        float[] expB = expandedBoxes[j];
                        boolean expSeparated = expA[2] <= expB[0] || expB[2] <= expA[0]
                            || expA[3] <= expB[1] || expB[3] <= expA[1];
                        assertTrue(context + " expanded overlap " + i + "/" + j
                            + ": " + java.util.Arrays.toString(expA) + " vs "
                            + java.util.Arrays.toString(expB), expSeparated);
                    }
                }
            }
        }
        List<HomeLayoutMath.SlotRect> compactRail = HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 17, 800f, 360f);
        assertTrue("short landscape LEFT_RAIL must reduce capacity: " + compactRail.size(),
            compactRail.size() < 17 && compactRail.size() > 0);
        assertEquals(17, HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 17, 360f, 800f).size());
    }

    @Test
    public void classicGridUsesFiveColumnsOnNormalAndFourOnNarrowScreens() {
        List<HomeLayoutMath.SlotRect> normal =
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID, 100,
                360f, 800f);
        assertEquals(10, normal.size());
        List<Float> normalLefts = new ArrayList<>();
        List<Float> normalTops = new ArrayList<>();
        for (HomeLayoutMath.SlotRect rect : normal) {
            normalLefts.add(rect.left);
            normalTops.add(rect.top);
            assertTrue(rect.top >= 0.65f && rect.bottom <= 0.98f);
        }
        assertEquals(5, distinctRounded(normalLefts));
        assertEquals(2, distinctRounded(normalTops));

        List<HomeLayoutMath.SlotRect> narrow =
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID, 100,
                320f, 800f);
        assertEquals(8, narrow.size());
        List<Float> narrowLefts = new ArrayList<>();
        for (HomeLayoutMath.SlotRect rect : narrow) {
            narrowLefts.add(rect.left);
        }
        assertEquals(4, distinctRounded(narrowLefts));

        assertEquals(8, HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID, 100, 359f, 800f).size());
        assertEquals(10, HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID, 100, 360f, 800f).size());
        assertEquals(3, HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.CLASSIC_GRID, 3, 360f, 800f).size());
    }

    @Test
    public void bottomClusterStaysInLowerReachableArea() {
        List<HomeLayoutMath.SlotRect> slots =
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.BOTTOM_CLUSTER, 100,
                360f, 800f);
        assertEquals(9, slots.size());
        for (HomeLayoutMath.SlotRect rect : slots) {
            assertTrue("top lower area: " + rect.top, rect.top >= 0.55f);
            assertTrue("bottom inside: " + rect.bottom, rect.bottom <= 0.99f);
        }
        assertEquals(9, HomeLayoutMath.computeSlots(
            HomeLayoutMath.HomeLayoutPreset.BOTTOM_CLUSTER, 1000, 800f, 1280f).size());
    }

    @Test
    public void flowerArchUsesCurvedBottomArcsSymmetrically() {
        for (float[] dims : DIMENSIONS) {
            List<HomeLayoutMath.SlotRect> slots = HomeLayoutMath.computeSlots(
                HomeLayoutMath.HomeLayoutPreset.FLOWER_ARCH, 100, dims[0], dims[1]);
            assertEquals("arch capacity", 12, slots.size());
            float minCenterX = Float.MAX_VALUE;
            float maxCenterX = -Float.MAX_VALUE;
            float minCenterY = Float.MAX_VALUE;
            float maxCenterY = -Float.MAX_VALUE;
            for (HomeLayoutMath.SlotRect rect : slots) {
                minCenterX = Math.min(minCenterX, rect.centerX());
                maxCenterX = Math.max(maxCenterX, rect.centerX());
                minCenterY = Math.min(minCenterY, rect.centerY());
                maxCenterY = Math.max(maxCenterY, rect.centerY());
                assertTrue("arch stays in bottom area: " + rect.top, rect.top >= 0.55f);
                assertTrue("arch bottom inside: " + rect.bottom, rect.bottom <= 0.99f);
            }
            assertEquals("arch horizontally symmetric " + dims[0] + "x" + dims[1],
                1f, minCenterX + maxCenterX, 0.01f);
            assertTrue("arch top-center near bottom " + minCenterY, minCenterY <= 0.86f);
            assertTrue("arch edges near bottom " + maxCenterY, maxCenterY >= 0.85f);
            assertTrue("arch curves vertically", minCenterY < maxCenterY);
        }
    }

    @Test
    public void computeSlotsFallsBackToPhoneDimensionsOnInvalidInputs() {
        for (HomeLayoutMath.HomeLayoutPreset preset : HomeLayoutMath.HomeLayoutPreset.values()) {
            List<HomeLayoutMath.SlotRect> fallback =
                HomeLayoutMath.computeSlots(preset, 8, 360f, 800f);
            float[][] invalidDims = {
                {0f, 0f}, {-1f, 800f}, {360f, 0f}, {Float.NaN, 800f},
                {360f, Float.POSITIVE_INFINITY}, {-5f, -5f}
            };
            for (float[] dims : invalidDims) {
                assertSlotsEqual(fallback,
                    HomeLayoutMath.computeSlots(preset, 8, dims[0], dims[1]));
            }
        }
        List<HomeLayoutMath.SlotRect> nullPreset =
            HomeLayoutMath.computeSlots(null, 5, 360f, 800f);
        assertSlotsEqual(
            HomeLayoutMath.computeSlots(HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL, 5, 360f, 800f),
            nullPreset);
        assertStrictlyInsideAndNonOverlapping(nullPreset, "null preset");
    }

    @Test
    public void slotCountIsCappedAtPresetCapacityConsistently() {
        for (HomeLayoutMath.HomeLayoutPreset preset : HomeLayoutMath.HomeLayoutPreset.values()) {
            int capacity = HomeLayoutMath.computeSlots(preset, 1000, 360f, 800f).size();
            assertEquals(capacity, HomeLayoutMath.computeSlots(preset, 100, 360f, 800f).size());
            assertEquals(capacity, HomeLayoutMath.computeSlots(preset, capacity, 360f, 800f)
                .size());
            if (capacity > 0) {
                assertEquals(capacity - 1, HomeLayoutMath.computeSlots(preset, capacity - 1,
                    360f, 800f).size());
            }
        }
    }

    @Test
    public void nextStackIndexWrapsForwardBackwardAndHandlesEdgeCases() {
        assertEquals(1, HomeLayoutMath.nextStackIndex(0, 3, 1));
        assertEquals(2, HomeLayoutMath.nextStackIndex(1, 3, 1));
        assertEquals(0, HomeLayoutMath.nextStackIndex(2, 3, 1));
        assertEquals(2, HomeLayoutMath.nextStackIndex(0, 3, -1));
        assertEquals(0, HomeLayoutMath.nextStackIndex(1, 3, -1));
        assertEquals(2, HomeLayoutMath.nextStackIndex(0, 3, 5));
        assertEquals(0, HomeLayoutMath.nextStackIndex(2, 3, -5));
        assertEquals(2, HomeLayoutMath.nextStackIndex(10, 3, 1));
        assertEquals(0, HomeLayoutMath.nextStackIndex(-1, 3, 1));
        assertEquals(1, HomeLayoutMath.nextStackIndex(0, 3, Integer.MAX_VALUE));
        assertEquals(1, HomeLayoutMath.nextStackIndex(0, 3, Integer.MIN_VALUE));
        assertEquals(0, HomeLayoutMath.nextStackIndex(5, 1, 99));
        assertEquals(0, HomeLayoutMath.nextStackIndex(5, 0, 1));
        assertEquals(0, HomeLayoutMath.nextStackIndex(5, -1, 1));
        assertEquals(0, HomeLayoutMath.nextStackIndex(Integer.MIN_VALUE, 4, Integer.MIN_VALUE));
    }

    @Test
    public void clampBlurRadiusClampsAndMapsLinearly() {
        assertEquals(0f, HomeLayoutMath.clampBlurRadius(-100), 0f);
        assertEquals(0f, HomeLayoutMath.clampBlurRadius(0), 0f);
        assertEquals(8f, HomeLayoutMath.clampBlurRadius(25), 0.0001f);
        assertEquals(16f, HomeLayoutMath.clampBlurRadius(50), 0.0001f);
        assertEquals(24f, HomeLayoutMath.clampBlurRadius(75), 0.0001f);
        assertEquals(32f, HomeLayoutMath.clampBlurRadius(100), 0f);
        assertEquals(32f, HomeLayoutMath.clampBlurRadius(101), 0f);
        assertEquals(32f, HomeLayoutMath.clampBlurRadius(Integer.MAX_VALUE), 0f);
        assertEquals(0f, HomeLayoutMath.clampBlurRadius(Integer.MIN_VALUE), 0f);
        float previous = -1f;
        for (int percent = -20; percent <= 120; percent++) {
            float radius = HomeLayoutMath.clampBlurRadius(percent);
            assertTrue(radius >= 0f && radius <= 32f);
            assertTrue(radius >= previous);
            previous = radius;
        }
    }

    @Test
    public void slotsAreDeterministicAcrossRepeatedCalls() {
        for (HomeLayoutMath.HomeLayoutPreset preset : HomeLayoutMath.HomeLayoutPreset.values()) {
            List<HomeLayoutMath.SlotRect> first = HomeLayoutMath.computeSlots(preset, 12, 412f, 915f);
            List<HomeLayoutMath.SlotRect> second =
                HomeLayoutMath.computeSlots(preset, 12, 412f, 915f);
            assertSlotsEqual(first, second);
        }
    }
}
