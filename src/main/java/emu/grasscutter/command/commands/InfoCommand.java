package emu.grasscutter.command.commands;

import emu.grasscutter.BuildConfig;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.command.Command;
import emu.grasscutter.command.CommandHandler;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.tools.Tools;
import java.util.concurrent.Callable;
import picocli.CommandLine;

@Command(
        label = "info",
        targetRequirement = Command.TargetRequirement.NONE,
        inlineTarget = false,
        dispatchCompatible = true)
public final class InfoCommand implements CommandHandler {
    @Override
    public CommandLine createCommandLine(Player sender, Player targetPlayer) {
        return new CommandLine(new Args(sender));
    }

    @CommandLine.Command(name = "info")
    private static final class Args implements Callable<Integer> {
        private final Player sender;

        private Args(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            var build = "%s (%s)".formatted(BuildConfig.VERSION, BuildConfig.GIT_HASH);
            var gameServer = Grasscutter.getGameServer();
            if (gameServer == null) {
                CommandOutput.sendMessage(sender,
                        "Server Information\nRevision: %s\nMode: %s\nOperating System: %s"
                                .formatted(build, Grasscutter.getRunMode(), System.getProperty("os.name")));
                return 0;
            }

            var playerCount = gameServer.getPlayers().size();
            var resourceInfo = Tools.resourcesInfo();

            var config = Grasscutter.getConfig();
            var gameOptions = config.server.game;
            var questingEnabled = gameOptions.gameOptions.questing.enabled;
            var scriptsEnabled = gameOptions.enableScriptInBigWorld;
            var fastRequire = config.server.fastRequire;

            if (sender == null
                    || sender.getAccount().hasPermission("grasscutter.command.troubleshoot")
                    || playerCount == 1) {
                CommandOutput.sendMessage(
                        sender,
                        """
                        Server Information
                        Revision: %s
                        Player Count: %d
                        Questing Enabled: %s
                        Scripts Enabled: %s
                        Using Fast Require: %s
                        Operating System: %s
                        Resource Information: %s"""
                                .formatted(
                                        build,
                                        playerCount,
                                        questingEnabled,
                                        scriptsEnabled,
                                        fastRequire,
                                        System.getProperty("os.name"),
                                        resourceInfo));
            } else {
                CommandOutput.sendMessage(
                        sender,
                        "Server revision: " + build + "\nOnline players: " + playerCount);
            }
            return 0;
        }
    }
}
