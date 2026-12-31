package com.monoui.app.core;

/**
 * Pure-Java ARGB pixel math for the 3-tier frameless icon knockout pipeline:
 * corner plate sampling, iterative edge-connected flood-fill knockout with
 * feathering, monochrome glyph tinting, opaque bounding boxes, and optical
 * draw scale normalization. Zero Android imports.
 */
public final class IconKnockoutMath {

    public static final int OPAQUE_ALPHA_MIN = 180;
    public static final float BASE_FILL_FRACTION = 0.80f;
    public static final float MIN_DRAW_SCALE = 0.5f;
    public static final float MAX_DRAW_SCALE = 3.0f;
    private static final float MIN_CORNER_PLATE_COVERAGE = 0.30f;
    private static final float MIN_CORNER_PLATE_AREA_COVERAGE = 0.60f;
    private static final float MIN_PERIMETER_PLATE_COVERAGE = 0.25f;
    private static final float MIN_EDGE_BAND_PLATE_COVERAGE = 0.55f;
    private static final float MIN_AGGREGATE_EDGE_PLATE_COVERAGE = 0.50f;
    private static final float MIN_OPAQUE_AREA_PLATE_COVERAGE = 0.75f;
    private static final float EVIDENCE_AREA_WEIGHT = 0.50f;
    private static final float EVIDENCE_PERIMETER_WEIGHT = 0.20f;
    private static final float EVIDENCE_CORNER_WEIGHT = 0.15f;
    private static final float EVIDENCE_EDGE_WEIGHT = 0.15f;
    private static final int BUCKET_COUNT = 16 * 16 * 16;

    private IconKnockoutMath() {
    }

