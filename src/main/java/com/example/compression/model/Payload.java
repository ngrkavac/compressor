package com.example.compression.model;

// Base class for the sealed hierarchy
public abstract sealed class Payload {
    private Payload() {}

    public static final class EditResult extends Payload {
        private final boolean applied;
        private final String diffEcho;

        public EditResult(boolean applied, String diffEcho) {
            this.applied = applied;
            this.diffEcho = diffEcho;
        }

        public boolean applied() { return applied; }
        public String diffEcho() { return diffEcho; }
    }

    public static final class ReadResult extends Payload {
        private final String snippet;
        private final String path;
        private final int fromLine;
        private final int toLine;

        public ReadResult(String snippet, String path, int fromLine, int toLine) {
            this.snippet = snippet;
            this.path = path;
            this.fromLine = fromLine;
            this.toLine = toLine;
        }

        public String snippet() { return snippet; }
        public String path() { return path; }
        public int fromLine() { return fromLine; }
        public int toLine() { return toLine; }
    }

    public static final class CmdResult extends Payload {
        private final int exitCode;
        private final String stdout;
        private final String stderr;

        // Note: Java doesn't have default parameters like Kotlin.
        // We handle nullable Strings by simply allowing null arguments.
        public CmdResult(int exitCode, String stdout, String stderr) {
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.stderr = stderr;
        }

        public int exitCode() { return exitCode; }
        public String stdout() { return stdout; }
        public String stderr() { return stderr; }
    }
}
