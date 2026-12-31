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

    /** Reserved bottom band (dp) keeping slots above the 60dp search-pill zone. */
    public static final float SEARCH_PILL_RESERVE_DP = 68f;
    private static final float FALLBACK_WIDTH_DP = 360f;
    private static final float FALLBACK_HEIGHT_DP = 800f;
    private static final int LEFT_RAIL_RAIL_SLOTS = 7;
    private static final int LEFT_RAIL_COLUMNS = 5;
    private static final int FLOWER_INNER_COUNT = 5;
    private static final int FLOWER_OUTER_COUNT = 7;
    private static final float MIN_TOUCH_DP = 48f;
    private static final float MIN_TOP_NORM = 0.02f;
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
                all = buildClassicGrid(width, height);
                break;
            case BOTTOM_CLUSTER:
                all = buildBottomCluster(width, height);
                break;
            case FLOWER_ARCH:
                all = buildFlowerArch(width, height);
                break;
            case LEFT_RAIL:
            default:
                all = buildLeftRail(width, height);
                break;
        }
        int requested = Math.max(0, slotCount);
        int count = Math.min(requested, all.size());
        return new ArrayList<>(all.subList(0, count));
    }

    private static List<SlotRect> buildLeftRail(float widthDp, float heightDp) {
        List<SlotRect> slots = new ArrayList<>(17);
        int gridColumns = LEFT_RAIL_COLUMNS;
        float cellWidth = 0.15f;
        float gapX = 0.0375f;
        if (widthDp * cellWidth < MIN_TOUCH_DP) {
            gridColumns = 4;
            cellWidth = 0.18f;
            gapX = 0.06f;
            if (widthDp * cellWidth < MIN_TOUCH_DP) {
                gridColumns = 3;
                cellWidth = 0.24f;
                gapX = 0.09f;
                if (widthDp * cellWidth < MIN_TOUCH_DP) {
                    gridColumns = 2;
                    cellWidth = 0.42f;
                    gapX = 0.06f;
                }
            }
        }
        List<SlotRect> grid = buildAnchoredGrid(
            gridColumns, 2, cellWidth, gapX, 0.05f,
            0.068f, 0.032f, 0.893f, heightDp);
        float gridTop = grid.isEmpty() ? 0.715f : minTop(grid);
        // Vertical left rail: up to 7 compact icons. Height/pitch adapt to the
        // actual content height so every rail slot stays >=48dp tall with a >=3dp
        // gap; capacity shrinks when the rail cannot fit above the bottom grid.
        float railLeft = 0.03f;
        float railRight = 0.18f;
        float railHeight = Math.max(0.06f, MIN_TOUCH_DP / heightDp);
        float gapNorm = Math.max(0.003f, 3f / heightDp);
        float railPitch = railHeight + gapNorm;
        float railStartTop = 0.175f;
        int railCount = 0;
        if (gridTop > railStartTop) {
            double fit = (gridTop - railStartTop + gapNorm) / (railHeight + gapNorm);
            railCount = (int) Math.floor(fit + 1e-5);
            if (railCount > LEFT_RAIL_RAIL_SLOTS) {
                railCount = LEFT_RAIL_RAIL_SLOTS;
            }
        }
        while (railCount > 0) {
            float lastBottom = railStartTop + (railCount - 1) * railPitch + railHeight;
            if (lastBottom <= gridTop + 1e-6f) {
                break;
            }
            railCount--;
        }
        for (int i = 0; i < railCount; i++) {
            float top = railStartTop + i * railPitch;
            slots.add(new SlotRect(railLeft, top, railRight, top + railHeight));
        }
        slots.addAll(grid);
        return slots;
    }

    private static List<SlotRect> buildClassicGrid(float widthDp, float heightDp) {
        int columns = widthDp < 360f ? 4 : 5;
        float startX = 0.05f;
        float span = 0.90f;
        float cellWidth = columns == 4 ? 0.18f : 0.15f;
        float gap = (span - columns * cellWidth) / (columns - 1);
        if (widthDp * cellWidth < MIN_TOUCH_DP) {
            columns = 3;
            cellWidth = 0.24f;
            gap = 0.09f;
            if (widthDp * cellWidth < MIN_TOUCH_DP) {
                columns = 2;
                cellWidth = 0.42f;
                gap = 0.06f;
            }
        }
        return buildAnchoredGrid(columns, 2, cellWidth, gap, startX,
            0.08f, 0.04f, 0.92f, heightDp);
    }

    private static List<SlotRect> buildBottomCluster(float widthDp, float heightDp) {
        // Lower-third single-hand 3x3 reachable cluster anchored near bottom.
        int columns = 3;
        float cellWidth = 0.18f;
        float gapX = 0.07f;
        float startX = 0.16f;
        if (widthDp * cellWidth < MIN_TOUCH_DP) {
            columns = 2;
            cellWidth = 0.28f;
            gapX = 0.08f;
            startX = 0.18f;
            if (widthDp * cellWidth < MIN_TOUCH_DP) {
                columns = 1;
                cellWidth = 0.36f;
                gapX = 0f;
                startX = 0.32f;
            }
        }
        return buildAnchoredGrid(columns, 3, cellWidth, gapX, startX,
            0.075f, 0.035f, 0.915f, heightDp);
    }

    private static List<SlotRect> buildAnchoredGrid(int columns, int rowsWanted, float cellWidth,
            float gapX, float startX, float baseRowHeight, float gapY, float bottomNorm,
            float heightDp) {
        List<SlotRect> slots = new ArrayList<>(columns * rowsWanted);
        float rowHeight = Math.max(baseRowHeight, MIN_TOUCH_DP / heightDp);
        float reserveBottomNorm = (heightDp - SEARCH_PILL_RESERVE_DP) / heightDp;
        float effectiveBottom = Math.min(bottomNorm, reserveBottomNorm);
        if (effectiveBottom <= MIN_TOP_NORM) {
            return slots;
        }
        float[] tops = new float[rowsWanted];
        tops[rowsWanted - 1] = effectiveBottom - rowHeight;
        for (int row = rowsWanted - 2; row >= 0; row--) {
            tops[row] = tops[row + 1] - rowHeight - gapY;
        }
        int firstRow = 0;
        while (firstRow < rowsWanted && tops[firstRow] < MIN_TOP_NORM) {
            firstRow++;
        }
        if (firstRow >= rowsWanted) {
            return slots;
        }
        for (int row = firstRow; row < rowsWanted; row++) {
            float top = tops[row];
            float bottom = top + rowHeight;
            for (int col = 0; col < columns; col++) {
                float left = startX + col * (cellWidth + gapX);
                slots.add(new SlotRect(left, top, left + cellWidth, bottom));
            }
        }
        return slots;
    }

    private static float minTop(List<SlotRect> slots) {
        float min = 1f;
        for (SlotRect slot : slots) {
            if (slot.top < min) {
                min = slot.top;
            }
        }
        return min;
    }

    private static List<SlotRect> buildFlowerArch(float widthDp, float heightDp) {
        List<SlotRect> slots = new ArrayList<>(FLOWER_INNER_COUNT + FLOWER_OUTER_COUNT);
        float baseSlot = Math.min(widthDp * 0.138f, heightDp * 0.062f);
        float slot = Math.max(MIN_TOUCH_DP, baseSlot);
        float centerX = widthDp * 0.5f;
        float naturalCenterY = heightDp - heightDp * 0.02f - slot * 0.5f;
        float reservedCenterY = heightDp - SEARCH_PILL_RESERVE_DP - slot * 0.5f;
        float centerY = Math.min(naturalCenterY, reservedCenterY);
        float maxRadiusByWidth = widthDp * 0.5f - slot * 0.5f - widthDp * 0.02f;
        float maxRadiusByHeight = centerY - heightDp * 0.02f - slot * 0.5f;
        float topMarginNorm = Math.min(0.55f, 0.55f * heightDp / 800f);
        float maxRadiusByTop = centerY - topMarginNorm * heightDp - slot * 0.5f;
        float radiusLimit = Math.min(Math.min(maxRadiusByWidth, maxRadiusByHeight),
            maxRadiusByTop);
        if (radiusLimit <= 0f) {
            return slots;
        }
        float gap = Math.max(2f, Math.min(8f, slot * 0.08f));
        float spacing = slot + gap;
        float baseOuter = Math.min(widthDp * 0.405f, heightDp * 0.31f);
        float baseInner = baseOuter * 0.56f;
        int innerCount = FLOWER_INNER_COUNT;
        int outerCount = FLOWER_OUTER_COUNT;
        float radiusInner;
        float radiusOuter;
        float baseSpacing = slot + 1f;
        float baseReqInner = requiredArcRadius(innerCount, baseSpacing);
        float baseReqOuter = requiredArcRadius(outerCount, baseSpacing);
        float reqInner = requiredArcRadius(innerCount, spacing);
        float reqOuter = requiredArcRadius(outerCount, spacing);
        if (baseOuter <= radiusLimit && baseInner >= baseReqInner
                && baseOuter - baseInner >= baseSpacing && baseOuter >= baseReqOuter) {
            radiusInner = baseInner;
            radiusOuter = baseOuter;
        } else {
            float candidateInner = reqInner;
            float candidateOuter = Math.max(reqOuter, candidateInner + spacing);
            if (candidateOuter <= radiusLimit) {
                radiusInner = candidateInner;
                radiusOuter = candidateOuter;
            } else {
                int bestInner = 0;
                int bestOuter = 0;
                float bestInnerRadius = 0f;
                float bestOuterRadius = 0f;
                int bestTotal = -1;
                for (int in = FLOWER_INNER_COUNT; in >= 0; in--) {
                    float ri = requiredArcRadius(in, spacing);
                    if (in > 0 && ri > radiusLimit) {
                        continue;
                    }
                    for (int out = FLOWER_OUTER_COUNT; out >= 0; out--) {
                        if (in == 0 && out == 0) {
                            continue;
                        }
                        float ro = requiredArcRadius(out, spacing);
                        if (out > 0 && ro > radiusLimit) {
                            continue;
                        }
                        float r2Need;
                        if (in > 0 && out > 0) {
                            r2Need = Math.max(ro, ri + spacing);
                        } else if (out > 0) {
                            r2Need = ro;
                        } else {
                            r2Need = 0f;
                        }
                        if (out > 0 && r2Need > radiusLimit) {
                            continue;
                        }
                        int total = in + out;
                        if (total > bestTotal) {
                            bestTotal = total;
                            bestInner = in;
                            bestOuter = out;
                            bestInnerRadius = ri;
                            bestOuterRadius = out > 0 ? r2Need : 0f;
                        }
                    }
                }
                if (bestTotal <= 0) {
                    return slots;
                }
                innerCount = bestInner;
                outerCount = bestOuter;
                radiusInner = bestInnerRadius;
                radiusOuter = bestOuterRadius;
            }
        }
        for (int i = 0; i < innerCount; i++) {
            float angleDeg = arcAngle(i, innerCount);
            slots.add(arcSlot(centerX, centerY, radiusInner, angleDeg, slot,
                widthDp, heightDp));
        }
        for (int i = 0; i < outerCount; i++) {
            float angleDeg = arcAngle(i, outerCount);
            slots.add(arcSlot(centerX, centerY, radiusOuter, angleDeg, slot,
                widthDp, heightDp));
        }
        return slots;
    }

    private static float requiredArcRadius(int count, float spacing) {
        if (count <= 1) {
            return 0f;
        }
        double step = Math.PI / (count - 1);
        double minMaxAxisDelta = Double.MAX_VALUE;
        for (int i = 0; i < count - 1; i++) {
            double a = i * step;
            double b = (i + 1) * step;
            double dx = Math.abs(Math.cos(a) - Math.cos(b));
            double dy = Math.abs(Math.sin(a) - Math.sin(b));
            minMaxAxisDelta = Math.min(minMaxAxisDelta, Math.max(dx, dy));
        }
        if (minMaxAxisDelta < 1e-6) {
            return 0f;
        }
        return (float) (spacing / minMaxAxisDelta);
    }

    private static float arcAngle(int index, int count) {
        if (count <= 1) {
            return 90f;
        }
        return 180f - index * (180f / (count - 1));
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
