package cn.junki.codex;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/** Handle for an asynchronously executing Codex task. */
public final class CodexTask {
    private final String id = UUID.randomUUID().toString();
    private final CompletableFuture<CodexResponse> future;
    private final Runnable cancellation;
    private final AtomicBoolean cancellationRequested = new AtomicBoolean();

    /**
     * Creates a task handle backed by a future and cancellation action.
     * @param future future completed by the execution
     * @param cancellation action that terminates execution resources
     */
    public CodexTask(CompletableFuture<CodexResponse> future, Runnable cancellation) {
        this.future = Objects.requireNonNull(future);
        this.cancellation = Objects.requireNonNull(cancellation);
    }

    /** Returns the local task identifier. @return task identifier */
    public String id() { return id; }

    /** Returns the future completed by the Codex execution. @return response future */
    public CompletableFuture<CodexResponse> future() { return future; }

    /**
     * Requests cancellation and terminates the running CLI process, if any.
     * @return whether this call cancelled the task
     */
    public boolean cancel() {
        if (future.isDone() || !cancellationRequested.compareAndSet(false, true)) return false;
        boolean cancelled = future.cancel(true);
        if (cancelled) cancellation.run();
        return cancelled;
    }

    /** Returns whether cancellation has been requested. @return cancellation state */
    public boolean isCancellationRequested() { return cancellationRequested.get(); }
}
