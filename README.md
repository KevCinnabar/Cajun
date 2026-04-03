# Cajun ClientChat Example

This project exposes a REST API that calls an LLM through a terminal command.
It also implements a RAG (Retrieval-Augmented Generation) architecture for intelligent metric diagnosis.

## Architecture: RAG Pipeline

The system is built as a **multi-RAG composition** with different services handling different intent types:

### RAGService Interface

All RAG implementations follow the standard 3-phase pattern:

```
User Input
  ↓
[Retrieval] Fetch data from external sources (Prometheus, logs, docs)
  ↓
[Augmentation] Enhance prompt with retrieved context
  ↓
[Generation] Call LLM with augmented prompt
  ↓
Final Response
```

### Current RAG Implementations

#### MetricsDiagnosisService (implements RAGService)
- **Detects**: Questions about metric spikes (e.g., "Why is Metric A spiking?")
- **Retrieval**: Queries Prometheus for metric spike ratios (max_5m / avg_1h)
- **Augmentation**: Builds context with current metric and dependency metrics (B, C)
- **Generation**: LLM analyzes data and explains likely root cause

Example flow:
```
User: "Metrics A has a spike"
  ↓ [Supports check via LLM]
  ↓ [Retrieves A, B, C spike ratios from Prometheus]
  ↓ [Augments prompt with metric data]
  ↓ [LLM generates: "Metric A is spiking because Metric B increased..."]
```

### Router Pattern

`TerminalClientChatService` acts as a **RAG Router**, selecting the right handler:

```
Message arrives
  ↓
1. Check MetricsDiagnosisService.supports() → if yes, use MetricsDiagnosisService RAG
  ↓ (if no)
2. Check for explicit tool call (get_prometheus_metrics) → use PrometheusToolService
  ↓ (if no)
3. Check LLM configuration → use Terminal LLM fallback
```

### Extending with More RAGs

You can add more RAG services following the same pattern:

```java
public class LogAnalysisService implements RAGService {
    @Override
    public boolean supports(String message) {
        // Check if this is a log analysis question
    }
    
    @Override
    public Map<String, Object> retrieve(String message) {
        // Query log database/Elasticsearch
    }
    
    @Override
    public String augment(String message, Map<String, Object> data) {
        // Prepare log data for LLM
    }
    
    @Override
    public String generate(String augmentedPrompt) {
        // Call LLM with logs
    }
}
```

Then register it in `TerminalClientChatService`:

```java
if (metricsRAG.supports(message)) return metricsRAG.process(message);
if (logsRAG.supports(message)) return logsRAG.process(message);
if (docsRAG.supports(message)) return docsRAG.process(message);
// ... fallback to terminal LLM
```

## Endpoint

- `POST /api/client-chat`
- `POST /api/client-chat/stream` (SSE)
- `GET /api/client-chat/tools/prometheus-metrics` (tool call)
- Request body:

```json
{
  "message": "Explain Spring AI in one sentence"
}
```

- Response body:

```json
{
  "reply": "...model response..."
}
```

## Configuration

Configure the terminal command in `src/main/resources/application.properties` (or via env vars):

```bash
app.llm.terminal.command=${LLM_TERMINAL_COMMAND:}
app.llm.terminal.args=${LLM_TERMINAL_ARGS:}
app.llm.terminal.timeout-seconds=${LLM_TERMINAL_TIMEOUT_SECONDS:60}
app.llm.terminal.append-message-as-argument=${LLM_TERMINAL_APPEND_AS_ARG:true}
app.prometheus.base-url=${PROMETHEUS_BASE_URL:http://localhost:9090}
```

If your CLI expects stdin instead of a prompt argument, set:

```bash
app.llm.terminal.append-message-as-argument=false
```

Example for Ollama:

```bash
export LLM_TERMINAL_COMMAND=ollama
export LLM_TERMINAL_ARGS=run,llama3.2
```

Example for a custom CLI:

```bash
export LLM_TERMINAL_COMMAND=my-llm-cli
export LLM_TERMINAL_ARGS=chat,--model,my-model
```

## Run

```bash
./gradlew bootRun
```

## Quick test

```bash
curl -X POST http://localhost:8080/api/client-chat \
  -H "Content-Type: application/json" \
  -d '{"message":"Write a short welcome line"}'
```

```bash
curl -N -X POST http://localhost:8080/api/client-chat/stream \
  -H "Content-Type: application/json" \
  -H "Accept: text/event-stream" \
  -d '{"message":"Write a short welcome line"}'
```

```bash
curl -X GET http://localhost:8080/api/client-chat/tools/prometheus-metrics
```

Ask a spike diagnosis question through the normal chat endpoint:

```bash
curl -X POST http://localhost:8080/api/client-chat \
  -H "Content-Type: application/json" \
  -d '{"message":"Metrics A has a spike"}'
```

Current built-in diagnosis logic:

- Detects questions that include both `spike` and `metric/metrics <letter>`.
- Checks `metric_a` spike ratio first.
- If `metric_a` spikes, checks dependency metrics `metric_b` and `metric_c`.
- Returns the likely cause based on the larger dependency spike ratio.

## System Architecture Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                  ClientChatController                       │
│         (POST /api/client-chat, GET /stream, etc)          │
└──────────────────────┬──────────────────────────────────────┘
                       │
                       ↓
┌──────────────────────────────────────────────────────────────┐
│              TerminalClientChatService                       │
│                  (RAG Router)                                │
└──────────────────────┬──────────────────────────────────────┘
                       │
         ┌─────────────┼─────────────┐
         ↓             ↓             ↓
    ┌─────────┐   ┌──────────┐  ┌──────────┐
    │ Metrics │   │Prometheus│  │Terminal  │
    │Diagnosis│   │Tool Call │  │LLM       │
    │RAG#1    │   │          │  │(Fallback)│
    └─────────┘   └──────────┘  └──────────┘
         │
    ┌────┴─────┬──────────┬──────────┐
    ↓          ↓          ↓          ↓
 Support  Retrieve   Augment   Generate
 (Check)  (Prom)     (Build)   (LLM)
          (metric    (prompt)
           ratios)

Data Sources:
  • Prometheus: metric_a, metric_b, metric_c spike ratios
  • Terminal LLM: Decision making, analysis, text generation
```

## Data Flow Example

```
Query: "Metrics A has a spike"

1. TerminalClientChatService.chat("Metrics A has a spike")
   ↓
2. MetricsDiagnosisService.supports() → calls LLM
   → LLM: "Is this a spike question?" → "yes"
   ↓
3. MetricsDiagnosisService.process(message)
   ├─ retrieve(message):
   │  ├─ LLM extracts metric name → "a"
   │  ├─ Prometheus queries:
   │  │  ├─ max_5m(metric_a) = 2.0
   │  │  ├─ avg_1h(metric_a) = 1.0  → ratio = 2.0
   │  │  ├─ max_5m(metric_b) = 1.8  → ratio = 1.8
   │  │  └─ max_5m(metric_c) = 1.1  → ratio = 1.1
   │  └─ Returns: {metricName: "a", metricRatio: 2.0, dependencyInfo: "..."}
   │
   ├─ augment(message, retrievedData):
   │  → Builds prompt with metric data
   │
   └─ generate(augmentedPrompt):
      → LLM analyzes → "Metric A is spiking because Metric B has increased..."
         
4. Response returned to user
```
