package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.test.LoggedTestResult;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ConfigurationBuilder;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@RequiredArgsConstructor
public final class TestSuite {
    private final @NotNull Map<@NotNull String, @NotNull RegisteredTest> testsById = new ConcurrentHashMap<>();
    private final @NotNull TestRunner testRunner;

    private record RegisteredTest(
            @NotNull OrchestratedTest annotation,
            @NotNull TestExecution execution
    ) {
    }

    public void register(@NotNull OrchestratedTest annotation, @NotNull TestExecution execution) {
        final RegisteredTest previous = testsById.putIfAbsent(annotation.id(), new RegisteredTest(annotation, execution));
        if (previous != null) {
            throw new IllegalStateException("Duplicate test id: " + annotation.id());
        }
    }

    public void registerAllAnnotated(@NotNull String packageName) {
        final Reflections reflections = new Reflections(
                new ConfigurationBuilder()
                        .forPackage(packageName)
                        .setScanners(Scanners.TypesAnnotated)
        );

        reflections.getTypesAnnotatedWith(OrchestratedTest.class)
                .forEach(testClass -> {
                    if (!TestExecution.class.isAssignableFrom(testClass)) {
                        throw new IllegalStateException(
                                "Annotated class does not implement TestExecution: " + testClass.getName()
                        );
                    }

                    final OrchestratedTest annotation = testClass.getAnnotation(OrchestratedTest.class);

                    try {
                        final TestExecution execution = (TestExecution) testClass.getDeclaredConstructor().newInstance();
                        register(annotation, execution);
                    } catch (ReflectiveOperationException exception) {
                        throw new IllegalStateException(
                                "Failed to instantiate test class: " + testClass.getName(),
                                exception
                        );
                    }
                });
    }

    // FIXME export this to a file so we can make a nice report of the test results
    @Unmodifiable
    public @NotNull List<@NotNull LoggedTestResult> runAllEnabled() {
        final List<RegisteredTest> enabledTests = testsById.values().stream()
                .filter(test -> test.annotation().enabled())
                .sorted(Comparator
                        .comparingInt((RegisteredTest test) -> test.annotation().priority())
                        .thenComparing(test -> test.annotation().id())
                )
                .toList();

        if (enabledTests.isEmpty()) {
            return List.of();
        }

        // FIXME run for one test each, not this way. Disconnect the players each time for new test and rejoin
        final int maxRequiredBots = enabledTests.stream()
                .mapToInt(test -> test.execution().getRequirements().requiredBots())
                .max()
                .orElse(0);

        System.out.println(("▶ PREPARING BOTS [count=" + maxRequiredBots + "]").indent(2));

        final List<MinecraftBot> connectedBots;
        try {
            connectedBots = testRunner.prepareConnectedBots(maxRequiredBots).join();
        } catch (Exception exception) {
            final String message = "Failed to prepare bots: " + exception.getMessage();
            System.err.println("❌ FAILED   [bot-preparation] - " + message);

            return enabledTests.stream()
                    .map(test -> new LoggedTestResult(
                            test.annotation().id(),
                            test.annotation().priority(),
                            TestResult.failure(message),
                            System.nanoTime(),
                            System.nanoTime()
                    ))
                    .toList();
        }

        List<LoggedTestResult> results;
        try {
            results = enabledTests.stream()
                    .map(test -> {
                        final String testId = test.annotation().id();
                        final int priority = test.annotation().priority();

                        System.out.println(("▶ STARTED [" + testId + "] [priority=" + priority + "]").indent(2));

                        final long startedAt = System.nanoTime();
                        return testRunner.runTest(test.execution(), connectedBots)
                                .thenApply(result -> new LoggedTestResult(
                                        testId,
                                        priority,
                                        result,
                                        startedAt,
                                        System.nanoTime()
                                ));
                    })
                    .map(CompletableFuture::join)
                    .toList();
        } finally {
            CompletableFuture.allOf(
                    connectedBots.stream()
                            .map(bot -> bot.disconnect("Test suite completed"))
                            .toArray(CompletableFuture[]::new)
            ).join();
        }
        results.forEach(result -> {
            final var testId = result.testId();
            final int priority = result.priority();
            final float durationMs = (float) result.getDurationNanos() / 1_000_000;
            final var durationMsRounded = String.format("%.2f", durationMs);
            final var msg = result.result().message();

            if (result.result().success()) {
                System.out.println("✅ PASSED   [" + testId + "] [priority=" + priority + "] in " + durationMsRounded + " ms - " + msg);
            } else {
                System.err.println("❌ FAILED   [" + testId + "] [priority=" + priority + "] in " + durationMsRounded + " ms - " + msg);
            }
        });

        return results;
    }

    private @NotNull CompletableFuture<@NotNull TestResult> runAndLog(
            @NotNull RegisteredTest test,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final String testId = test.annotation().id();
        final int priority = test.annotation().priority();

        System.out.println(("▶ STARTED [" + testId + "] [priority=" + priority + "]").indent(2));

        final long startedAt = System.nanoTime();
        return testRunner.runTest(test.execution(), connectedBots)
                .thenApply(result -> {
                    final long durationMs = (System.nanoTime() - startedAt) / 1_000_000;

                    if (result.success()) {
                        System.out.println("✅ PASSED   [" + testId + "] [priority=" + priority + "] in " + durationMs + " ms - " + result.message());
                    } else {
                        System.err.println("❌ FAILED   [" + testId + "] [priority=" + priority + "] in " + durationMs + " ms - " + result.message());
                    }

                    return result;
                });
    }
}