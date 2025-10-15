# Context Compression System

A Java-based conversation history compression system that optimizes LLM context usage through intelligent relevance scoring and KV cache optimization.

## Overview

The system compresses conversation history to fit within token budgets while preserving the most relevant information for current tasks. 
It uses lossless compression techniques to remove non-essential text elements, chosen over Retrieval-Augmented Generation for simplicity.

## Key Features

- **Token Budget Management**: Respects strict token limits (e.g., 500, 100 tokens)
- **Relevance Scoring**: Multi-dimensional scoring using temporal significance, Jaccard similarity, and keyword boosting
- **Chronological Ordering**: Preserves conversation flow in compressed output
- **Error Prioritization**: Prioritizes stack traces and error messages

## Core Components

### PromptCompressor
Main compression engine that orchestrates the entire process:
- Compresses conversation history within token budgets
- Maintains prefix stability for cache optimization
- Returns compressed context with remaining token count

### RelevanceCalculator
Scores conversation turns using:
- **Temporal Significance**: Recent turns get higher scores (exponential decay)
- **Jaccard Similarity**: Measures token overlap between task and turn content
- **Keyword Boosting**: 0.1 points per critical keyword match (error, exception, diff, etc.)

### ContentExtractor
Extracts and processes turn content:
- Combines request reasoning and response payloads
- Reduces stack traces to application-relevant frames
- Handles different payload types (EditResult, ReadResult, CmdResult)

## Algorithm

1. **Score Relevance**: Calculate relevance scores for all turns
2. **Sort by Priority**: Order turns by relevance score (highest first)
3. **Budget Selection**: Greedily select turns within token budget
4. **Chronological Sort**: Reorder selected turns by timestamp
5. **Build Context**: Combine system prompt, history, and task

## Usage

```java
var compressor = new PromptCompressor();
var result = compressor.compress(history, task, budgetTokens);
System.out.println("Compressed: " + result.compressedContext());
System.out.println("Remaining tokens: " + result.remainingTokens());
```

## Example Output

For a 15-turn conversation with 500-token budget:
- Selects most relevant turns (error messages, fixes, reasoning)
- Maintains chronological order in output
- Optimizes for KV cache reuse

## Testing

Run the main method in `PromptCompressor` to see compression examples with both generous (500 tokens) and limited (100 tokens) budgets.

## Architecture

- **Model**: Turn, Request, Response, Action, Payload classes
- **Service**: PromptCompressor, RelevanceCalculator, ContentExtractor
