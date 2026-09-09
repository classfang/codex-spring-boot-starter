package cn.junki.codex;

/** Receives Codex events while a task is running. */
@FunctionalInterface
public interface CodexEventListener {
    /** Handles the next event emitted by the CLI. @param event next typed event */
    void onEvent(CodexEvent event);
}
