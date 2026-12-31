package com.monoui.app.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Safe pure-Java recursive-descent arithmetic evaluator. Supports + - * x /
 * (Unicode multiplication/division), postfix percent (= /100.0), parentheses,
 * unary +/-, decimals, and arbitrary whitespace. Zero ScriptEngine/reflection.
 */
public final class CalcEvaluator {

    private static final int MAX_INPUT_LENGTH = 64;
    private static final int MAX_NESTING_DEPTH = 16;
    private static final int MAX_DECIMAL_PLACES = 10;
    private static final String ERROR_UNDEFINED = "Undefined";
    private static final String ERROR_INVALID = "Invalid expression";
    private static final String ERROR_TOO_LONG = "Expression too long";
    private static final String ERROR_TOO_DEEP = "Expression too deeply nested";

    private CalcEvaluator() {
    }

    /** Immutable result of evaluating a search input. */
    public static final class CalcResult {
        public final boolean isExpression;
        public final boolean valid;
        public final String formattedValue;
        public final String error;

        public CalcResult(boolean isExpression, boolean valid, String formattedValue,
                String error) {
            this.isExpression = isExpression;
            this.valid = valid;
            this.formattedValue = formattedValue != null ? formattedValue : "";
            this.error = error != null ? error : "";
        }

        public static CalcResult nonExpression() {
            return new CalcResult(false, false, "", "");
        }
    }

    /**
     * Evaluates arithmetic expressions and returns non-expression results for
     * plain search terms/literals so app search never shows a noisy calculator card.
     */
    public static CalcResult evaluate(String input) {
        if (input == null) {
            return CalcResult.nonExpression();
        }
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return CalcResult.nonExpression();
        }
        boolean looksLikeExpression = containsExpressionSyntax(trimmed);
        if (trimmed.length() > MAX_INPUT_LENGTH) {
            return new CalcResult(looksLikeExpression, false, "", ERROR_TOO_LONG);
        }
        if (!looksLikeExpression) {
            return CalcResult.nonExpression();
        }
        try {
            Parser parser = new Parser(trimmed);
            double value = parser.parseAll();
            if (!Double.isFinite(value)) {
                return new CalcResult(true, false, "", ERROR_UNDEFINED);
            }
            return new CalcResult(true, true, formatValue(value), "");
        } catch (EvalException e) {
            return new CalcResult(true, false, "", e.getMessage());
        } catch (RuntimeException e) {
            return new CalcResult(true, false, "", ERROR_INVALID);
        }
    }

    private static boolean containsExpressionSyntax(String input) {
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (ch == '+' || ch == '-' || ch == '*' || ch == '\u00d7' || ch == '/'
                    || ch == '\u00f7' || ch == '%' || ch == '(' || ch == ')') {
                return true;
            }
        }
        return false;
    }

    private static String formatValue(double value) {
        if (!Double.isFinite(value)) {
            return "";
        }
        if (value == 0.0) {
            return "0";
        }
        BigDecimal rounded = BigDecimal.valueOf(value)
            .setScale(MAX_DECIMAL_PLACES, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        if (rounded.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        String plain = rounded.toPlainString();
        if ("-0".equals(plain)) {
            return "0";
        }
        return plain;
    }

    private static final class EvalException extends Exception {
        EvalException(String message) {
            super(message);
        }
    }

    private static final class Parser {
        private final String text;
        private final int length;
        private int pos;

        Parser(String text) {
            this.text = text;
            this.length = text.length();
        }

        double parseAll() throws EvalException {
            double value = parseExpression(0);
            skipWhitespace();
            if (pos != length) {
                throw new EvalException(ERROR_INVALID);
            }
            return value;
        }

        private void skipWhitespace() {
            while (pos < length && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private double parseExpression(int depth) throws EvalException {
            if (depth > MAX_NESTING_DEPTH) {
                throw new EvalException(ERROR_TOO_DEEP);
            }
            double value = parseTerm(depth);
            while (true) {
                skipWhitespace();
                if (pos >= length) {
                    break;
                }
                char ch = text.charAt(pos);
                if (ch == '+') {
                    pos++;
                    double rhs = parseTerm(depth);
                    value = value + rhs;
                    ensureFinite(value);
                } else if (ch == '-') {
                    pos++;
                    double rhs = parseTerm(depth);
                    value = value - rhs;
                    ensureFinite(value);
                } else {
                    break;
                }
            }
            return value;
        }

        private double parseTerm(int depth) throws EvalException {
            double value = parseUnary(depth);
            while (true) {
                skipWhitespace();
                if (pos >= length) {
                    break;
                }
                char ch = text.charAt(pos);
                if (ch == '*' || ch == '\u00d7') {
                    pos++;
                    double rhs = parseUnary(depth);
                    value = value * rhs;
                    ensureFinite(value);
                } else if (ch == '/' || ch == '\u00f7') {
                    pos++;
                    double rhs = parseUnary(depth);
                    if (rhs == 0.0) {
                        throw new EvalException(ERROR_UNDEFINED);
                    }
                    value = value / rhs;
                    ensureFinite(value);
                } else {
                    break;
                }
            }
            return value;
        }

        private double parseUnary(int depth) throws EvalException {
            skipWhitespace();
            if (pos < length) {
                char ch = text.charAt(pos);
                if (ch == '+') {
                    pos++;
                    return parseUnary(depth);
                }
                if (ch == '-') {
                    pos++;
                    double value = parseUnary(depth);
                    return -value;
                }
            }
            return parsePostfix(depth);
        }

        private double parsePostfix(int depth) throws EvalException {
            double value = parsePrimary(depth);
            while (true) {
                skipWhitespace();
                if (pos < length && text.charAt(pos) == '%') {
                    pos++;
                    value = value / 100.0;
                } else {
                    break;
                }
            }
            return value;
        }

        private double parsePrimary(int depth) throws EvalException {
            skipWhitespace();
            if (pos >= length) {
                throw new EvalException(ERROR_INVALID);
            }
            char ch = text.charAt(pos);
            if (ch == '(') {
                pos++;
                double value = parseExpression(depth + 1);
                skipWhitespace();
                if (pos >= length || text.charAt(pos) != ')') {
                    throw new EvalException(ERROR_INVALID);
                }
                pos++;
                return value;
            }
            if ((ch >= '0' && ch <= '9') || ch == '.') {
                return parseNumber();
            }
            throw new EvalException(ERROR_INVALID);
        }

        private double parseNumber() throws EvalException {
            int start = pos;
            boolean sawDigit = false;
            boolean sawDot = false;
            while (pos < length) {
                char ch = text.charAt(pos);
                if (ch >= '0' && ch <= '9') {
                    sawDigit = true;
                    pos++;
                } else if (ch == '.' && !sawDot) {
                    sawDot = true;
                    pos++;
                } else {
                    break;
                }
            }
            if (!sawDigit) {
                throw new EvalException(ERROR_INVALID);
            }
            String token = text.substring(start, pos);
            try {
                return Double.parseDouble(token);
            } catch (NumberFormatException e) {
                throw new EvalException(ERROR_INVALID);
            }
        }

        private static void ensureFinite(double value) throws EvalException {
            if (!Double.isFinite(value)) {
                throw new EvalException(ERROR_UNDEFINED);
            }
        }
    }
}
