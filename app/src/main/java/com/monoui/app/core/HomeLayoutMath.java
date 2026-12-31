package com.monoui.app.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java Smart Launcher 6 style home layout geometry: deterministic normalized
 * slot rectangles strictly inside [0,1] for LEFT_RAIL, CLASSIC_GRID,
 * BOTTOM_CLUSTER, and FLOWER_ARCH presets on phones, foldables, and tablets.
 * Zero Android imports.
 */
public final class HomeLayoutMath {

    public enum HomeLayoutPreset {
        LEFT_RAIL("Left Rail"),
        CLASSIC_GRID("Classic Grid"),
        BOTTOM_CLUSTER("Bottom Reach"),
        FLOWER_ARCH("Arch Dock");

        public final String label;

        HomeLayoutPreset(String label) {
            this.label = label;
        }

        /** Null-safe, case-insensitive lookup by enum name or label; defaults to LEFT_RAIL. */
        public static HomeLayoutPreset fromString(String value) {
            if (value == null) {
                return LEFT_RAIL;
            }
            String normalized = value.trim();
            if (normalized.isEmpty()) {
                return LEFT_RAIL;
            }
            for (HomeLayoutPreset preset : values()) {
                if (preset.name().equalsIgnoreCase(normalized)
                        || preset.label.equalsIgnoreCase(normalized)) {
                    return preset;
                }
            }
            return LEFT_RAIL;
        }
    }

    public enum PageId {
        WIDGETS,
        HOME,
        APPS
    }

    /** Immutable normalized slot bounds in [0, 1]. */
    public static final class SlotRect {
        public final float left;
        public final float top;
        public final float right;
        public final float bottom;

        public SlotRect(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public float centerX() {
            return (left + right) * 0.5f;
        }

        public float centerY() {
            return (top + bottom) * 0.5f;
        }

        public float width() {
            return right - left;
        }

        public float height() {
            return bottom - top;
        }

        public boolean contains(float x, float y) {
            return x >= left && x <= right && y >= top && y <= bottom;
        }
    }

    private static final float FALLBACK_WIDTH_DP = 360f;
    private static final float FALLBACK_HEIGHT_DP = 800f;
    private static final int LEFT_RAIL_RAIL_SLOTS = 7;
    private static final int LEFT_RAIL_COLUMNS = 5;
    private static final int LEFT_RAIL_ROWS = 2;
    private static final int FLOWER_INNER_COUNT = 5;
    private static final int FLOWER_OUTER_COUNT = 7;
    private static final float MAX_BLUR_RADIUS = 32f;

    private HomeLayoutMath() {
    }

    /**
     * Computes deterministic non-overlapping normalized slot rectangles for a
     * preset, capped at the preset's capacity and order. Invalid dimensions fall
     * back to 360x800 dp.
     */
    public static List<SlotRect> computeSlots(HomeLayoutPreset preset, int slotCount,
            float widthDp, float heightDp) {
        HomeLayoutPreset safePreset = preset != null ? preset : HomeLayoutPreset.LEFT_RAIL;
        float width = widthDp;
        float height = heightDp;
        if (!Float.isFinite(width) || !Float.isFinite(height)
                || width <= 0f || height <= 0f) {
            width = FALLBACK_WIDTH_DP;
            height = FALLBACK_HEIGHT_DP;
        }
        List<SlotRect> all;
        switch (safePreset) {
            case CLASSIC_GRID:
                all = buildClassicGrid(width);
                break;
            case BOTTOM_CLUSTER:
                all = buildBottomCluster();
                break;
            case FLOWER_ARCH:
                all = buildFlowerArch(width, height);
                break;
            case LEFT_RAIL:
            default:
                all = buildLeftRail(height);
                break;
        }
        int requested = Math.max(0, slotCount);
        int count = Math.min(requested, all.size());
        return new ArrayList<>(all.subList(0, count));
    }

    private static List<SlotRect> buildLeftRail(float heightDp) {
        List<SlotRect> slots = new ArrayList<>(17);
        // Vertical left rail: up to 7 compact icons. Height/pitch adapt to the actual
        // content height so every rail slot stays >=48dp tall and adjacent slots keep
        // a >=3dp gap even after HomePageView's centered 48dp touch expansion.
        float railLeft = 0.03f;
        float railRight = 0.18f;
        float minRailHeight = 48f / heightDp;
        float railHeight = Math.max(0.06f, minRailHeight);
        float gapNorm = Math.max(0.003f, 3f / heightDp);
        float railPitch = railHeight + gapNorm;
        float totalSpan = (LEFT_RAIL_RAIL_SLOTS - 1) * railPitch + railHeight;
        float railStartTop = Math.min(0.175f,
            Math.max(0.08f, 0.715f - totalSpan));
        for (int i = 0; i < LEFT_RAIL_RAIL_SLOTS; i++) {
            float top = railStartTop + i * railPitch;
            slots.add(new SlotRect(railLeft, top, railRight, top + railHeight));
        }
        // Bottom 2x5 thumb-zone grid (y 0.725..0.893, x 0.05..0.95).
        float cellWidth = 0.15f;
        float cellHeight = 0.068f;
        float gapX = 0.0375f;
        float startX = 0.05f;
        float rowTop0 = 0.725f;
        float rowTop1 = 0.825f;
        for (int row = 0; row < LEFT_RAIL_ROWS; row++) {
            float top = row == 0 ? rowTop0 : rowTop1;
            for (int col = 0; col < LEFT_RAIL_COLUMNS; col++) {
                float left = startX + col * (cellWidth + gapX);
                slots.add(new SlotRect(left, top, left + cellWidth, top + cellHeight));
            }
        }
        return slots;
    }

