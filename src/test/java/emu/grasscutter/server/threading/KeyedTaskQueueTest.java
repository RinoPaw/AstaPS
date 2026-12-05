package emu.grasscutter.server.threading;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

final class KeyedTaskQueueTest {
    @Test
    void keepsSameKeyInOrderAndLetsAnotherKeyAdvance() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var queue = new KeyedTaskQueue<Integer>(pool);
            var release = new CountDownLatch(1);
            var running = new CompletableFuture<Void>();
            var completed = new CopyOnWriteArrayList<Integer>();
            var first = queue.submit(1, () -> {
                assertTrue(queue.isCurrent(1));
                running.complete(null);
                try {
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
                completed.add(1);
            });
            try {
                running.get(5, TimeUnit.SECONDS);
                var second = queue.submit(1, () -> completed.add(2));
                queue.submit(2, () -> completed.add(3)).get(5, TimeUnit.SECONDS);
                assertFalse(second.isDone());
                release.countDown();
                first.get(5, TimeUnit.SECONDS);
                second.get(5, TimeUnit.SECONDS);
                assertEquals(List.of(3, 1, 2), completed);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void aFailedTaskDoesNotBlockTheNextTask() throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            var queue = new KeyedTaskQueue<Integer>(pool);
            var failure = queue.submit(1, () -> {
                throw new IllegalStateException("test failure");
            });
            assertEquals(42, queue.submit(1, () -> 42).get(5, TimeUnit.SECONDS));
            assertTrue(failure.isCompletedExceptionally());
        }
    }
}
