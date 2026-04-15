package gg.mylittleplanet.testorchestrator.orchestrator;

import gg.mylittleplanet.testorchestrator.test.OrchestratedTest;
import gg.mylittleplanet.testorchestrator.test.TestExecution;
import gg.mylittleplanet.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ConfigurationBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RequiredArgsConstructor
public final class TestSuite {
    private static final Logger LOGGER = LoggerFactory.getLogger(TestSuite.class);

    private final @NotNull Map<@NotNull String, @NotNull RegisteredTest> testsById = new ConcurrentHashMap<>();
    private final @NotNull TestRunner testRunner;

    private record RegisteredTest(
            @NotNull OrchestratedTest annotation,
            @NotNull TestExecution execution
    ) {
    }

    public void register(@NotNull OrchestratedTest annotation, @NotNull TestExecution execution) {
        final RegisteredTest previous = testsById.putIfAbsent(annotation.id(), new RegisteredTest(annotation, execution));
        if (previous != null)
            throw new IllegalStateException("Duplicate test id: " + annotation.id());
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
                                "Failed to instantiate test class: " + testClass.getName(), exception
                        );
                    }
                });
    }

    public @NotNull List<@NotNull TestResult> runAllEnabled() {
        return testsById.values().stream()
                .filter(test -> test.annotation().enabled())
                .sorted(Comparator.comparingInt(test -> test.annotation().priority()))
                .map(this::runAndLog)
                .toList();
    }

    private @NotNull TestResult runAndLog(@NotNull RegisteredTest test) {
        final String testId = test.annotation().id();

        LOGGER.info("▶ STARTED  [{}]", testId);

        final long startedAt = System.nanoTime();
        final TestResult result = testRunner.runTest(test.execution());
        final long durationMs = (System.nanoTime() - startedAt) / 1_000_000;

        if (result.success())
            LOGGER.info("✅ PASSED   [{}] in {} ms - {}", testId, durationMs, result.message());
        else
            LOGGER.error("❌ FAILED   [{}] in {} ms - {}", testId, durationMs, result.message());

        return result;
    }
}