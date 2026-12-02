package emu.grasscutter.command.commands;

import static emu.grasscutter.utils.lang.Language.translate;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.command.Command;
import emu.grasscutter.command.CommandHandler;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.game.player.Player;
import java.util.concurrent.Callable;
import picocli.CommandLine;

@Command(
        label = "stop",
        aliases = {"shutdown"},
        permission = "server.stop",
        targetRequirement = Command.TargetRequirement.NONE,
        inlineTarget = false,
        dispatchCompatible = true)
public final class StopCommand implements CommandHandler {
    static final int NORMAL_EXIT_CODE = 0;

    @Override
    public CommandLine createCommandLine(Player sender, Player targetPlayer) {
        return new CommandLine(new Args(sender));
    }

    @CommandLine.Command(name = "stop")
    private static final class Args implements Callable<Integer> {
        private final Player sender;

        private Args(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            CommandOutput.sendMessage(null, translate("commands.stop.success"));
            var gameServer = Grasscutter.getGameServer();
            if (gameServer != null) {
                for (Player player : gameServer.getPlayers().values()) {
                    CommandOutput.sendMessage(player, translate(player, "commands.stop.success"));
                }
            }
            // In game this runs on the logic thread. System.exit blocks until the shutdown hook
            // finishes, and the hook saves every player on that same thread, so exit from another
            // one.
            new Thread(() -> System.exit(NORMAL_EXIT_CODE), "server-stop").start();
            return 0;
        }
    }
}
