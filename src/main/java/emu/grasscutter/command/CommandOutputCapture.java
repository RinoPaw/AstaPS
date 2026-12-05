package emu.grasscutter.command;

import emu.grasscutter.Grasscutter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Function;

/** Collects feedback for one command until its actual completion, including executor-backed work. */
public final class CommandOutputCapture {
    private CommandOutputCapture() {}

    public record CapturedResult(CommandResult result, List<String> output) {}

    public static CompletionStage<CapturedResult> capture(
            Function<Consumer<String>, CompletionStage<CommandResult>> command) {
        var output = Collections.synchronizedList(new ArrayList<String>());
        return command.apply(message -> {
                    String plain = CommandOutput.stripAnsi(message);
                    Grasscutter.getLogger().info(plain);
                    output.add(plain);
                })
                .thenApply(result -> new CapturedResult(result, new ArrayList<>(output)));
    }
}
