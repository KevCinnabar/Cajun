package com.example.cajun.service.llm;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class DefaultTerminalCommandRunner implements TerminalCommandRunner {

    @Override
    public TerminalCommandResult run(List<String> command, String stdinText, Duration timeout) {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);

        Process process;
        try {
            process = processBuilder.start();
        } catch (IOException e) {
            return new TerminalCommandResult(1, "Failed to start command: " + e.getMessage(), false);
        }

        if (stdinText != null) {
            try (var stdin = process.getOutputStream()) {
                stdin.write(stdinText.getBytes(StandardCharsets.UTF_8));
                stdin.flush();
            } catch (IOException e) {
                process.destroyForcibly();
                return new TerminalCommandResult(1, "Failed to write prompt to stdin: " + e.getMessage(), false);
            }
        }

        boolean finished;
        try {
            finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new TerminalCommandResult(1, "Command execution interrupted.", false);
        }

        if (!finished) {
            process.destroyForcibly();
            return new TerminalCommandResult(124, "Command timed out.", true);
        }

        try {
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new TerminalCommandResult(process.exitValue(), output, false);
        } catch (IOException e) {
            return new TerminalCommandResult(1, "Failed to read command output: " + e.getMessage(), false);
        }
    }
}

