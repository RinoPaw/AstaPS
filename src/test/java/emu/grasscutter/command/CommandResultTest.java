package emu.grasscutter.command;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CommandResultTest {
    @Test
    void zeroIsTheOnlySuccessfulExitCode() {
        assertTrue(new CommandResult(0).succeeded());
        assertFalse(new CommandResult(1).succeeded());
        assertFalse(new CommandResult(2).succeeded());
        assertFalse(new CommandResult(7).succeeded());
        assertEquals(7, new CommandResult(7).exitCode());
    }

    @Test
    void captureWaitsForCompletionAndKeepsConcurrentRequestsSeparate() {
        var first = new CompletableFuture<CommandResult>();
        var second = new CompletableFuture<CommandResult>();
        var firstOutput = new AtomicReference<Consumer<String>>();
        var secondOutput = new AtomicReference<Consumer<String>>();
        var firstResponse = CommandOutputCapture.capture(output -> {
            firstOutput.set(output);
            output.accept("first dispatch");
            return first;
        }).toCompletableFuture();
        var secondResponse = CommandOutputCapture.capture(output -> {
            secondOutput.set(output);
            return second;
        }).toCompletableFuture();

        assertFalse(firstResponse.isDone());
        assertFalse(secondResponse.isDone());

        CompletableFuture.runAsync(() -> {
            secondOutput.get().accept("second output");
            second.complete(new CommandResult(0));
            firstOutput.get().accept("\u001b[31mfirst failure\u001b[0m");
            first.complete(new CommandResult(2));
        }).join();

        assertEquals(0, secondResponse.join().result().exitCode());
        assertEquals(List.of("second output"), secondResponse.join().output());
        assertEquals(2, firstResponse.join().result().exitCode());
        assertEquals(List.of("first dispatch", "first failure"), firstResponse.join().output());
    }

    @Test
    void exceptionalCompletionRemainsExceptional() {
        var command = new CompletableFuture<CommandResult>();
        var response = CommandOutputCapture.capture(output -> command).toCompletableFuture();
        assertFalse(response.isDone());
        var failure = new IllegalStateException("command failed");
        command.completeExceptionally(failure);
        assertSame(failure, assertThrows(CompletionException.class, response::join).getCause());
    }
}
