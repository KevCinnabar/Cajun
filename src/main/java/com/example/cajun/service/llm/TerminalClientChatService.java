package com.example.cajun.service.llm;

import com.example.cajun.config.TerminalChatProperties;
import com.example.cajun.service.ClientChatService;
import com.example.cajun.service.rag.RAGService;
import com.example.cajun.service.tools.PrometheusToolService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class TerminalClientChatService implements ClientChatService {

    private static final String PROMETHEUS_TOOL_CALL = "get_prometheus_metrics";

    private final TerminalChatProperties terminalChatProperties;
    private final TerminalCommandRunner terminalCommandRunner;
    private final List<RAGService> ragServices;
    private final PrometheusToolService prometheusToolService;

    public TerminalClientChatService(TerminalChatProperties terminalChatProperties,
                                     TerminalCommandRunner terminalCommandRunner,
                                     List<RAGService> ragServices,
                                     PrometheusToolService prometheusToolService) {
        this.terminalChatProperties = terminalChatProperties;
        this.terminalCommandRunner = terminalCommandRunner;
        this.ragServices = ragServices;
        this.prometheusToolService = prometheusToolService;
    }

    @Override
    public String chat(String message) {
        if (message == null || message.isBlank()) {
            return "Please provide a non-empty message.";
        }

        String normalizedMessage = message.trim();

        // Route to first matching RAG service (ordered by @Order annotation)
        for (RAGService rag : ragServices) {
            if (rag.supports(normalizedMessage)) {
                return rag.process(normalizedMessage);
            }
        }

        if (PROMETHEUS_TOOL_CALL.equalsIgnoreCase(normalizedMessage)
                || ("tool:" + PROMETHEUS_TOOL_CALL).equalsIgnoreCase(normalizedMessage)) {
            return prometheusToolService.queryMetrics();
        }

        if (terminalChatProperties.getCommand() == null || terminalChatProperties.getCommand().isBlank()) {
            return "Terminal LLM command is not configured.";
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
            command.add(normalizedMessage);
        } else {
            stdinText = normalizedMessage + System.lineSeparator();
        }

        TerminalCommandResult result = terminalCommandRunner.run(
                command,
                stdinText,
                Duration.ofSeconds(terminalChatProperties.getTimeoutSeconds())
        );

        if (result.timedOut()) {
            return "The terminal LLM command timed out.";
        }

        String content = result.output() == null ? "" : result.output().trim();
        if (result.exitCode() != 0) {
            return content.isEmpty()
                    ? "Terminal LLM command failed with exit code " + result.exitCode() + "."
                    : content;
        }

        return content;
    }
}




