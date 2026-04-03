package com.example.cajun.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app.llm.terminal")
public class TerminalChatProperties {

    private String command = "";
    private List<String> args = new ArrayList<>();
    private long timeoutSeconds = 60;
    private boolean appendMessageAsArgument = true;

    public String getCommand() {
        return command;
    }

    public void setCommand(String command) {
        this.command = command;
    }

    public List<String> getArgs() {
        return args;
    }

    public void setArgs(List<String> args) {
        this.args = args;
    }

    public long getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(long timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public boolean isAppendMessageAsArgument() {
        return appendMessageAsArgument;
    }

    public void setAppendMessageAsArgument(boolean appendMessageAsArgument) {
        this.appendMessageAsArgument = appendMessageAsArgument;
    }
}