    private static List<SlotRect> buildClassicGrid(float widthDp) {
        int columns = widthDp < 360f ? 4 : 5;
        float startX = 0.05f;
        float span = 0.90f;
        float cellWidth;
        float gap;
        if (columns == 4) {
            cellWidth = 0.18f;
            gap = (span - columns * cellWidth) / (columns - 1);
        } else {
            cellWidth = 0.15f;
            gap = (span - columns * cellWidth) / (columns - 1);
        }
        float rowTop0 = 0.72f;
        float rowTop1 = 0.84f;
        float cellHeight = 0.08f;
        List<SlotRect> slots = new ArrayList<>(columns * 2);
        for (int row = 0; row < 2; row++) {
            float top = row == 0 ? rowTop0 : rowTop1;
            for (int col = 0; col < columns; col++) {
                float left = startX + col * (cellWidth + gap);
                slots.add(new SlotRect(left, top, left + cellWidth, top + cellHeight));
            }
        }
        return slots;
    }

    private static List<SlotRect> buildBottomCluster() {
        // Lower-third single-hand 3x3 reachable cluster (y 0.62..0.915).
        float cellWidth = 0.18f;
        float cellHeight = 0.075f;
        float gapX = 0.07f;
        float gapY = 0.035f;
        float startX = 0.16f;
        float startY = 0.62f;
        List<SlotRect> slots = new ArrayList<>(9);
        for (int row = 0; row < 3; row++) {
            float top = startY + row * (cellHeight + gapY);
            for (int col = 0; col < 3; col++) {
                float left = startX + col * (cellWidth + gapX);
                slots.add(new SlotRect(left, top, left + cellWidth, top + cellHeight));
            }
        }
        return slots;
    }

    private static List<SlotRect> buildFlowerArch(float widthDp, float heightDp) {
        float slot = Math.min(widthDp * 0.138f, heightDp * 0.062f);
        float radiusOuter = Math.min(widthDp * 0.405f, heightDp * 0.31f);
        float radiusInner = radiusOuter * 0.56f;
        float centerX = widthDp * 0.5f;
        float centerY = heightDp - heightDp * 0.02f - slot * 0.5f;
        List<SlotRect> slots = new ArrayList<>(FLOWER_INNER_COUNT + FLOWER_OUTER_COUNT);
        for (int i = 0; i < FLOWER_INNER_COUNT; i++) {
            float angleDeg = 180f - i * (180f / (FLOWER_INNER_COUNT - 1));
            slots.add(arcSlot(centerX, centerY, radiusInner, angleDeg, slot,
                widthDp, heightDp));
        }
        for (int i = 0; i < FLOWER_OUTER_COUNT; i++) {
            float angleDeg = 180f - i * (180f / (FLOWER_OUTER_COUNT - 1));
            slots.add(arcSlot(centerX, centerY, radiusOuter, angleDeg, slot,
                widthDp, heightDp));
        }
        return slots;
    }

    private static SlotRect arcSlot(float centerX, float centerY, float radius,
            float angleDeg, float slot, float widthDp, float heightDp) {
        double radians = Math.toRadians(angleDeg);
        double x = centerX + radius * Math.cos(radians);
        double y = centerY - radius * Math.sin(radians);
        float half = slot * 0.5f;
        float left = (float) ((x - half) / widthDp);
        float top = (float) ((y - half) / heightDp);
        float right = (float) ((x + half) / widthDp);
        float bottom = (float) ((y + half) / heightDp);
        return new SlotRect(left, top, right, bottom);
    }

    /**
     * Wraps a stack index within [0, size-1] for any delta/current value; size <= 0
     * yields 0.
     */
    public static int nextStackIndex(int current, int size, int delta) {
        if (size <= 0) {
            return 0;
        }
        long n = size;
        long index = ((current % n) + n) % n;
        long step = ((delta % n) + n) % n;
        return (int) ((index + step) % n);
    }

    /** Clamps blur percent to [0, 100] and maps linearly to [0f, 32f] pixels. */
    public static float clampBlurRadius(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return clamped * MAX_BLUR_RADIUS / 100f;
    }
}
