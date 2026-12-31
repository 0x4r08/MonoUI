package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.Test;

public class CalcEvaluatorTest {

    private static CalcEvaluator.CalcResult eval(String input) {
        CalcEvaluator.CalcResult result = CalcEvaluator.evaluate(input);
        assertNotNull(result);
        assertNotNull(result.formattedValue);
        assertNotNull(result.error);
        return result;
    }

    private static String value(String input) {
        CalcEvaluator.CalcResult result = eval(input);
        assertTrue("Expected valid result for " + input + " but got error=" + result.error,
            result.valid);
        assertTrue("Expected expression for " + input, result.isExpression);
        return result.formattedValue;
    }

    private static void assertInvalidExpression(String input) {
        CalcEvaluator.CalcResult result = eval(input);
        assertTrue("Expected expression flag for " + input, result.isExpression);
        assertFalse("Expected invalid for " + input, result.valid);
        assertEquals("", result.formattedValue);
        assertFalse("Expected non-empty error for " + input, result.error.isEmpty());
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<CalcEvaluator> constructor =
            CalcEvaluator.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void nonExpressionsReturnEmptyNonErrorResult() {
        String[] inputs = {
            null, "", "   ", "\t\n", "chrome", "whatsapp", "123", "12.5", ".5",
            "Settings", "YouTube", "abc def", "12a", "90.0", "."
        };
        for (String input : inputs) {
            CalcEvaluator.CalcResult result = eval(input);
            assertFalse("isExpression for " + input, result.isExpression);
            assertFalse("valid for " + input, result.valid);
            assertEquals("formatted for " + input, "", result.formattedValue);
            assertEquals("error for " + input, "", result.error);
        }
        CalcEvaluator.CalcResult helper = CalcEvaluator.CalcResult.nonExpression();
        assertFalse(helper.isExpression);
        assertFalse(helper.valid);
        assertEquals("", helper.formattedValue);
        assertEquals("", helper.error);
    }

    @Test
    public void arithmeticMatchesPromptExamples() {
        assertEquals("14", value("2+3*4"));
        assertEquals("20", value("(2+3)*4"));
        assertEquals("30", value("200*15%"));
        assertEquals("0.5", value("50%"));
        assertEquals("3", value("-5+8"));
        assertEquals("0.3", value("0.1+0.2"));
        assertEquals("2.5", value("10/4"));
        assertEquals("50", value("100/2"));
        assertEquals("90", value("(24+6)*3"));
        assertEquals("90", value("2*45.0"));
        assertEquals("3", value("5-2"));
        assertEquals("8", value("2*4"));
    }

    @Test
    public void unicodeOperatorsWhitespaceAndUnarySignsWork() {
        assertEquals("6", value("2 \u00d7 3"));
        assertEquals("2.5", value("10 \u00f7 4"));
        assertEquals("20", value("  ( 2 + 3 ) * 4 "));
        assertEquals("5", value("+5"));
        assertEquals("-5", value("-5"));
        assertEquals("5", value("--5"));
        assertEquals("-6", value("2*-3"));
        assertEquals("5", value("2--3"));
        assertEquals("0", value("-0"));
        assertEquals("-3", value(" - 3 "));
    }

    @Test
    public void percentIsPostfixDivisionByHundred() {
        assertEquals("0.5", value("50%"));
        assertEquals("1", value("100%"));
        assertEquals("0", value("0%"));
        assertEquals("30", value("200*15%"));
        assertEquals("0.05", value("(2+3)%"));
        assertEquals("-0.5", value("-50%"));
        assertEquals("1", value("50%+50%"));
        assertEquals("0.25", value("50%*50%"));
        assertEquals("0.15", value("15%"));
    }

    @Test
    public void precedenceAndAssociativityAreStandard() {
        assertEquals("5", value("10-3-2"));
        assertEquals("1", value("8/4/2"));
        assertEquals("5", value("1+2*3-4/2"));
        assertEquals("70", value("2*(3+4)*5"));
        assertEquals("-1", value("1-2"));
        assertEquals("1", value("-1*-1"));
    }

    @Test
    public void divisionByZeroAndNonFiniteReturnUndefined() {
        String[] undefinedInputs = {"1/0", "0/0", "1/(2-2)", "1/(0)", "5/-0", "5*0/0"};
        for (String input : undefinedInputs) {
            CalcEvaluator.CalcResult result = eval(input);
            assertTrue(result.isExpression);
            assertFalse(result.valid);
            assertEquals("Undefined", result.error);
            assertEquals("", result.formattedValue);
        }
    }

    @Test
    public void divisionRoundsToAtMostTenDecimalPlaces() {
        assertEquals("0.3333333333", value("1/3"));
        assertEquals("0.6666666667", value("2/3"));
        assertEquals("0.1428571429", value("1/7"));
        assertEquals("1.6666666667", value("10/6"));
        assertEquals("0.0000000002", value("0.0000000001+0.0000000001"));
        String third = value("1/3");
        assertTrue(third.length() <= 12);
    }

    @Test
    public void formattingStripsTrailingZerosAndNormalizesNegativeZero() {
        assertEquals("90", value("2*45.0"));
        assertEquals("0", value("5-5"));
        assertEquals("0", value("0*-5"));
        assertEquals("0", value("0/5"));
        assertEquals("0.3", value("0.1+0.2"));
        assertEquals("3", value("1.50+1.50"));
        assertEquals("5", value("2.500*2"));
        assertEquals("0", value("-0.00000000001"));
        assertEquals("25", value("100.0/4.0"));
        assertEquals("1", value(".5+.5"));
        assertEquals("6.28", value("3.14*2"));
    }

    @Test
    public void expressionsLongerThan64CharsAreRejectedCleanly() {
        StringBuilder longExpr = new StringBuilder("1");
        for (int i = 0; i < 40; i++) {
            longExpr.append("+1");
        }
        assertTrue(longExpr.length() > 64);
        CalcEvaluator.CalcResult result = eval(longExpr.toString());
        assertTrue(result.isExpression);
        assertFalse(result.valid);
        assertFalse(result.error.isEmpty());
        assertEquals("", result.formattedValue);

        StringBuilder longDigits = new StringBuilder();
        for (int i = 0; i < 65; i++) {
            longDigits.append('9');
        }
        CalcEvaluator.CalcResult digits = eval(longDigits.toString());
        assertFalse(digits.valid);
        assertFalse(digits.error.isEmpty());
    }

    @Test
    public void nestingDepthOver16IsRejectedAnd16IsAllowed() {
        StringBuilder allowed = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            allowed.append('(');
        }
        allowed.append("1");
        for (int i = 0; i < 16; i++) {
            allowed.append(')');
        }
        assertEquals("1", value(allowed.toString()));

        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 17; i++) {
            deep.append('(');
        }
        deep.append("1");
        for (int i = 0; i < 17; i++) {
            deep.append(')');
        }
        CalcEvaluator.CalcResult result = eval(deep.toString());
        assertTrue(result.isExpression);
        assertFalse(result.valid);
        assertFalse(result.error.isEmpty());

