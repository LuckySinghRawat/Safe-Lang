package com.safelang.core;

/**
 * Telemetry captured by one {@link Parser} run.
 */
public record ExecutionStats(long stepsExecuted, int peakNestingDepth, int variablesAllocated, long elapsedMillis) {
}
