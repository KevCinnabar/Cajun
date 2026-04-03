package com.example.cajun.service.llm;

public record TerminalCommandResult(int exitCode, String output, boolean timedOut) {
}

