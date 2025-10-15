package com.example.compression.model;

// Base class for the sealed hierarchy
public abstract sealed class Action {
    // Private constructor prevents external subclasses
    private Action() {}

    public static final class EditFile extends Action {
        private final String path;
        private final String diff; // unified diff

        public EditFile(String path, String diff) {
            this.path = path;
            this.diff = diff;
        }

        public String path() { return path; }
        public String diff() { return diff; }

        // Standard record methods (equals, hashCode, toString) would be here
    }

    public static final class ReadFile extends Action {
        private final String path;
        private final int fromLine;
        private final int toLine;

        public ReadFile(String path, int fromLine, int toLine) {
            this.path = path;
            this.fromLine = fromLine;
            this.toLine = toLine;
        }

        public String path() { return path; }
        public int fromLine() { return fromLine; }
        public int toLine() { return toLine; }
    }

    public static final class RunCmd extends Action {
        private final String cmd;

        public RunCmd(String cmd) {
            this.cmd = cmd;
        }

        public String cmd() { return cmd; }
    }
}