        StringBuilder catastrophic = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            catastrophic.append('(');
        }
        CalcEvaluator.CalcResult huge = eval(catastrophic.toString());
        assertFalse(huge.valid);
        assertFalse(huge.error.isEmpty());
    }

    @Test
    public void unbalancedParensAndMalformedSyntaxAreInvalid() {
        String[] malformed = {
            "(2+3", "2+3)", "()", "2+", "*3", "2**3", "1.2.3+1",
            "2+*3", "1/", "(2+3))", "2+abc", "abc+def", "2++", "1..2+3",
            "2+3abc", "3%+", "%5", "2%3"
        };
        for (String input : malformed) {
            assertInvalidExpression(input);
        }
        assertInvalidExpression("2 + chromium");
    }

    @Test
    public void malformedInputsNeverThrowOrReturnNullFields() {
        String[] weird = {
            "(", ")", "(((", ")))", "-", "+", "*", "/", "%", "()()", "1+()",
            "1,000+2", "2^3", "1e3+1", "\u2212 5", "1 2 3", "9999999999999999999999999999999999"
        };
        for (String input : weird) {
            CalcEvaluator.CalcResult result = CalcEvaluator.evaluate(input);
            assertNotNull(result);
            assertNotNull(result.formattedValue);
            assertNotNull(result.error);
            if (!result.valid) {
                assertEquals("", result.formattedValue);
            }
            if (result.valid) {
                assertFalse(result.formattedValue.isEmpty());
            }
        }
    }

    @Test
    public void validResultObjectsHaveWellFormedFields() {
        CalcEvaluator.CalcResult explicit =
            new CalcEvaluator.CalcResult(true, true, "42", "");
        assertTrue(explicit.isExpression);
        assertTrue(explicit.valid);
        assertEquals("42", explicit.formattedValue);
        assertEquals("", explicit.error);

        CalcEvaluator.CalcResult parsed = eval("2+3*4");
        assertTrue(parsed.isExpression);
        assertTrue(parsed.valid);
        assertEquals("14", parsed.formattedValue);
        assertEquals("", parsed.error);
    }
}
