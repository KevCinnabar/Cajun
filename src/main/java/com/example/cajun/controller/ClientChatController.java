package com.example.cajun.controller;

import com.example.cajun.service.ClientChatService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/client-chat")
public class ClientChatController {

    private final ClientChatService clientChatService;

    public ClientChatController(ClientChatService clientChatService) {
        this.clientChatService = clientChatService;
    }

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest request) {
        String reply = clientChatService.chat(request.message());
        return new ChatResponse(reply);
    }

    @GetMapping("/tools/prometheus-metrics")
    public ChatResponse prometheusMetrics() {
        String reply = clientChatService.chat("get_prometheus_metrics");
        return new ChatResponse(reply);
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody ChatRequest request) {
        SseEmitter emitter = new SseEmitter(0L);

        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event().name("start").data("stream-start"));

                String reply = clientChatService.chat(request.message());
                if (reply == null || reply.isBlank()) {
                    emitter.send(SseEmitter.event().name("chunk").data(""));
                } else {
                    for (String token : reply.split("\\s+")) {
                        emitter.send(SseEmitter.event().name("chunk").data(token));
                    }
                }

                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
            } catch (IOException e) {
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    public record ChatRequest(String message) {
    }

    public record ChatResponse(String reply) {
    }
}

