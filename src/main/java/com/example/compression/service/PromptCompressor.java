package com.example.compression.service;

import com.example.compression.model.ScoredTurn;
import com.example.compression.model.Turn;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/*
Losless compression technique reduces the context size with removing non-essential text elements.
It was chosen over Retrieval-Augmented Generation for its simplicity.
 */
public class PromptCompressor {

    private RelevanceCalculator relevanceCalculator = new RelevanceCalculator();
    private ContentExtractor contentExtractor = new ContentExtractor();
    
    private static final String SYSTEM_PROMPT = "You are a helpful AI assistant. Follow instructions carefully and provide accurate responses.";
    private static final int CHARS_PER_TOKEN = 4;
    private String previousContext = "";
    
    public record CompressionResult(String compressedContext, int remainingTokens) {}
    
    /**
     * Compresses conversation history into a token-budget-aware context while maintaining prefix stability.
     * Function returns compressed context and the number of remaining tokens
     * 
     * @param history List of conversation turns to compress
     * @param task Current task description
     * @param budgetTokens Maximum tokens allowed in the compressed context
     * @return CompressionResult containing the compressed context and remaining token count
     */
    public CompressionResult compress(List<Turn> history, String task, int budgetTokens) {
        var scoredHistory = relevanceCalculator.calculateHistoryRelevance(history, task);
        var context = buildContext(scoredHistory, task, budgetTokens);
        int remainingTokens = calculateRemainingTokens(context, budgetTokens);
        previousContext = context;
        return new CompressionResult(context, remainingTokens);
    }

    private String buildContext(List<ScoredTurn> history, String task, int budgetTokens) {
        var systemSection = SYSTEM_PROMPT;

        var contextBuilder = new StringBuilder();
        var stablePrefix = findStablePrefix(systemSection);
        contextBuilder.append(stablePrefix);

        var taskSection = "\n\nTask: " + task;
        int reservedTokens = estimateTokens(systemSection + taskSection);

        var selectedHistory = selectRelevantHistory(history, budgetTokens - reservedTokens);
        var historySection = formatHistory(selectedHistory);
        contextBuilder.append(historySection);
        contextBuilder.append(taskSection);
        return contextBuilder.toString();
    }
    
    /**
     * Finds the longest common prefix between previous and current context to optimize LLM KV cache reuse.
     * 
     * @param newStart The new context start (typically system prompt)
     * @return Combined string with stable prefix from previous context plus new content
     */
    private String findStablePrefix(String newStart) {
        if (previousContext.isEmpty()) return newStart;
        int commonLength = getCommonLength(newStart);
        return previousContext.substring(0, commonLength) + newStart.substring(commonLength);
    }
    
    private List<ScoredTurn> selectRelevantHistory(List<ScoredTurn> history, int availableTokens) {
        if (availableTokens < 0) {
            return List.of();
        }
        
        // Step 1: Sort all turns by relevance score (highest first)
        var sortedByPriority = history.stream()
            .sorted((a, b) -> Double.compare(b.score(), a.score()))
            .toList();
        
        var selectedTurns = new java.util.ArrayList<ScoredTurn>();
        int usedTokens = 0;
        
        // Step 2: Iterate through priority-sorted turns and add until budget exhausted
        for (ScoredTurn turn : sortedByPriority) {
            int turnTokens = estimateTokens(formatTurn(turn.turn()));
            if (usedTokens + turnTokens <= availableTokens) {
                selectedTurns.add(turn);
                usedTokens += turnTokens;
            }
        }
        
        // Step 3: Sort selected turns chronologically for final output
        return selectedTurns.stream()
            .sorted(Comparator.comparingLong(a -> a.turn().ts()))
            .toList();
    }
    
    private String formatHistory(List<ScoredTurn> turns) {
        if (turns.isEmpty()) return "\n\nHistory: (empty)";
        return "\n\nHistory:\n" + turns.stream()
            .map(st -> formatTurn(st.turn()))
            .collect(Collectors.joining("\n"));
    }
    
    private String formatTurn(Turn turn) {
        return "[" + turn.ts() + "]: " + contentExtractor.extractContent(turn);
    }
    
    private int estimateTokens(String text) {
        return Math.max(1, text.length() / CHARS_PER_TOKEN);
    }

    private int calculateRemainingTokens(String currentContext, int budgetTokens) {
        int totalTokens = estimateTokens(currentContext);
        if (previousContext.isEmpty()) {
            return totalTokens;
        }
        int commonLength = getCommonLength(currentContext);
        int cachedTokens = estimateTokens(currentContext.substring(0, commonLength));
        return budgetTokens - cachedTokens;
    }

    private int getCommonLength(String currentContext) {
        int minLength = Math.min(previousContext.length(), currentContext.length());
        int commonLength = 0;
        while (commonLength < minLength && previousContext.charAt(commonLength) == currentContext.charAt(commonLength)) {
            commonLength++;
        }
        return commonLength;
    }

