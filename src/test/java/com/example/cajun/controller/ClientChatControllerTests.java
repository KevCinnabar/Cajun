package com.example.cajun.controller;

import com.example.cajun.service.ClientChatService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ClientChatControllerTests {

    @Test
    void chatReturnsModelReply() {
        ClientChatService clientChatService = mock(ClientChatService.class);
        ClientChatController clientChatController = new ClientChatController(clientChatService);
        when(clientChatService.chat("Hi there")).thenReturn("Hello from AI");

        ClientChatController.ChatResponse response = clientChatController.chat(
                new ClientChatController.ChatRequest("Hi there")
        );

        assertEquals("Hello from AI", response.reply());
    }

    @Test
    void chatStreamReturnsEmitterAndInvokesService() {
        ClientChatService clientChatService = mock(ClientChatService.class);
        ClientChatController clientChatController = new ClientChatController(clientChatService);
        when(clientChatService.chat("Hi there")).thenReturn("Hello from AI");

        assertNotNull(clientChatController.chatStream(new ClientChatController.ChatRequest("Hi there")));
        verify(clientChatService, timeout(1000)).chat("Hi there");
    }

    @Test
    void prometheusMetricsUsesFixedToolCallMessage() {
        ClientChatService clientChatService = mock(ClientChatService.class);
        ClientChatController clientChatController = new ClientChatController(clientChatService);
        when(clientChatService.chat("get_prometheus_metrics")).thenReturn("node-a=1");

        ClientChatController.ChatResponse response = clientChatController.prometheusMetrics();

        assertEquals("node-a=1", response.reply());
    }
}


