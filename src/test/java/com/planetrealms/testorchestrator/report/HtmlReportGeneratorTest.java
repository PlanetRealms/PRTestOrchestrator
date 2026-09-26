package com.planetrealms.testorchestrator.report;

import com.planetrealms.testorchestrator.test.LoggedTestResult;
import com.planetrealms.testorchestrator.test.TestResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class HtmlReportGeneratorTest {

    public static void main(String[] args) throws IOException {
        Path tempReport = Files.createTempFile("test-report-", ".html");

        List<LoggedTestResult> mockResults = List.of(
                new LoggedTestResult("CanConnectTest", 1, new TestResult(true, "Connected successfully"), 1000000000L, 1500000000L),
                new LoggedTestResult("QueueTest", 2, new TestResult(false, "Queue timed out"), 2000000000L, 4500000000L)
        );

        Path generatedPath = HtmlReportGenerator.generateReport(mockResults, tempReport);

        String htmlContent = Files.readString(generatedPath);

        if (!htmlContent.contains("CanConnectTest")) {
            throw new AssertionError("HTML report missing CanConnectTest");
        }
        if (!htmlContent.contains("QueueTest")) {
            throw new AssertionError("HTML report missing QueueTest");
        }
        if (!htmlContent.contains("PASSED")) {
            throw new AssertionError("HTML report missing PASSED badge");
        }
        if (!htmlContent.contains("FAILED")) {
            throw new AssertionError("HTML report missing FAILED badge");
        }
        if (!htmlContent.contains("50.0%")) {
            throw new AssertionError("HTML report pass rate calculation incorrect");
        }
        if (!htmlContent.contains("Total Tests")) {
            throw new AssertionError("HTML report missing Total Tests header");
        }

        System.out.println("✅ HtmlReportGeneratorTest passed successfully!");
        System.out.println("Generated report length: " + htmlContent.length() + " bytes");
        System.out.println("Generated report file path: " + generatedPath.toUri());

        Files.deleteIfExists(tempReport);
    }
}
