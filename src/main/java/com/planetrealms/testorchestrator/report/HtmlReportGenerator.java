package com.planetrealms.testorchestrator.report;

import com.planetrealms.testorchestrator.test.LoggedTestResult;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class HtmlReportGenerator {

    private static final String TEMPLATE_RESOURCE = "/report-template.html";

    private static final Path REPORT_DIRECTORY = Path.of(
            System.getenv().getOrDefault(
                    "REPORT_DIR",
                    "build/reports/tests"
            )
    );

    private static final String REPORT_FILE_NAME = "test-report.html";

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH);

    private HtmlReportGenerator() {
    }

    public static @NotNull Path generateReport(
            @NotNull List<LoggedTestResult> results
    ) throws IOException {
        final String templateContent = readTemplateResource();

        final int totalTests = results.size();
        final long passedTests = results.stream()
                .filter(result -> result.result().success())
                .count();
        final long failedTests = totalTests - passedTests;

        final double passRate = totalTests == 0
                ? 0.0
                : ((double) passedTests / totalTests) * 100.0;

        final long minStartNanos = results.stream()
                .mapToLong(LoggedTestResult::startedAt)
                .min()
                .orElse(0L);

        final long maxEndNanos = results.stream()
                .mapToLong(LoggedTestResult::endedAt)
                .max()
                .orElse(0L);

        final long totalDurationNanos = maxEndNanos > minStartNanos
                ? maxEndNanos - minStartNanos
                : 0L;

        final String timestamp = ZonedDateTime.now(ZoneId.systemDefault())
                .format(TIMESTAMP_FORMATTER);

        final String overallStatus = totalTests == 0
                ? "NO TESTS"
                : failedTests == 0 ? "SUCCESS" : "FAILED";
        final String overallStatusClass = totalTests == 0
                ? "neutral"
                : failedTests == 0 ? "success" : "failed";

        final StringBuilder rowsBuilder = new StringBuilder();

        for (LoggedTestResult testResult : results) {
            final boolean success = testResult.result().success();
            final String statusClass = success ? "passed" : "failed";
            final String statusText = success ? "PASSED" : "FAILED";
            final String testId = escapeHtml(testResult.testId());
            final String duration = formatDuration(testResult.getDurationNanos());
            final String message = escapeHtml(testResult.result().message());

            rowsBuilder.append("                    <tr class=\"test-row ")
                    .append(statusClass)
                    .append("\" data-status=\"")
                    .append(statusClass)
                    .append("\">\n")
                    .append("                        <td class=\"status-cell ")
                    .append(statusClass)
                    .append("\"><span class=\"status-dot\"></span>")
                    .append(statusText)
                    .append("</td>\n")
                    .append("                        <td class=\"test-name\">")
                    .append(testId)
                    .append("</td>\n")
                    .append("                        <td class=\"duration\">")
                    .append(duration)
                    .append("</td>\n")
                    .append("                        <td class=\"message")
                    .append(success ? "" : " failure-message")
                    .append("\">")
                    .append(message)
                    .append("</td>\n")
                    .append("                    </tr>\n");
        }

        if (results.isEmpty()) {
            rowsBuilder.append("                    <tr>\n")
                    .append("                        <td colspan=\"4\" class=\"empty\">No tests were executed.</td>\n")
                    .append("                    </tr>\n");
        }

        final String reportHtml = templateContent
                .replace("{{GENERATION_TIMESTAMP}}", escapeHtml(timestamp))
                .replace("{{OVERALL_STATUS}}", overallStatus)
                .replace("{{OVERALL_STATUS_CLASS}}", overallStatusClass)
                .replace("{{TOTAL_TESTS}}", String.valueOf(totalTests))
                .replace("{{PASSED_TESTS}}", String.valueOf(passedTests))
                .replace("{{FAILED_TESTS}}", String.valueOf(failedTests))
                .replace("{{PASS_RATE}}", String.format(Locale.ENGLISH, "%.1f", passRate))
                .replace("{{TOTAL_DURATION}}", formatDuration(totalDurationNanos))
                .replace("{{TEST_TABLE_ROWS}}", rowsBuilder.toString());

        final Path outputPath = REPORT_DIRECTORY
                .resolve(REPORT_FILE_NAME)
                .toAbsolutePath()
                .normalize();

        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, reportHtml, StandardCharsets.UTF_8);

        return outputPath;
    }

    private static @NotNull String readTemplateResource() throws IOException {
        try (InputStream inputStream = HtmlReportGenerator.class.getResourceAsStream(TEMPLATE_RESOURCE)) {
            if (inputStream == null)
                throw new IOException("Report template resource not found: " + TEMPLATE_RESOURCE);

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static @NotNull String formatDuration(long nanos) {
        final double milliseconds = (double) nanos / 1_000_000.0;

        if (milliseconds < 1000.0)
            return String.format(Locale.ENGLISH, "%.2f ms", milliseconds);

        final double seconds = milliseconds / 1000.0;
        if (seconds < 60.0)
            return String.format(Locale.ENGLISH, "%.2f s", seconds);

        final long minutes = (long) (seconds / 60.0);
        final double remainingSeconds = seconds % 60.0;
        return String.format(Locale.ENGLISH, "%dm %.2fs", minutes, remainingSeconds);
    }

    private static @NotNull String escapeHtml(String text) {
        if (text == null)
            return "";

        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