    /**
     * Samples corner bands, edge-midpoint bands, whole-image opaque area, and the
     * outer 1px perimeter to distinguish true icon plates from frameless glyphs.
     * Returns dominant plate color as {r, g, b, confidencePercent in 0..100}, or
     * {0,0,0,0} unless substantial consistent plate evidence exists.
     */
    public static int[] sampleCornerPlateColor(int[] pixels, int w, int h) {
        if (pixels == null || w <= 0 || h <= 0 || (long) w * h > pixels.length) {
            return new int[] {0, 0, 0, 0};
        }
        long totalPixels = (long) w * h;
        long opaqueArea = 0L;
        long perimeterTotal = 0L;
        long perimeterOpaque = 0L;
        int total = (int) totalPixels;
        for (int i = 0; i < total; i++) {
            int p = pixels[i];
            boolean opaque = ((p >>> 24) & 0xFF) >= OPAQUE_ALPHA_MIN;
            if (opaque) {
                opaqueArea++;
            }
            int x = i % w;
            int y = i / w;
            if (x == 0 || x == w - 1 || y == 0 || y == h - 1) {
                perimeterTotal++;
                if (opaque) {
                    perimeterOpaque++;
                }
            }
        }

        int band = Math.max(1, Math.min(w, h) / 14);
        band = Math.min(band, Math.min(w, h));
        long[] bucketR = new long[BUCKET_COUNT];
        long[] bucketG = new long[BUCKET_COUNT];
        long[] bucketB = new long[BUCKET_COUNT];
        int[] bucketN = new int[BUCKET_COUNT];
        // counters: 0 cornerTotal, 1 cornerOpaque, 2 edgeTotal, 3 edgeOpaque,
        // 4 opaqueSampleTotal, 5..8 per-edge totals, 9..12 per-edge opaque totals
        int[] counters = new int[13];
        scanRegion(pixels, w, h, 0, 0, band, band, true, -1, bucketR, bucketG, bucketB,
            bucketN, counters);
        scanRegion(pixels, w, h, w - band, 0, w, band, true, -1,
            bucketR, bucketG, bucketB, bucketN, counters);
        scanRegion(pixels, w, h, 0, h - band, band, h, true, -1,
            bucketR, bucketG, bucketB, bucketN, counters);
        scanRegion(pixels, w, h, w - band, h - band, w, h, true, -1,
            bucketR, bucketG, bucketB, bucketN, counters);
        int cornerTotal = counters[0];
        int cornerOpaque = counters[1];

        int midX = Math.max(0, (w - band) / 2);
        int midRight = Math.min(w, midX + band);
        int midY = Math.max(0, (h - band) / 2);
        int midBottom = Math.min(h, midY + band);
        scanRegion(pixels, w, h, midX, 0, midRight, band, false, 0,
            bucketR, bucketG, bucketB, bucketN, counters);
        scanRegion(pixels, w, h, midX, h - band, midRight, h, false, 1,
            bucketR, bucketG, bucketB, bucketN, counters);
        scanRegion(pixels, w, h, 0, midY, band, midBottom, false, 2,
            bucketR, bucketG, bucketB, bucketN, counters);
        scanRegion(pixels, w, h, w - band, midY, w, midBottom, false, 3,
            bucketR, bucketG, bucketB, bucketN, counters);
        int edgeTotal = counters[2];
        int edgeOpaque = counters[3];
        int opaqueTotal = counters[4];

        float areaCoverage = totalPixels > 0
            ? (float) ((double) opaqueArea / (double) totalPixels) : 0f;
        float perimeterCoverage = perimeterTotal > 0
            ? (float) ((double) perimeterOpaque / (double) perimeterTotal) : 0f;
        float cornerCoverage = cornerTotal > 0
            ? (float) cornerOpaque / cornerTotal : 0f;
        float aggregateEdgeCoverage = edgeTotal > 0
            ? (float) edgeOpaque / edgeTotal : 0f;
        float minEdgeCoverage = 1f;
        boolean allEdgeBandsPresent = true;
        for (int edge = 0; edge < 4; edge++) {
            int edgeBandTotal = counters[5 + edge];
            if (edgeBandTotal <= 0) {
                allEdgeBandsPresent = false;
                minEdgeCoverage = 0f;
            } else {
                float coverage = (float) counters[9 + edge] / edgeBandTotal;
                if (coverage < minEdgeCoverage) {
                    minEdgeCoverage = coverage;
                }
            }
        }
        boolean cornerPlate = areaCoverage >= MIN_CORNER_PLATE_AREA_COVERAGE
            && cornerCoverage >= MIN_CORNER_PLATE_COVERAGE
            && perimeterCoverage >= MIN_PERIMETER_PLATE_COVERAGE
            && aggregateEdgeCoverage >= MIN_AGGREGATE_EDGE_PLATE_COVERAGE;
        boolean perimeterPlate = areaCoverage >= MIN_OPAQUE_AREA_PLATE_COVERAGE
            && perimeterCoverage >= MIN_PERIMETER_PLATE_COVERAGE
            && allEdgeBandsPresent
            && minEdgeCoverage >= MIN_EDGE_BAND_PLATE_COVERAGE;
        if (!cornerPlate && !perimeterPlate) {
            return new int[] {0, 0, 0, 0};
        }
        if (opaqueTotal <= 0) {
            return new int[] {0, 0, 0, 0};
        }

        int dominantBucket = -1;
        int dominantCount = 0;
        for (int i = 0; i < BUCKET_COUNT; i++) {
            if (bucketN[i] > dominantCount) {
                dominantCount = bucketN[i];
                dominantBucket = i;
            }
        }
        if (dominantBucket < 0 || dominantCount <= 0) {
            return new int[] {0, 0, 0, 0};
        }
        int r = clampChannel((int) Math.round((double) bucketR[dominantBucket] / dominantCount));
        int g = clampChannel((int) Math.round((double) bucketG[dominantBucket] / dominantCount));
        int b = clampChannel((int) Math.round((double) bucketB[dominantBucket] / dominantCount));
        float colorConsistency = (float) dominantCount / opaqueTotal;
        float evidence = EVIDENCE_AREA_WEIGHT * areaCoverage
            + EVIDENCE_PERIMETER_WEIGHT * perimeterCoverage
            + EVIDENCE_CORNER_WEIGHT * cornerCoverage
            + EVIDENCE_EDGE_WEIGHT * aggregateEdgeCoverage;
        evidence = Math.max(0f, Math.min(1f, evidence));
        int confidence = (int) Math.round(100.0 * colorConsistency * evidence);
        confidence = Math.max(0, Math.min(100, confidence));
        return new int[] {r, g, b, confidence};
    }

