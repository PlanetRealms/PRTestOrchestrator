package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.testorchestrator.test.LoggedTestResult;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestExecution;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ConfigurationBuilder;

import java.util.ArrayList;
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
                        this.register(annotation, execution);
                    } catch (ReflectiveOperationException exception) {
                        throw new IllegalStateException(
                                "Failed to instantiate test class: " + testClass.getName(),
                                exception
                        );
                    }
                });
    }

    @Unmodifiable
    public @NotNull List<@NotNull LoggedTestResult> runAllEnabled() {
        final List<RegisteredTest> enabledTests = testsById.values().stream()
                .filter(test -> test.annotation().enabled())
                .sorted(Comparator
                        .comparingInt((RegisteredTest test) -> test.annotation().priority())
                        .thenComparing(test -> test.annotation().id())
                )
                .toList();

        if (enabledTests.isEmpty())
            return List.of();

        final List<LoggedTestResult> results = new ArrayList<>();
        for (int i = 0; i < enabledTests.size(); i++) {
            final RegisteredTest test = enabledTests.get(i);
            final LoggedTestResult result = this.runAndLog(i, test).join();
            results.add(result);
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

    private @NotNull CompletableFuture<@NotNull LoggedTestResult> runAndLog(
            int index,
            @NotNull RegisteredTest test
    ) {
        final String testId = test.annotation().id();
        final int priority = test.annotation().priority();

        System.out.println(("▶ STARTED [" + testId + "] [priority=" + priority + "]").indent(2));

        final long startedAt = System.nanoTime();
        return testRunner.runTest(index, test.execution())
                .thenApply(result -> new LoggedTestResult(
                        testId,
                        priority,
                        result,
                        startedAt,
                        System.nanoTime()
                ));
    }
}