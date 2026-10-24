package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.config.RuntimeConfig;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestRunnerTest {

    private final TestRunner runner = new TestRunner(null, null, null);

    @Test
    void preparesEachBotBeforeConnectingTheNext() {
        final List<String> events = new ArrayList<>();
        final List<MinecraftBot> bots = List.of(
                new StubBot("PR_BOT_0", events),
                new StubBot("PR_BOT_1", events),
                new StubBot("PR_BOT_2", events)
        );

        runner.connectBotsSequentially(
                bots,
                runtimeConfig(0),
                null,
                execution(bot -> events.add("prepared:" + bot.getUsername()))
        ).join();

        assertEquals(List.of(
                "connected:PR_BOT_0",
                "prepared:PR_BOT_0",
                "connected:PR_BOT_1",
                "prepared:PR_BOT_1",
                "connected:PR_BOT_2",
                "prepared:PR_BOT_2"
        ), events);
    }

    @Test
    void doesNotWaitAfterTheLastBot() {
        final List<String> events = new ArrayList<>();
        final MinecraftBot bot = new StubBot("PR_BOT_0", events);

        assertTimeout(Duration.ofSeconds(2), () -> {
            runner.connectBotsSequentially(
                    List.of(bot),
                    runtimeConfig(30000),
                    null,
                    execution(ignored -> {})
            ).join();
        });

        assertEquals(List.of("connected:PR_BOT_0"), events);
    }

    @Test
    void stopsConnectingWhenBotSetupFails() {
        final List<String> events = new ArrayList<>();
        final List<MinecraftBot> bots = List.of(
                new StubBot("PR_BOT_0", events),
                new StubBot("PR_BOT_1", events)
        );

        final CompletionException exception = assertThrows(CompletionException.class, () ->
                runner.connectBotsSequentially(
                        bots,
                        runtimeConfig(0),
                        null,
                        execution(bot -> {
                            throw new IllegalStateException("Registration failed");
                        })
                ).join()
        );

        assertTrue(exception.getCause().getMessage().contains("Registration failed"));
        assertEquals(List.of("connected:PR_BOT_0"), events);
    }

    @Test
    void retriesRateLimitedConnectionsBeforePreparingNextBot() {
        final List<String> events = new ArrayList<>();
        final List<MinecraftBot> bots = List.of(
                new StubBot("PR_BOT_0", events, "HTTP 429 Too Many Requests", "Rate limited by Mojang"),
                new StubBot("PR_BOT_1", events)
        );

        runner.connectBotsSequentially(
                bots,
                runtimeConfig(0),
                null,
                execution(bot -> events.add("prepared:" + bot.getUsername()))
        ).join();

        assertEquals(List.of(
                "connected:PR_BOT_0",
                "connected:PR_BOT_0",
                "connected:PR_BOT_0",
                "prepared:PR_BOT_0",
                "connected:PR_BOT_1",
                "prepared:PR_BOT_1"
        ), events);
    }

    @Test
    void givesUpAfterConfiguredMaxAttempts() {
        final List<String> events = new ArrayList<>();
        final MinecraftBot bot = new StubBot(
                "PR_BOT_0",
                events,
                "HTTP 429",
                "Too many requests",
                "Rate limited",
                "Would exceed configured retry count"
        );

        final CompletionException exception = assertThrows(CompletionException.class, () ->
                runner.connectBotsSequentially(
                        List.of(bot),
                        runtimeConfig(0),
                        null,
                        execution(ignored -> {})
                ).join()
        );

        assertTrue(exception.getCause().getMessage().contains("after 3 attempt(s)"));
        assertEquals(3, events.size());
    }

    @Test
    void doesNotRetryUnrelatedConnectionFailures() {
        final List<String> events = new ArrayList<>();
        final MinecraftBot bot = new StubBot("PR_BOT_0", events, "Connection refused");

        assertThrows(CompletionException.class, () ->
                runner.connectBotsSequentially(
                        List.of(bot),
                        runtimeConfig(0),
                        null,
                        execution(ignored -> {})
                ).join()
        );

        assertEquals(List.of("connected:PR_BOT_0"), events);
    }

    @Test
    void doesNotRetryAuthenticationTimeout() {
        final List<String> events = new ArrayList<>();
        final MinecraftBot bot = new StubBot("PR_BOT_0", events, "AUTHENTICATION TIMEOUT");

        assertThrows(CompletionException.class, () ->
                runner.connectBotsSequentially(
                        List.of(bot),
                        runtimeConfig(0),
                        null,
                        execution(ignored -> {})
                ).join()
        );

        assertEquals(List.of("connected:PR_BOT_0"), events);
    }

    @Test
    void recognizesNestedRateLimitErrorsWithoutMisclassifyingOthers() {
        assertTrue(TestRunner.isRateLimitFailure(
                new CompletionException(new IllegalStateException("Disconnected before login: 429"))
        ));
        assertTrue(TestRunner.isRateLimitFailure(new IllegalStateException("Requests throttled")));
        assertTrue(TestRunner.isRateLimitFailure(new IllegalStateException("rate-limit exceeded")));
        assertFalse(TestRunner.isRateLimitFailure(new IllegalStateException("AUTHENTICATION TIMEOUT")));
        assertFalse(TestRunner.isRateLimitFailure(new IllegalStateException("Error 14290")));
    }

    private static RuntimeConfig runtimeConfig(long delayMillis) {
        return new RuntimeConfig(
                "localhost",
                25565,
                "localhost",
                5672,
                "guest",
                "guest",
                delayMillis,
                3,
                0
        );
    }

    private static TestExecution execution(Consumer<MinecraftBot> onConnected) {
        return new TestExecution() {
            @Override
            public void onBotConnected(@NotNull TestContext testContext, @NotNull MinecraftBot bot) {
                onConnected.accept(bot);
            }

            @Override
            public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
                return new TestRequirements(0);
            }

            @Override
            public @NotNull TestResult run(
                    @NotNull TestContext testContext,
                    @NotNull List<@NotNull MinecraftBot> connectedBots
            ) {
                return TestResult.success("Completed");
            }
        };
    }

    private static class StubBot extends MinecraftBot {
        private final String username;
        private final List<String> events;
        private final Queue<String> connectFailures = new ArrayDeque<>();

        StubBot(String username, List<String> events, String... connectFailures) {
            super(username);
            this.username = username;
            this.events = events;
            this.connectFailures.addAll(List.of(connectFailures));
        }

        @Override
        public @NotNull String getUsername() {
            return username;
        }

        @Override
        public @NotNull CompletableFuture<Void> connect(@NotNull String host, int port) {
            events.add("connected:" + username);
            final String failure = connectFailures.poll();
            if (failure != null)
                return CompletableFuture.failedFuture(new IllegalStateException(failure));

            return CompletableFuture.completedFuture(null);
        }
    }
}