    private static void scanRegion(int[] pixels, int w, int h, int x0, int y0, int x1, int y1,
            boolean corner, int edgeIndex, long[] bucketR, long[] bucketG, long[] bucketB,
            int[] bucketN, int[] counters) {
        int startX = Math.max(0, x0);
        int endX = Math.min(w, x1);
        int startY = Math.max(0, y0);
        int endY = Math.min(h, y1);
        for (int y = startY; y < endY; y++) {
            for (int x = startX; x < endX; x++) {
                if (corner) {
                    counters[0]++;
                } else {
                    counters[2]++;
                    if (edgeIndex >= 0 && edgeIndex < 4) {
                        counters[5 + edgeIndex]++;
                    }
                }
                int p = pixels[y * w + x];
                if (((p >>> 24) & 0xFF) >= OPAQUE_ALPHA_MIN) {
                    if (corner) {
                        counters[1]++;
                    } else {
                        counters[3]++;
                        if (edgeIndex >= 0 && edgeIndex < 4) {
                            counters[9 + edgeIndex]++;
                        }
                    }
                    counters[4]++;
                    addBucket(p, bucketR, bucketG, bucketB, bucketN);
                }
            }
        }
    }

    private static void addBucket(int pixel, long[] bucketR, long[] bucketG, long[] bucketB,
            int[] bucketN) {
        int r = (pixel >>> 16) & 0xFF;
        int g = (pixel >>> 8) & 0xFF;
        int b = pixel & 0xFF;
        int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
        bucketR[key] += r;
        bucketG[key] += g;
        bucketB[key] += b;
        bucketN[key]++;
    }

    /**
     * Iteratively removes edge-connected background plate pixels matching the
     * sampled bg color. Pixels at Euclidean RGB distance <= threshold become fully
     * transparent; pixels in (threshold, threshold + featherRange] get linearly
     * scaled original alpha; interior enclosed logo details are preserved because
     * the fill starts only at the perimeter. Non-recursive and safe for large arrays.
     */
    public static void knockoutBackgroundToAlpha(int[] pixels, int w, int h, int bgR, int bgG,
            int bgB, int threshold, int featherRange) {
        if (pixels == null || w <= 0 || h <= 0) {
            return;
        }
        long totalPixels = (long) w * h;
        if (totalPixels <= 0 || totalPixels > pixels.length || totalPixels > Integer.MAX_VALUE) {
            return;
        }
        int count = (int) totalPixels;
        int br = clampChannel(bgR);
        int bg = clampChannel(bgG);
        int bb = clampChannel(bgB);
        int hardThreshold = Math.max(0, threshold);
        int feather = Math.max(0, featherRange);
        long cutoffLong = (long) hardThreshold + (long) feather;
        // Max possible RGB Euclidean distance is sqrt(3 * 255^2) ~= 441.7.
        long cutoffSq = cutoffLong >= 1000L ? Long.MAX_VALUE : cutoffLong * cutoffLong;
        long thresholdSq = hardThreshold >= 1000 ? Long.MAX_VALUE
            : (long) hardThreshold * hardThreshold;

        boolean[] visited = new boolean[count];
        IntStack stack = new IntStack(Math.min(count, 4096));

        // Seed from every perimeter pixel.
        for (int x = 0; x < w; x++) {
            seedPerimeterPixel(pixels, visited, stack, x, br, bg, bb, cutoffSq);
            seedPerimeterPixel(pixels, visited, stack, (h - 1) * w + x, br, bg, bb, cutoffSq);
        }
        for (int y = 1; y < h - 1; y++) {
            seedPerimeterPixel(pixels, visited, stack, y * w, br, bg, bb, cutoffSq);
            seedPerimeterPixel(pixels, visited, stack, y * w + (w - 1), br, bg, bb, cutoffSq);
        }

        while (!stack.isEmpty()) {
            int index = stack.pop();
            int x = index % w;
            int y = index / w;
            int pixel = pixels[index];
            int alpha = (pixel >>> 24) & 0xFF;
            if (alpha > 0) {
                int r = (pixel >>> 16) & 0xFF;
                int g = (pixel >>> 8) & 0xFF;
                int b = pixel & 0xFF;
                long distSq = squaredDistance(r, g, b, br, bg, bb);
                if (distSq <= thresholdSq) {
                    pixels[index] = pixel & 0x00FFFFFF;
                } else if (feather > 0 && distSq <= cutoffSq) {
                    double dist = Math.sqrt((double) distSq);
                    double ratio = (dist - hardThreshold) / feather;
                    if (ratio < 0.0) {
                        ratio = 0.0;
                    } else if (ratio > 1.0) {
                        ratio = 1.0;
                    }
                    int newAlpha = (int) Math.round(alpha * ratio);
                    newAlpha = Math.max(0, Math.min(alpha, newAlpha));
                    pixels[index] = (newAlpha << 24) | (pixel & 0x00FFFFFF);
                }
            }
            // 4-connected neighbors.
            if (x > 0) {
                enqueueNeighbor(pixels, w, visited, stack, index - 1, br, bg, bb, cutoffSq);
            }
            if (x < w - 1) {
                enqueueNeighbor(pixels, w, visited, stack, index + 1, br, bg, bb, cutoffSq);
            }
            if (y > 0) {
                enqueueNeighbor(pixels, w, visited, stack, index - w, br, bg, bb, cutoffSq);
            }
            if (y < h - 1) {
                enqueueNeighbor(pixels, w, visited, stack, index + w, br, bg, bb, cutoffSq);
            }
        }
    }

