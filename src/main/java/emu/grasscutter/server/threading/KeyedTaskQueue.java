package emu.grasscutter.server.threading;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Runs tasks in submission order for each key on a shared executor. */
public final class KeyedTaskQueue<K> {
    private record Task(Runnable run, CompletableFuture<?> result) {}

    private final Executor executor;
    private final Map<K, ArrayDeque<Task>> lanes = new HashMap<>();
    private final ThreadLocal<K> current = new ThreadLocal<>();

    public KeyedTaskQueue(Executor executor) {
        this.executor = executor;
    }

    public boolean isCurrent(K key) {
        return key.equals(current.get());
    }

    public CompletableFuture<Void> submit(K key, Runnable action) {
        return submit(key, () -> {
            action.run();
            return null;
        });
    }

    public <T> CompletableFuture<T> submit(K key, Supplier<T> action) {
        var result = new CompletableFuture<T>();
        var task = new Task(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        }, result);
        synchronized (lanes) {
            var lane = lanes.computeIfAbsent(key, ignored -> new ArrayDeque<>());
            lane.addLast(task);
            if (lane.size() == 1) schedule(key, lane);
        }
        return result;
    }

    /** Called with lanes locked so workers cannot race with lane retirement. */
    private void schedule(K key, ArrayDeque<Task> lane) {
        try {
            executor.execute(() -> runNext(key, lane));
        } catch (RuntimeException rejected) {
            lanes.remove(key);
            lane.forEach(task -> task.result().completeExceptionally(rejected));
        }
    }

    private void runNext(K key, ArrayDeque<Task> lane) {
        final Task task;
        synchronized (lanes) {
            task = lane.getFirst();
        }
        current.set(key);
        try {
            task.run().run();
        } finally {
            current.remove();
            synchronized (lanes) {
                lane.removeFirst();
                if (lane.isEmpty()) lanes.remove(key);
                else schedule(key, lane);
            }
        }
    }
}
