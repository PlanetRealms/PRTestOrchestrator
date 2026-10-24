package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.testorchestrator.test.LoggedTestResult;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.tests.ConnectTest;
import com.planetrealms.testorchestrator.tests.QueueDisconnectInQueueTest;
import com.planetrealms.testorchestrator.tests.QueueFreesUpPlayersTest;
import com.planetrealms.testorchestrator.tests.QueueHoldsPlayersTest;
import com.planetrealms.testorchestrator.tests.RegisterReconnectTest;
import com.planetrealms.testorchestrator.tests.RegisterTest;
import com.planetrealms.testorchestrator.tests.ProxyScenarioTest;
import com.planetrealms.testorchestrator.tests.SkyblockScenarioTest;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
public final class TestSuite {
    private final @NotNull List<@NotNull TestExecution> tests = new ArrayList<>();
    private final @NotNull Set<@NotNull String> registeredTestClasses = new HashSet<>();
    private final @NotNull TestRunner testRunner;

    public void register(@NotNull TestExecution execution) {
        final String testId = execution.getId();
        if (!registeredTestClasses.add(testId))
            throw new IllegalArgumentException("Test already registered: " + testId);

        tests.add(execution);
    }

    public void registerAll() {
        this.register(new ConnectTest());
        this.register(new RegisterTest());
        this.register(new RegisterReconnectTest());
        this.register(new QueueHoldsPlayersTest());
        this.register(new QueueFreesUpPlayersTest());
        this.register(new QueueDisconnectInQueueTest());

        for (ProxyScenarioTest.Scenario scenario : ProxyScenarioTest.Scenario.values())
            this.register(new ProxyScenarioTest(scenario));
        for (SkyblockScenarioTest.Scenario scenario : SkyblockScenarioTest.Scenario.values())
            this.register(new SkyblockScenarioTest(scenario));
    }

    @Unmodifiable
    public @NotNull List<@NotNull LoggedTestResult> runAll() {
        if (tests.isEmpty())
            return List.of();

        final List<LoggedTestResult> results = new ArrayList<>(tests.size());
        for (int i = 0; i < tests.size(); i++) {
            final TestExecution test = tests.get(i);
            final LoggedTestResult result = this.runAndLog(i, test).join();
            results.add(result);
        }

        results.forEach(result -> {
            final var testId = result.testId();
            final float durationMs = (float) result.getDurationNanos() / 1_000_000;
            final var durationMsRounded = String.format("%.2f", durationMs);
            final var msg = result.result().message();

            if (result.result().success()) {
                System.out.println("✅ PASSED   [" + testId + "] in " + durationMsRounded + " ms - " + msg);
            } else {
                System.err.println("❌ FAILED   [" + testId + "] in " + durationMsRounded + " ms - " + msg);
            }
        });

        return List.copyOf(results);
    }

    private @NotNull CompletableFuture<@NotNull LoggedTestResult> runAndLog(
            int index,
            @NotNull TestExecution test
    ) {
        final String testId = test.getId();
        System.out.println(("▶ STARTED [" + testId + "]").indent(2));

        final long startedAt = System.nanoTime();
        return testRunner.runTest(index, test)
                .thenApply(result -> new LoggedTestResult(
                        testId,
                        result,
                        startedAt,
                        System.nanoTime()
                ));
    }
}