    public static void main(String[] args) {
        var compressor = new PromptCompressor();
        
        var history = List.of(
            new Turn(1000L, new com.example.compression.model.Request(new com.example.compression.model.Action.ReadFile("UserService.java", 1, 50), "Reading user service implementation"), new com.example.compression.model.Response(new com.example.compression.model.Payload.ReadResult("public class UserService", "UserService.java", 1, 50))),
            new Turn(2000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("mvn compile"), "Compiling project"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(1, "", "Exception in thread \"main\" java.lang.NullPointerException\n\tat com.example.compression.service.UserService.findById(UserService.java:45)\n\tat com.example.compression.controller.UserController.getUser(UserController.java:23)\n\tat java.base/jdk.internal.reflect.NativeMethodAccessorImpl.invoke0(Native Method)\n\tat java.base/jdk.internal.reflect.NativeMethodAccessorImpl.invoke(NativeMethodAccessorImpl.java:77)"))),
            new Turn(3000L, new com.example.compression.model.Request(new com.example.compression.model.Action.EditFile("UserService.java", "+null check"), "Adding null validation"), new com.example.compression.model.Response(new com.example.compression.model.Payload.EditResult(true, "Applied null check diff"))),
            new Turn(4000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("mvn test"), "Running tests"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(0, "Tests passed", ""))),
            new Turn(5000L, new com.example.compression.model.Request(new com.example.compression.model.Action.ReadFile("AuthService.java", 10, 30), "Reviewing authentication logic"), new com.example.compression.model.Response(new com.example.compression.model.Payload.ReadResult("authentication method", "AuthService.java", 10, 30))),
            new Turn(6000L, new com.example.compression.model.Request(new com.example.compression.model.Action.EditFile("AuthService.java", "+security fix"), "Implementing security enhancement"), new com.example.compression.model.Response(new com.example.compression.model.Payload.EditResult(false, "N/A"))),
            new Turn(7000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("git diff"), "Checking changes"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(0, "diff output", ""))),
            new Turn(8000L, new com.example.compression.model.Request(new com.example.compression.model.Action.ReadFile("DatabaseConfig.java", 1, 20), "Reading database configuration"), new com.example.compression.model.Response(new com.example.compression.model.Payload.ReadResult("database settings", "DatabaseConfig.java", 1, 20))),
            new Turn(9000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("mvn clean install"), "Building project"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(1, "", "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.8.1:compile (default-compile) on project app: Compilation failure\n[ERROR] /src/main/java/com/example/compression/service/DatabaseService.java:[15,8] cannot find symbol\n[ERROR]   symbol:   class ConnectionPool\n[ERROR]   location: class com.example.compression.service.DatabaseService\n[ERROR] -> [Help 1]"))),
            new Turn(10000L, new com.example.compression.model.Request(new com.example.compression.model.Action.EditFile("pom.xml", "+dependency"), "Adding missing dependency"), new com.example.compression.model.Response(new com.example.compression.model.Payload.EditResult(true, "Added dependency to pom.xml"))),
            new Turn(11000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("mvn compile"), "Recompiling after dependency fix"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(0, "Compilation successful", ""))),
            new Turn(12000L, new com.example.compression.model.Request(new com.example.compression.model.Action.ReadFile("ApiController.java", 5, 25), "Reviewing API endpoints"), new com.example.compression.model.Response(new com.example.compression.model.Payload.ReadResult("REST API methods", "ApiController.java", 5, 25))),
            new Turn(13000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("curl -X GET /api/users"), "Testing API endpoint"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(1, "", "curl: (7) Failed to connect to localhost port 8080: Connection refused\norg.springframework.web.client.ResourceAccessException: I/O error on GET request for \"http://localhost:8080/api/users\": Connection refused\n\tat org.springframework.web.client.RestTemplate.doExecute(RestTemplate.java:751)\n\tat com.example.compression.service.ApiService.getUsers(ApiService.java:32)"))),
            new Turn(14000L, new com.example.compression.model.Request(new com.example.compression.model.Action.EditFile("application.properties", "+server.port=8080"), "Configuring server port"), new com.example.compression.model.Response(new com.example.compression.model.Payload.EditResult(true, "Updated server configuration"))),
            new Turn(15000L, new com.example.compression.model.Request(new com.example.compression.model.Action.RunCmd("java -jar app.jar"), "Starting application"), new com.example.compression.model.Response(new com.example.compression.model.Payload.CmdResult(0, "Application started on port 8080", "")))
        );
        
        String task = "Fix NullPointerException and compilation errors in the Java application";
        int budgetTokens = 500;
        
        System.out.println("=== Context Compression Demo ===");
        System.out.println("Task: " + task);
        System.out.println("Budget: " + budgetTokens + " tokens");
        System.out.println("History size: " + history.size() + " turns\n");
        
        var result = compressor.compress(history, task, budgetTokens);
        
        System.out.println("=== Compression Result ===");
        System.out.println("Remaining tokens: " + result.remainingTokens());
        System.out.println("\n=== Compressed Context ===");
        System.out.println(result.compressedContext());
        
        // Second scenario with limited budget
        System.out.println("\n\n=== Limited Budget Scenario ===");
        int limitedBudget = 100;
        System.out.println("Task: " + task);
        System.out.println("Budget: " + limitedBudget + " tokens");
        System.out.println("History size: " + history.size() + " turns\n");
        
        var limitedResult = compressor.compress(history, task, limitedBudget);
        
        System.out.println("=== Limited Compression Result ===");
        System.out.println("Remaining tokens: " + limitedResult.remainingTokens());
        System.out.println("\n=== Limited Compressed Context ===");
        System.out.println(limitedResult.compressedContext());
    }
}