    private static void seedPerimeterPixel(int[] pixels, boolean[] visited, IntStack stack,
            int index, int br, int bg, int bb, long cutoffSq) {
        if (visited[index]) {
            return;
        }
        visited[index] = true;
        if (matchesBackground(pixels[index], br, bg, bb, cutoffSq)) {
            stack.push(index);
        }
    }

    private static void enqueueNeighbor(int[] pixels, int w, boolean[] visited, IntStack stack,
            int index, int br, int bg, int bb, long cutoffSq) {
        if (visited[index]) {
            return;
        }
        visited[index] = true;
        if (matchesBackground(pixels[index], br, bg, bb, cutoffSq)) {
            stack.push(index);
        }
    }

    private static boolean matchesBackground(int pixel, int br, int bg, int bb, long cutoffSq) {
        int alpha = (pixel >>> 24) & 0xFF;
        if (alpha == 0) {
            return true;
        }
        int r = (pixel >>> 16) & 0xFF;
        int g = (pixel >>> 8) & 0xFF;
        int b = pixel & 0xFF;
        return squaredDistance(r, g, b, br, bg, bb) <= cutoffSq;
    }

    private static long squaredDistance(int r, int g, int b, int br, int bg, int bb) {
        long dr = r - br;
        long dg = g - bg;
        long db = b - bb;
        return dr * dr + dg * dg + db * db;
    }

