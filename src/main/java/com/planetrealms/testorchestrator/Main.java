package com.planetrealms.testorchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.AppConfigLoader;
import com.planetrealms.testorchestrator.orchestrator.TestRunner;
import com.planetrealms.testorchestrator.orchestrator.TestSuite;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProbeInfrastructure;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;

public final class Main {

    public static void main(String[] args) {
        ProbeInfrastructure probeInfrastructure = null;

        try {
            final AppConfig config = AppConfigLoader.loadFromClasspath("app-config.json");

            probeInfrastructure = new ProbeInfrastructure(config);
            probeInfrastructure.initialize();

            final ProxyProbeClient proxyProbeClient = new ProxyProbeClient(config, probeInfrastructure);
            final BackendProbeClient backendProbeClient = new BackendProbeClient(config, probeInfrastructure);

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

            System.exit(0);
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            System.exit(1);
        } finally {
            if (probeInfrastructure != null) {
                try {
                    probeInfrastructure.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
