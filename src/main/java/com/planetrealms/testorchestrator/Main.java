package com.planetrealms.testorchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.AppConfigLoader;
import com.planetrealms.testorchestrator.config.EnvironmentVariablesExporter;
import com.planetrealms.testorchestrator.orchestrator.TestRunner;
import com.planetrealms.testorchestrator.orchestrator.TestSuite;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProbeInfrastructure;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;
import com.planetrealms.testorchestrator.report.HtmlReportGenerator;

import java.nio.file.Path;
import java.util.concurrent.CompletionException;

public final class Main {

    private static final String COMMAND_EXPORT_ENVIRONMENT = "export-environment";
    private static final String COMMAND_RUN = "run";

    static void main(String[] args) {
        System.exit(execute(args));
    }

    private static int execute(String[] args) {
        try {
            final AppConfig config = AppConfigLoader.loadFromClasspath("app-config.json");

            if (args.length == 0) {
                System.err.println(
                        "Missing command. Expected: "
                                + COMMAND_EXPORT_ENVIRONMENT
                                + " or "
                                + COMMAND_RUN
                );
                return 1;
            }

            return switch (args[0]) {
                case COMMAND_EXPORT_ENVIRONMENT -> exportEnvironment(config);
                case COMMAND_RUN -> runTests(config);

                default -> {
                    System.err.println(
                            "Unknown command: " + args[0]
                    );
                    System.err.println(
                            "Expected: "
                                    + COMMAND_EXPORT_ENVIRONMENT
                                    + " or "
                                    + COMMAND_RUN
                    );

                    yield 1;
                }
            };
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            return 1;
        }
    }

    private static int exportEnvironment(AppConfig config) {
        try {
            EnvironmentVariablesExporter.export(config);
            return 0;
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            return 1;
        }
    }

    private static int runTests(AppConfig config) {

        try (ProbeInfrastructure probeInfrastructure = new ProbeInfrastructure(config)) {
            probeInfrastructure.initialize();

            final ProxyProbeClient proxyProbeClient = new ProxyProbeClient(
                    config,
                    probeInfrastructure
            );

            try {
                final var registeredServers = proxyProbeClient.getRegisteredServers().join();
                System.out.println(
                        "Proxy test RPC ready (" + config.rabbitMq().exchanges().proxyEventsExchange()
                                + ", target " + config.rabbitMq().orchestrator().targetProxyServerId()
                                + "); registered backends: " + registeredServers
                );
            } catch (CompletionException error) {
                System.err.println(
                        "Proxy test RPC preflight failed on exchange '"
                                + config.rabbitMq().exchanges().proxyEventsExchange()
                                + "' targeting instance '"
                                + config.rabbitMq().orchestrator().targetProxyServerId()
                                + "'. Check that PRProxy test.enabled=true, its test.exchange matches, "
                                + "and PRProxy is deployed with the new PRTestEvents request classes."
                );
                error.printStackTrace(System.err);
                return 1;
            }

            final BackendProbeClient backendProbeClient = new BackendProbeClient(
                    config,
                    probeInfrastructure
            );

            final TestRunner testRunner = new TestRunner(
                    config,
                    proxyProbeClient,
                    backendProbeClient
            );

            final TestSuite testSuite = new TestSuite(testRunner);
            testSuite.registerAll();
            final var results = testSuite.runAll();

            try {
                final Path reportPath = HtmlReportGenerator.generateReport(results);
                System.out.println("📊 Test report generated: " + reportPath.toUri());
            } catch (Exception reportException) {
                System.err.println("⚠️ Failed to generate test report: " + reportException.getMessage());
            }

            return results.stream().allMatch(result -> result.result().success()) ? 0 : 1;
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            return 1;
        }
    }
}