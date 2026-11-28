package com.safelang.core;

import java.util.function.BooleanSupplier;

/**
 * Deterministic sandbox limits for a single {@link Parser} run.
 *
 * @param cancelSignal polled on every statement and loop iteration; true aborts the run
 */
public record ExecutionConfig(long maxSteps, int maxNestingDepth, long timeoutMillis, BooleanSupplier cancelSignal) {

    public static final ExecutionConfig DEFAULT = new ExecutionConfig(10_000, 64, 2_000, () -> false);

    public ExecutionConfig {
        if (maxSteps < 1) {
            throw new IllegalArgumentException("maxSteps must be positive");
        }
        if (maxNestingDepth < 1) {
            throw new IllegalArgumentException("maxNestingDepth must be positive");
        }
        if (timeoutMillis < 1) {
            throw new IllegalArgumentException("timeoutMillis must be positive");
        }
        if (cancelSignal == null) {
            throw new IllegalArgumentException("cancelSignal must not be null");
        }
    }
}
