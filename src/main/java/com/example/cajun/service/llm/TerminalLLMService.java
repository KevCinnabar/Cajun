package com.example.cajun.service.llm;

import com.example.cajun.config.TerminalChatProperties;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class TerminalLLMService {

    private final TerminalChatProperties terminalChatProperties;
    private final TerminalCommandRunner terminalCommandRunner;

    public TerminalLLMService(TerminalChatProperties terminalChatProperties,
                              TerminalCommandRunner terminalCommandRunner) {
        this.terminalChatProperties = terminalChatProperties;
        this.terminalCommandRunner = terminalCommandRunner;
    }

    public boolean isAvailable() {
        return terminalChatProperties.getCommand() != null
                && !terminalChatProperties.getCommand().isBlank();
    }

    public String call(String prompt) {
        if (!isAvailable()) {
            return null;
        }

        List<String> command = new ArrayList<>();
        command.add(terminalChatProperties.getCommand());
        if (terminalChatProperties.getArgs() != null) {
            terminalChatProperties.getArgs().stream()
                    .filter(arg -> arg != null && !arg.isBlank())
                    .forEach(command::add);
        }

        String stdinText = null;
        if (terminalChatProperties.isAppendMessageAsArgument()) {
            command.add(prompt);
        } else {
            stdinText = prompt + System.lineSeparator();
        }

        TerminalCommandResult result = terminalCommandRunner.run(
                command,
                stdinText,
                Duration.ofSeconds(terminalChatProperties.getTimeoutSeconds())
        );

        if (result.timedOut() || result.exitCode() != 0) {
            return null;
        }

        return result.output() != null ? result.output().trim() : null;
    }
}

