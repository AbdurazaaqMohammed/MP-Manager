package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Options controlling which methods receive logging calls and where logs go.
 */
public record ApkLogInjectOptions(
        boolean includeConstructors,
        boolean includeStaticInitializers,
        boolean skipLibraries,
        boolean includeSynthetic,
        boolean logEntry,
        boolean logExit,
        boolean logFieldReads,
        boolean logFieldWrites,
        boolean logArguments,
        boolean logReturnValues,
        String logLevel,
        String outputMode,
        String logFilePath,
        String packageName) {
    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private boolean includeConstructors = true;
        private boolean includeStaticInitializers = false;
        private boolean skipLibraries = true;
        private boolean includeSynthetic = false;
        private boolean logEntry = true;
        private boolean logExit = true;
        private boolean logFieldReads = false;
        private boolean logFieldWrites = false;
        private boolean logArguments = false;
        private boolean logReturnValues = false;
        private String logLevel = "d";
        private String outputMode = "both";
        private String logFilePath = "";
        private String packageName = "";

        private Builder() {
        }

        private Builder(ApkLogInjectOptions base) {
            this.includeConstructors = base.includeConstructors;
            this.includeStaticInitializers = base.includeStaticInitializers;
            this.skipLibraries = base.skipLibraries;
            this.includeSynthetic = base.includeSynthetic;
            this.logEntry = base.logEntry;
            this.logExit = base.logExit;
            this.logFieldReads = base.logFieldReads;
            this.logFieldWrites = base.logFieldWrites;
            this.logArguments = base.logArguments;
            this.logReturnValues = base.logReturnValues;
            this.logLevel = base.logLevel;
            this.outputMode = base.outputMode;
            this.logFilePath = base.logFilePath;
            this.packageName = base.packageName;
        }

        public Builder includeConstructors(boolean value) {
            this.includeConstructors = value;
            return this;
        }

        public Builder includeStaticInitializers(boolean value) {
            this.includeStaticInitializers = value;
            return this;
        }

        public Builder skipLibraries(boolean value) {
            this.skipLibraries = value;
            return this;
        }

        public Builder includeSynthetic(boolean value) {
            this.includeSynthetic = value;
            return this;
        }

        public Builder logEntry(boolean value) {
            this.logEntry = value;
            return this;
        }

        public Builder logExit(boolean value) {
            this.logExit = value;
            return this;
        }

        public Builder logFieldReads(boolean value) {
            this.logFieldReads = value;
            return this;
        }

        public Builder logFieldWrites(boolean value) {
            this.logFieldWrites = value;
            return this;
        }

        public Builder logArguments(boolean value) {
            this.logArguments = value;
            return this;
        }

        public Builder logReturnValues(boolean value) {
            this.logReturnValues = value;
            return this;
        }

        public Builder logLevel(String value) {
            this.logLevel = value;
            return this;
        }

        public Builder outputMode(String value) {
            this.outputMode = value;
            return this;
        }

        public Builder logFilePath(String value) {
            this.logFilePath = value;
            return this;
        }

        public Builder packageName(String value) {
            this.packageName = value;
            return this;
        }

        public ApkLogInjectOptions build() {
            return new ApkLogInjectOptions(includeConstructors, includeStaticInitializers, skipLibraries, includeSynthetic, logEntry, logExit, logFieldReads, logFieldWrites, logArguments, logReturnValues, logLevel, outputMode, logFilePath, packageName);
        }
    }
}
