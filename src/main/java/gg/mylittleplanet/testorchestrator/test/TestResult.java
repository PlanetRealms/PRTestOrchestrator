package gg.mylittleplanet.testorchestrator.test;

import lombok.Builder;
import org.jetbrains.annotations.NotNull;

@Builder
public record TestResult(boolean success, @NotNull String message) {

    public static @NotNull TestResult success(@NotNull String message) {
        return TestResult.builder()
                .success(true)
                .message(message)
                .build();
    }

    public static @NotNull TestResult failure(@NotNull String message) {
        return TestResult.builder()
                .success(false)
                .message(message)
                .build();
    }
}