package com.example.compression.service;

import com.example.compression.model.Payload;
import com.example.compression.model.Turn;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ContentExtractor {

    // Predefined service package prefixes to keep relevant exception only
    private static final List<String> SERVICE_PACKAGES = List.of("com.example.compression.service");

    // Regex to extract the class name from a stack trace line:
    // E.g., from "\tat com.myapp.MyClass.method(MyClass.java:10)" extracts "com.myapp.MyClass"
    private static final Pattern STACK_FRAME_PATTERN = Pattern.compile("^\\tat\\s+([^(]+)\\(([^)]+)\\)$");

    /**
     * Extracts textual content from a conversation turn by applying custom criteria.
     * 
     * @param turn The conversation turn to extract content from
     * @return Combined string content from the turn's request and response
     */
    public String extractContent(Turn turn) {
        var sb = new StringBuilder();
        if (turn.request() != null && turn.request().reasoning() != null) {
            sb.append(turn.request().reasoning());
        }
        if (turn.response() != null && turn.response().payload() != null) {
            if (!sb.isEmpty()) {
                sb.append(" ");
            }
            sb.append(extractPayloadContent(turn.response().payload()));
        }
        return sb.toString();
    }

    private String extractPayloadContent(Payload payload) {
        return switch (payload) {
            case Payload.EditResult e -> e.applied() ? e.diffEcho() : "N/A";
            case Payload.ReadResult r -> String.format("%s [%s:%d-%d]", r.snippet(), r.path(), r.fromLine(), r.toLine());
            case Payload.CmdResult c -> c.stdout() + " " + reduceErrorInformation(c.stderr());
        };
    }

    /**
     * Reduces a raw string stack trace, keeping only elements that match
     * one of the provided application package prefixes.
     *
     * @param stackTraceString The full stack trace string (e.g., from a log file).
     * @return A condensed, formatted string of the relevant stack trace.
     */
    private String reduceErrorInformation(String stackTraceString) {
        if (stackTraceString == null || stackTraceString.trim().isEmpty()) {
            return "No stack trace information.";
        }

        String[] lines = stackTraceString.split("\\r?\\n");
        List<String> relevantLines = new ArrayList<>();

        boolean startedAppTrace = false;
        String exceptionLine = null;
        int originalFrameCount = 0;

        // We handle one exception block at a time (recursing for 'Caused by:')
        for (String line : lines) {
            String trimmedLine = line.trim();

            if (trimmedLine.isEmpty()) continue;

            if (trimmedLine.startsWith("at ")) {
                originalFrameCount++;

                Matcher matcher = STACK_FRAME_PATTERN.matcher(trimmedLine);
                if (!matcher.matches()) continue;

                // Group 1 is the full method call: "com.myapp.MyClass.method"
                String fullMethod = matcher.group(1).trim();
                // We assume the class name is everything up to the last dot
                int lastDotIndex = fullMethod.lastIndexOf('.');
                String className = (lastDotIndex != -1) ? fullMethod.substring(0, lastDotIndex) : fullMethod;

                boolean servicePackage = isServicePackage(className);

                if (servicePackage) {
                    relevantLines.add(line);
                    startedAppTrace = true;
                } else if (relevantLines.isEmpty() && exceptionLine != null) {
                    // Keep the first frame if it's not app code, right after the exception line
                    relevantLines.add(line);
                } else if (startedAppTrace) {
                    // Stop once we leave the application code after having entered it
                    // and suppress the rest of the framework calls.
                    break;
                }
            } else if (trimmedLine.startsWith("Caused by:")) {
                // End of the current trace block. Recursively process the rest.
                int causeIndex = stackTraceString.indexOf(trimmedLine);
                String remainingTrace = stackTraceString.substring(causeIndex);

                // Reconstruct the reduced output
                String reducedOutput = exceptionLine + System.lineSeparator();
                for (String relLine : relevantLines) {
                    reducedOutput += relLine + System.lineSeparator();
                }

                int suppressedCount = originalFrameCount - relevantLines.size();
                if (suppressedCount > 0) {
                    reducedOutput += String.format("\t... %d log lines suppressed ...%n", suppressedCount);
                }

                // Add the reduced inner cause
                reducedOutput += "Caused by: " + reduceErrorInformation(remainingTrace.substring(trimmedLine.length()).trim());
                return reducedOutput.trim();

            } else if (exceptionLine == null) {
                // The first non-empty line that isn't a trace or cause is the exception line.
                exceptionLine = line;
            }
        }

        // Final reconstruction for the outermost (or non-caused) exception block
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);

        if (exceptionLine != null) {
            pw.println(exceptionLine);
        }

        for (String relLine : relevantLines) {
            pw.println(relLine);
        }

        int suppressedCount = originalFrameCount - relevantLines.size();
        if (suppressedCount > 0) {
            pw.printf("\t... %d log lines suppressed ...%n", suppressedCount);
        }

        return sw.toString().trim();
    }

    /**
     * Helper method to check if a class name starts with any of the service prefixes.
     */
    private boolean isServicePackage(String className) {
        for (String prefix : ContentExtractor.SERVICE_PACKAGES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
