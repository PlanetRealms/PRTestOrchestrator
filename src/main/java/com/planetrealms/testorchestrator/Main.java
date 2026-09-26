package com.planetrealms.testorchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.AppConfigLoader;
import com.planetrealms.testorchestrator.config.EnvironmentVariablesExporter;
import com.planetrealms.testorchestrator.orchestrator.TestRunner;
import com.planetrealms.testorchestrator.orchestrator.TestSuite;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProbeInfrastructure;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;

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
            testSuite.registerAllAnnotated(Main.class.getPackageName() + ".tests");
            final var results = testSuite.runAllEnabled();

            try {
                final java.nio.file.Path reportPath = com.planetrealms.testorchestrator.report.HtmlReportGenerator.generateReport(
                        results,
                        java.nio.file.Path.of("build", "reports", "bot-test-summary.html")
                );
                System.out.println("📊 Test report generated: " + reportPath.toUri());
            } catch (Exception reportException) {
                System.err.println("⚠️ Failed to generate test report: " + reportException.getMessage());
            }

            return 0;
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            return 1;
        }
    }
}