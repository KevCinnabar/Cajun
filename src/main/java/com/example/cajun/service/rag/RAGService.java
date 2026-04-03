package com.example.cajun.service.rag;

import java.util.Map;

/**
 * RAGService interface defines the Retrieval-Augmented Generation pattern.
 *
 * RAG is a three-step process:
 * 1. Retrieval: Extract relevant data from external sources (e.g., Prometheus)
 * 2. Augmentation: Enhance the user's prompt with retrieved context
 * 3. Generation: Use LLM to generate response based on augmented prompt
 */
public interface RAGService {

    /**
     * Check if this RAG service can handle the given user message.
     *
     * @param message User's question
     * @return true if this service supports processing the message
     */
    boolean supports(String message);

    /**
     * Retrieval phase: Fetch relevant data from external sources.
     * Example: Query Prometheus metrics, search document database, etc.
     *
     * @param message User's question
     * @return Map of retrieved data (metric values, documents, etc.)
     */
    Map<String, Object> retrieve(String message);

    /**
     * Augmentation phase: Enhance the user's message with retrieved context.
     * This prepares the prompt that will be sent to the LLM.
     *
     * @param message Original user question
     * @param retrievedData Data from retrieval phase
     * @return Augmented prompt ready for LLM
     */
    String augment(String message, Map<String, Object> retrievedData);

    /**
     * Generation phase: Call LLM to generate final response.
     *
     * @param augmentedPrompt Prompt with context from augmentation phase
     * @return LLM-generated response
     */
    String generate(String augmentedPrompt);

    /**
     * Full RAG pipeline: Combines retrieval → augmentation → generation.
     * This is the main entry point for processing a user message.
     *
     * @param message User's question
     * @return Final response after RAG pipeline
     */
    String process(String message);
}
