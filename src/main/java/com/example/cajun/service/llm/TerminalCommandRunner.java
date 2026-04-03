package com.example.cajun.service.llm;

import java.time.Duration;
import java.util.List;

public interface TerminalCommandRunner {

    TerminalCommandResult run(List<String> command, String stdinText, Duration timeout);
}

