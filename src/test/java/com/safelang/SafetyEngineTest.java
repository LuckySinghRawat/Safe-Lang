package com.safelang;

import com.safelang.core.ExecutionConfig;
import com.safelang.core.ExecutionStats;
import com.safelang.core.Lexer;
import com.safelang.core.Parser;
import com.safelang.core.SafeLangException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2: checked arithmetic, deterministic sandbox limits and per-run isolation.
 */
class SafetyEngineTest {

    private static final String DEMO_OUTPUT = "30\n-5\n100\n1\n999\n-5\n5\n4\n3\n2\n1\n3675\n";

    @Test
    void demoProgramOutputIsUnchanged() throws IOException {
        String source = Files.readString(Path.of("examples/demo.sl"));
        Parser parser = new Parser(new Lexer(source).tokenize());

        parser.parse();

        assertEquals(DEMO_OUTPUT, parser.getOutput());
    }

    @Test
    void additionOverflowIsRejected() {
        SafeLangException error = failure("Safeprint 2147483647 + 1");

        assertAll(
                () -> assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code()),
                () -> assertEquals(1, error.line()),
                () -> assertEquals(22, error.column())
        );
    }

    @Test
    void subtractionOverflowIsRejected() {
        SafeLangException error = failure("Safelet m = -2147483647 - 1\nSafeprint m - 1");

        assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code());
    }

    @Test
    void unaryMinusOverflowIsRejected() {
        SafeLangException error = failure("Safelet m = -2147483647 - 1\nSafeprint -m");

        assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code());
    }

    @Test
    void unicodeIdentifierDoesNotBypassSafetyChecks() {
        SafeLangException error = failure("Safelet caf\u00e9 = 1\nSafeprint 2147483647 + 1");

        assertAll(
                () -> assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code()),
                () -> assertEquals(2, error.line())
        );
    }

    @Test
    void multiplicationOverflowIsRejected() {
        SafeLangException error = failure("Safeprint 2147483647 * 2");

        assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code());
    }

    @Test
    void minIntDividedByMinusOneIsRejected() {
        SafeLangException error = failure("Safelet m = -2147483647 - 1\nSafeprint m / -1");

        assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code());
    }

    @Test
    void divisionByZeroIsRejected() {
        SafeLangException error = failure("Safeprint 5 / 0");

        assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code());
    }

    @Test
    void outOfRangeLiteralIsRejectedAtItsToken() {
        SafeLangException error = failure("Safeprint 2147483648");

        assertAll(
                () -> assertEquals(SafeLangException.ErrorCode.ARITHMETIC, error.code()),
                () -> assertEquals(1, error.line()),
                () -> assertEquals(11, error.column())
        );
    }

    @Test
    void infiniteLoopIsKilledByStepLimit() {
        SafeLangException error = failure(
                "Safelet i = 0\nSafewhile 1 {\ni = i + 1\n}",
                new ExecutionConfig(100, 64, 2_000, () -> false));

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void deeplyNestedBlocksAreKilledByDepthLimit() {
        String source = "Safeif 1 {\n".repeat(100) + "Safeprint 1\n" + "}\n".repeat(100);

        SafeLangException error = failure(source);

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void deeplyNestedExpressionsAreKilledByDepthLimit() {
        String source = "Safeprint " + "(".repeat(100) + "1" + ")".repeat(100);

        SafeLangException error = failure(source);

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void cancellationSignalAbortsExecution() {
        SafeLangException error = failure("Safeprint 1",
                new ExecutionConfig(10_000, 64, 2_000, () -> true));

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void timeoutKillsLongLoop() {
        SafeLangException error = failure(
                "Safelet i = 0\nSafewhile i < 1000000 {\ni = i + 1\n}",
                new ExecutionConfig(100_000_000L, 64, 1, () -> false));

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void largeSingleExpressionIsBoundedByStepLimit() {
        String source = "Safeprint " + "1+".repeat(2_000) + "1";

        SafeLangException error = failure(source,
                new ExecutionConfig(1_000, 64, 2_000, () -> false));

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void largeSkippedBlockIsBoundedByStepLimit() {
        String source = "Safeif 0 {\n" + "Safeprint 1\n".repeat(2_000) + "}";

        SafeLangException error = failure(source,
                new ExecutionConfig(1_000, 64, 2_000, () -> false));

        assertEquals(SafeLangException.ErrorCode.LIMIT, error.code());
    }

    @Test
    void sequentialRunsDoNotLeakVariablesOrOutput() {
        Parser first = new Parser(new Lexer("Safelet x = 1\nSafeprint x").tokenize());
        first.parse();

        Parser second = new Parser(new Lexer("Safeprint x").tokenize());
        SafeLangException error = assertThrows(SafeLangException.class, second::parse);

        assertAll(
                () -> assertEquals("1\n", first.getOutput()),
                () -> assertEquals("", second.getOutput()),
                () -> assertEquals(SafeLangException.ErrorCode.NAME, error.code())
        );
    }

    @Test
    void statsTrackTheRun() {
        Parser parser = new Parser(new Lexer("Safelet a = 1\nSafelet b = 2\nSafeprint a + b").tokenize());

        parser.parse();
        ExecutionStats stats = parser.getStats();

        assertAll(
                () -> assertEquals(2, stats.variablesAllocated()),
                () -> assertTrue(stats.stepsExecuted() >= 3),
                () -> assertTrue(stats.peakNestingDepth() >= 1),
                () -> assertTrue(stats.elapsedMillis() >= 0)
        );
    }

    @Test
    void elapsedMillisIsFrozenAtParseCompletion() throws InterruptedException {
        Parser parser = new Parser(new Lexer("Safeprint 1").tokenize());

        assertEquals(0, parser.getStats().elapsedMillis());

        parser.parse();
        long afterParse = parser.getStats().elapsedMillis();
        Thread.sleep(50);

        assertEquals(afterParse, parser.getStats().elapsedMillis());
    }

    private static SafeLangException failure(String source) {
        return failure(source, ExecutionConfig.DEFAULT);
    }

    private static SafeLangException failure(String source, ExecutionConfig config) {
        Parser parser = new Parser(new Lexer(source).tokenize(), config);
        return assertThrows(SafeLangException.class, parser::parse);
    }
}
