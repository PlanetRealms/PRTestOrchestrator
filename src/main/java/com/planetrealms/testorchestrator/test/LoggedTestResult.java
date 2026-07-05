package com.planetrealms.testorchestrator.test;

import org.jetbrains.annotations.NotNull;

/**
 * Represents a test result that has been logged with its execution time.
 * 
 * @param result The result of the test execution, including success status and message.
 * @param startedAt In nanoseconds, the time when the test started execution.
 * @param endedAt In nanoseconds, the time when the test finished execution.
 */
public record LoggedTestResult(@NotNull String testId, int priority, @NotNull TestResult result, long startedAt, long endedAt) {
    
    public long getDurationNanos() {
        return endedAt - startedAt;
    }
}
