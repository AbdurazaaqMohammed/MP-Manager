package io.github.abdu.ui.system.shell;



public class CommandEntry {
    public final String title;
    public final String summary;
    public final String example;
    public CommandEntry(String title, String summary) {
        this(title, summary, null);
    }
    public CommandEntry(String title, String summary, String example) {
        this.title = title;
        this.summary = summary;
        this.example = example;
    }
}