    /**
     * Converts visible pixels to a monochrome glyph in glyphRgb (lower 24 bits)
     * while preserving source alpha/antialiasing. Opaque pixels always stay fully
     * opaque (dark silhouettes are never wiped out). In high-contrast mode,
     * partial-alpha edge pixels receive an S-curve luminance contrast boost.
     * Transparent pixels remain fully transparent.
     */
    public static void convertToMonochromeGlyph(int[] pixels, int w, int h, int glyphRgb,
            boolean highContrast) {
        if (pixels == null || w <= 0 || h <= 0) {
            return;
        }
        long total = (long) w * h;
        if (total <= 0) {
            return;
        }
        int count = (int) Math.min(pixels.length, total);
        int gr = (glyphRgb >> 16) & 0xFF;
        int gg = (glyphRgb >> 8) & 0xFF;
        int gb = glyphRgb & 0xFF;
        int rgb = (gr << 16) | (gg << 8) | gb;
        for (int i = 0; i < count; i++) {
            int pixel = pixels[i];
            int alpha = (pixel >>> 24) & 0xFF;
            if (alpha == 0) {
                pixels[i] = 0;
                continue;
            }
            int outAlpha;
            if (alpha == 255) {
                outAlpha = 255;
            } else if (highContrast) {
                int r = (pixel >>> 16) & 0xFF;
                int g = (pixel >>> 8) & 0xFF;
                int b = pixel & 0xFF;
                double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
                double smooth = lum * lum * (3.0 - 2.0 * lum);
                outAlpha = (int) Math.round(alpha * (0.25 + 0.75 * smooth));
                outAlpha = Math.max(0, Math.min(alpha, outAlpha));
            } else {
                outAlpha = alpha;
            }
            pixels[i] = (outAlpha << 24) | rgb;
        }
    }

    /**
     * Returns {left, top, right, bottom} (right/bottom exclusive) of pixels with
     * alpha >= alphaMin, or {0, 0, w, h} when no pixel qualifies / input invalid.
     */
    public static int[] computeOpaqueBoundingBox(int[] pixels, int w, int h, int alphaMin) {
        if (w <= 0 || h <= 0) {
            return new int[] {0, 0, Math.max(0, w), Math.max(0, h)};
        }
        if (pixels == null || pixels.length == 0) {
            return new int[] {0, 0, w, h};
        }
        int minAlpha = Math.max(0, Math.min(255, alphaMin));
        long total = (long) w * h;
        int count = (int) Math.min(pixels.length, total);
        int left = w;
        int top = h;
        int right = -1;
        int bottom = -1;
        for (int i = 0; i < count; i++) {
            int alpha = (pixels[i] >>> 24) & 0xFF;
            if (alpha < minAlpha) {
                continue;
            }
            int x = i % w;
            int y = i / w;
            if (x < left) {
                left = x;
            }
            if (x > right) {
                right = x;
            }
            if (y < top) {
                top = y;
            }
            if (y > bottom) {
                bottom = y;
            }
        }
        if (right < 0 || bottom < 0) {
            return new int[] {0, 0, w, h};
        }
        return new int[] {left, top, right + 1, bottom + 1};
    }

    /**
     * Computes an aspect-preserving uniform draw scale clamped to [0.5, 3.0] so
     * the max(contentW, contentH) dimension fills ~80% of targetBoxPx, multiplied
     * by userScale. Invalid inputs degrade safely to 1.0f.
     */
    public static float computeOpticalDrawScale(int contentW, int contentH, int targetBoxPx,
            float userScale) {
        if (contentW <= 0 || contentH <= 0 || targetBoxPx <= 0) {
            return 1.0f;
        }
        float scale = (!Float.isFinite(userScale) || userScale <= 0f) ? 1.0f : userScale;
        int maxContent = Math.max(contentW, contentH);
        float raw = (BASE_FILL_FRACTION * targetBoxPx / (float) maxContent) * scale;
        if (!Float.isFinite(raw)) {
            return 1.0f;
        }
        if (raw < MIN_DRAW_SCALE) {
            return MIN_DRAW_SCALE;
        }
        if (raw > MAX_DRAW_SCALE) {
            return MAX_DRAW_SCALE;
        }
        return raw;
    }

    private static int clampChannel(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 255) {
            return 255;
        }
        return value;
    }

    private static final class IntStack {
        private int[] data;
        private int size;

        IntStack(int initialCapacity) {
            data = new int[Math.max(16, initialCapacity)];
        }

        void push(int value) {
            if (size == data.length) {
                int[] grown = new int[data.length * 2];
                System.arraycopy(data, 0, grown, 0, data.length);
                data = grown;
            }
            data[size++] = value;
        }

        int pop() {
            return data[--size];
        }

        boolean isEmpty() {
            return size == 0;
        }
    }
}
