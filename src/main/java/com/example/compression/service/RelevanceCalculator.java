package com.example.compression.service;

import com.example.compression.model.ScoredTurn;
import com.example.compression.model.Turn;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class RelevanceCalculator {

    private ContentExtractor contentExtractor = new ContentExtractor();

    /**
     * Calculates relevance scores for conversation history turns based on the current task.
     * 
     * @param history List of conversation turns to score
     * @param task Current task description used for relevance calculation
     * @return List of scored turns ordered by their relevance to the task
     */
    public List<ScoredTurn> calculateHistoryRelevance(List<Turn> history, String task) {
        var scoredHistory = new java.util.ArrayList<ScoredTurn>();
        for (int i = 0; i < history.size(); i++) {
            Turn turn = history.get(i);
            double score = calculateTurnRelevance(turn, task, i, history.size());
            scoredHistory.add(new ScoredTurn(turn, score));
        }
        return scoredHistory;
    }

    /**
     * Calculates relevance score for a single turn using temporal significance, Jaccard similarity, and keyword boosting.
     * All of these criteria are optional - if there is need to add/remove them it can be done within the method body
     * 
     * @param turn The conversation turn to score
     * @param task Current task description
     * @param position Position of the turn in the history (0-based)
     * @param totalTurns Total number of turns in the history
     * @return Relevance score between 0.0 and 1.0
     */
    private double calculateTurnRelevance(Turn turn, String task, int position, int totalTurns) {
        String content = contentExtractor.extractContent(turn).toLowerCase();
        double score = 0;

        // Temporal/Positional Significance (0-0.25 points)
        // More recent turns get higher scores using exponential decay with factor 0.9
        // Formula: 0.25 * 0.9^(distance_from_end)
        // Last turn gets full 0.25, previous gets 0.225, etc.
        score += (int) (0.25 * Math.pow(0.9, totalTurns - position - 1));

        Set<String> turnTokens = tokenizeAndNormalize(content);
        Set<String> taskTokens = tokenizeAndNormalize(task);

        // Calculate base relevance score (Jaccard Similarity)
        score += calculateJaccardSimilarity(taskTokens, turnTokens);

        // Apply error boosting, prioritizing software development errors
        // Any similar boost could be added with the specific value
        return applyErrorBoost(taskTokens, turnTokens, score);

    }

    /**
     * Splits text into words, converts to lowercase, and removes common punctuation/stopwords.
     * @param text The input string.
     * @return A set of normalized tokens.
     */
    private Set<String> tokenizeAndNormalize(String text) {
        if (text == null) return Collections.emptySet();
        return Arrays.stream(text.toLowerCase().split("\\s+"))
                .map(token -> token.replaceAll("[^a-z0-9]", " ")) // Remove punctuation
                .filter(token -> !token.isEmpty() && token.length() > 1) // Filter out empty strings and single characters
                // You could add a stop-word filter here for more efficiency
                .collect(Collectors.toSet());
    }

    /**
     * Calculates Jaccard Similarity: |Intersection| / |Union|.
     * This measures the overlap of unique terms between two sets of tokens.
     * @param set1 Tokens from the current query.
     * @param set2 Tokens from the history message.
     * @return Jaccard Similarity score (0.0 to 1.0).
     */
    private double calculateJaccardSimilarity(Set<String> set1, Set<String> set2) {
        Set<String> intersection = new HashSet<>(set1);
        intersection.retainAll(set2); // Keeps only elements common to both sets

        Set<String> union = new HashSet<>(set1);
        union.addAll(set2); // Combines all unique elements

        if (union.isEmpty()) {
            return 0.0;
        }

        return (double) intersection.size() / union.size();
    }

    /**
     * Applies a simple boost for messages containing known important keywords,
     * with a focus on errors.
     * @param queryTokens Normalized tokens of the current query.
     * @param messageTokens Normalized tokens of the history message.
     * @param baseScore The Jaccard Similarity score.
     * @return The boosted score.
     */
    private double applyErrorBoost(Set<String> queryTokens, Set<String> messageTokens, double baseScore) {
        Set<String> criticalKeywords = new HashSet<>(Arrays.asList(
                "error", "exception", "bug", "failed", "stacktrace", "warning"
        ));

        double boost = 0.0;
        for (String keyword : criticalKeywords) {
            String[] keywordParts = keyword.split(" ");
            if (Arrays.stream(keywordParts).anyMatch(messageTokens::contains) &&
                    Arrays.stream(keywordParts).anyMatch(queryTokens::contains)) {
                    boost += 0.1;
                }

        }
        return Math.min(1.0, baseScore + boost);
    }


}
