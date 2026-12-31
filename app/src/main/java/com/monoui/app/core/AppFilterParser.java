package com.monoui.app.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Pure-Java XXE-hardened, resource-bounded parser for launcher icon pack
 * appfilter.xml files. Zero Android imports so the same bounded builder handles
 * both plain-text XML streams (assets/res/raw) and binary compiled res/xml
 * events fed by Android's XmlPullParser.
 */
public final class AppFilterParser {

    public static final int MAX_INPUT_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ITEM_ENTRIES = 30000;
    public static final int MAX_DRAWABLE_NAME_LENGTH = 128;
    public static final float MIN_SCALE_FACTOR = 0.4f;
    public static final float MAX_SCALE_FACTOR = 1.3f;
    public static final float DEFAULT_SCALE_FACTOR = 1.0f;
    private static final int MAX_CALENDAR_ENTRIES = 30000;
    private static final int MAX_ICONBACK_ATTRIBUTES = 64;
    private static final Pattern FORBIDDEN_DECLARATION =
        Pattern.compile("<!\\s*(?:DOCTYPE|ENTITY)", Pattern.CASE_INSENSITIVE);

    private AppFilterParser() {
    }

    /**
     * Parses an appfilter XML stream with hard limits: 2 MB maximum input,
     * DOCTYPE/ENTITY declarations rejected, external entities disabled, and at
     * most 30,000 item entries. Malformed item entries are ignored; malformed XML
     * or XXE attempts throw IllegalArgumentException.
     */
    public static AppFilterData parseXmlStream(InputStream in) throws IllegalArgumentException {
        if (in == null) {
            throw new IllegalArgumentException("InputStream must not be null");
        }
        String xml;
        try {
            xml = readBoundedUtf8(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to read appfilter stream", e);
        }
        if (xml == null) {
            throw new IllegalArgumentException("Unable to decode appfilter stream");
        }
        if (FORBIDDEN_DECLARATION.matcher(xml).find()) {
            throw new IllegalArgumentException("DOCTYPE/ENTITY declarations are not allowed");
        }
        AppFilterBuilder builder = new AppFilterBuilder();
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            try {
                factory.setNamespaceAware(true);
            } catch (Throwable ignored) {
                // Best effort; local names fall back to qName in the handler.
            }
            setFeatureQuietly(factory, javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING,
                true);
            setFeatureQuietly(factory, "http://apache.org/xml/features/disallow-doctype-decl",
                true);
            setFeatureQuietly(factory,
                "http://xml.org/sax/features/external-general-entities", false);
            setFeatureQuietly(factory,
                "http://xml.org/sax/features/external-parameter-entities", false);
            try {
                factory.setXIncludeAware(false);
            } catch (Throwable ignored) {
                // Optional hardening; unsupported on some parsers.
            }
            try {
                factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd",
                    false);
            } catch (Throwable ignored) {
                // Optional hardening; some Android parsers do not expose this feature.
            }
            javax.xml.parsers.SAXParser parser = factory.newSAXParser();
            try {
                parser.setProperty("http://xml.org/sax/properties/lexical-handler", null);
            } catch (Throwable ignored) {
                // Not supported everywhere; not required for security.
            }
            DefaultHandler handler = new DefaultHandler() {
                @Override
                public void startElement(String uri, String localName, String qName,
                        Attributes attributes) {
                    String tag = localName;
                    if (tag == null || tag.isEmpty()) {
                        tag = stripPrefix(qName);
                    }
                    Map<String, String> attrs = new LinkedHashMap<>();
                    if (attributes != null) {
                        for (int i = 0; i < attributes.getLength(); i++) {
                            String key = attributes.getLocalName(i);
                            if (key == null || key.isEmpty()) {
                                key = stripPrefix(attributes.getQName(i));
                            }
                            if (key == null || key.isEmpty()) {
                                continue;
                            }
                            attrs.put(key, attributes.getValue(i));
                        }
                    }
                    builder.onElement(tag, attrs);
                }
            };
            InputSource source = new InputSource(new StringReader(xml));
            parser.parse(source, handler);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException("Malformed or unsafe appfilter XML", e);
        }
        return builder.build();
    }

    private static void setFeatureQuietly(SAXParserFactory factory, String feature,
            boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (Throwable ignored) {
            // Unsupported features are compensated by bounded reading + pre-scan.
        }
    }

    private static String stripPrefix(String qName) {
        if (qName == null) {
            return "";
        }
        int colon = qName.lastIndexOf(':');
        return colon >= 0 ? qName.substring(colon + 1) : qName;
    }

    private static String readBoundedUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (read == 0) {
                continue;
            }
            total += read;
            if (total > MAX_INPUT_BYTES) {
                throw new IllegalArgumentException("Input exceeds 2 MB appfilter limit");
            }
            out.write(buffer, 0, read);
        }
        byte[] bytes = out.toByteArray();
        // Strip an optional UTF-8 BOM.
        int offset = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        return new String(bytes, offset, bytes.length - offset, StandardCharsets.UTF_8);
    }

    /**
     * Event-fed builder with identical validation/capping for SAX and Android
     * XmlPullParser input. Not thread-safe.
     */
    public static final class AppFilterBuilder {
        private final Map<String, String> componentToDrawable = new HashMap<>();
        private final Map<String, String> packageFallbackDrawable = new HashMap<>();
        private final Map<String, String> calendarPrefixes = new HashMap<>();
        private final List<String> iconBacks = new ArrayList<>();
        private String iconMask;
        private String iconUpon;
        private float scaleFactor = DEFAULT_SCALE_FACTOR;
        private int itemCount;
        private int calendarCount;

        public AppFilterBuilder() {
        }

        /**
         * Feeds one XML element. Local name is matched case-insensitively and
         * attribute lookup is case-insensitive; malformed attributes are ignored.
         */
        public void onElement(String localName, Map<String, String> attributes) {
            if (localName == null) {
                return;
            }
            String tag = localName.trim().toLowerCase(Locale.ROOT);
            if (tag.isEmpty()) {
                return;
            }
            Map<String, String> attrs = attributes != null ? attributes : Collections.emptyMap();
            switch (tag) {
                case "item":
                    if (itemCount >= MAX_ITEM_ENTRIES) {
                        return;
                    }
                    itemCount++;
                    handleItem(attrs);
                    break;
                case "calendar":
                    if (calendarCount >= MAX_CALENDAR_ENTRIES) {
                        return;
                    }
                    calendarCount++;
                    handleCalendar(attrs);
                    break;
                case "scale":
                    handleScale(attrs);
                    break;
                case "iconback":
                    handleIconBack(attrs);
                    break;
                case "iconmask":
                    handleIconMask(attrs);
                    break;
                case "iconupon":
                    handleIconUpon(attrs);
                    break;
                default:
                    break;
            }
        }

        private void handleItem(Map<String, String> attrs) {
            String component = normalizeComponent(getAttr(attrs, "component"));
            String drawable = validateDrawableName(getAttr(attrs, "drawable"));
            if (component == null || drawable == null) {
                return;
            }
            componentToDrawable.put(component, drawable);
            String pkg = packageOf(component);
            if (pkg != null && !packageFallbackDrawable.containsKey(pkg)) {
                packageFallbackDrawable.put(pkg, drawable);
            }
        }

        private void handleCalendar(Map<String, String> attrs) {
            String component = normalizeComponent(getAttr(attrs, "component"));
            String prefix = validateDrawableName(getAttr(attrs, "prefix"));
            if (component == null || prefix == null) {
                return;
            }
            calendarPrefixes.put(component, prefix);
        }

        private void handleScale(Map<String, String> attrs) {
            String raw = getAttr(attrs, "factor");
            if (raw == null) {
                return;
            }
            try {
                float parsed = Float.parseFloat(raw.trim());
                if (!Float.isFinite(parsed)) {
                    return;
                }
                scaleFactor = Math.max(MIN_SCALE_FACTOR, Math.min(MAX_SCALE_FACTOR, parsed));
            } catch (NumberFormatException ignored) {
                // Ignore malformed scale values, preserving prior/default scale.
            }
        }

        private void handleIconBack(Map<String, String> attrs) {
            String img = validateDrawableName(getAttr(attrs, "img"));
            if (img != null) {
                iconBacks.add(img);
            }
            for (int i = 1; i <= MAX_ICONBACK_ATTRIBUTES; i++) {
                String value = validateDrawableName(getAttr(attrs, "img" + i));
                if (value != null) {
                    iconBacks.add(value);
                }
            }
        }

        private void handleIconMask(Map<String, String> attrs) {
            String value = validateDrawableName(getAttr(attrs, "mask"));
            if (value == null) {
                value = validateDrawableName(getAttr(attrs, "img"));
            }
            if (value != null) {
                iconMask = value;
            }
        }

        private void handleIconUpon(Map<String, String> attrs) {
            String value = validateDrawableName(getAttr(attrs, "upon"));
            if (value == null) {
                value = validateDrawableName(getAttr(attrs, "img"));
            }
            if (value != null) {
                iconUpon = value;
            }
        }

        /** Returns an immutable snapshot of everything fed so far. */
        public AppFilterData build() {
            return new AppFilterData(
                new HashMap<>(componentToDrawable),
                new HashMap<>(packageFallbackDrawable),
                new HashMap<>(calendarPrefixes),
                new ArrayList<>(iconBacks),
                iconMask,
                iconUpon,
                scaleFactor);
        }
    }

    private static String getAttr(Map<String, String> attrs, String name) {
        if (attrs == null || name == null) {
            return null;
        }
        String direct = attrs.get(name);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, String> entry : attrs.entrySet()) {
            String key = entry.getKey();
            if (key != null && key.equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Normalizes ComponentInfo{pkg/cls}, pkg/cls, pkg/.Cls, and pkg/Cls forms to
     * "pkg/full.Class.Name". Rejects malformed/whitespace-laden entries.
     */
    static String normalizeComponent(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("ComponentInfo{")) {
            if (!value.endsWith("}")) {
                return null;
            }
            value = value.substring("ComponentInfo{".length(), value.length() - 1).trim();
        } else if (value.indexOf('{') >= 0 || value.indexOf('}') >= 0) {
            return null;
        }
        if (hasInvalidComponentCharacter(value)) {
            return null;
        }
        int slash = value.indexOf('/');
        if (slash <= 0 || slash != value.lastIndexOf('/')) {
            return null;
        }
        String pkg = value.substring(0, slash).trim();
        String cls = value.substring(slash + 1).trim();
        if (pkg.isEmpty() || cls.isEmpty()) {
            return null;
        }
        if (hasInvalidComponentCharacter(pkg) || hasInvalidComponentCharacter(cls)) {
            return null;
        }
        String fullCls = cls.startsWith(".") ? pkg + cls : cls;
        return pkg + "/" + fullCls;
    }

    private static boolean hasInvalidComponentCharacter(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch) || ch == '{' || ch == '}') {
                return true;
            }
        }
        return false;
    }

    private static String packageOf(String normalizedComponent) {
        int slash = normalizedComponent.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        return normalizedComponent.substring(0, slash);
    }

    /**
     * Validates drawable resource names: ^[a-zA-Z_][a-zA-Z0-9_]*$ and <= 128
     * chars, normalized to lowercase with Locale.ROOT. Returns null when invalid.
     */
    static String validateDrawableName(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw;
        if (value.isEmpty() || value.length() > MAX_DRAWABLE_NAME_LENGTH) {
            return null;
        }
        char first = value.charAt(0);
        if (!((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z') || first == '_')) {
            return null;
        }
        for (int i = 1; i < value.length(); i++) {
            char ch = value.charAt(i);
            boolean valid = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9') || ch == '_';
            if (!valid) {
                return null;
            }
        }
        return value.toLowerCase(Locale.ROOT);
    }

    /** Immutable parsed appfilter output. */
    public static final class AppFilterData {
        public final Map<String, String> componentToDrawable;
        public final Map<String, String> packageFallbackDrawable;
        public final Map<String, String> calendarPrefixes;
        public final List<String> iconBacks;
        public final String iconMask;
        public final String iconUpon;
        public final float scaleFactor;

        private AppFilterData(Map<String, String> componentToDrawable,
                Map<String, String> packageFallbackDrawable,
                Map<String, String> calendarPrefixes,
                List<String> iconBacks,
                String iconMask,
                String iconUpon,
                float scaleFactor) {
            this.componentToDrawable = Collections.unmodifiableMap(
                new LinkedHashMap<>(componentToDrawable));
            this.packageFallbackDrawable = Collections.unmodifiableMap(
                new LinkedHashMap<>(packageFallbackDrawable));
            this.calendarPrefixes = Collections.unmodifiableMap(
                new LinkedHashMap<>(calendarPrefixes));
            this.iconBacks = Collections.unmodifiableList(new ArrayList<>(iconBacks));
            this.iconMask = iconMask;
            this.iconUpon = iconUpon;
            this.scaleFactor = Math.max(MIN_SCALE_FACTOR,
                Math.min(MAX_SCALE_FACTOR, Float.isFinite(scaleFactor)
                    ? scaleFactor : DEFAULT_SCALE_FACTOR));
        }

        /**
         * Resolves dynamic calendar component icon, exact component mapping, then
         * package fallback. Day of month is clamped to [1, 31].
         */
        public String resolveDrawable(String componentKey, String packageName, int dayOfMonth) {
            String normalized = normalizeComponent(componentKey);
            String pkg = null;
            if (normalized != null) {
                pkg = packageOf(normalized);
                String prefix = calendarPrefixes.get(normalized);
                if (prefix != null) {
                    int day = Math.max(1, Math.min(31, dayOfMonth));
                    return prefix + day;
                }
                String exact = componentToDrawable.get(normalized);
                if (exact != null) {
                    return exact;
                }
            }
            if (pkg == null && packageName != null) {
                String candidate = packageName.trim();
                if (!candidate.isEmpty() && candidate.indexOf('/') < 0
                        && !hasInvalidComponentCharacter(candidate)) {
                    pkg = candidate;
                }
            }
            return pkg != null ? packageFallbackDrawable.get(pkg) : null;
        }
    }
}
