package emu.grasscutter.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.Grasscutter.ServerRunMode;
import emu.grasscutter.command.commands.AccountCommand;
import emu.grasscutter.command.commands.AchievementCommand;
import emu.grasscutter.command.commands.AnnounceCommand;
import emu.grasscutter.command.commands.AvatarCommand;
import emu.grasscutter.command.commands.BarrierCommand;
import emu.grasscutter.command.commands.BattlePassCommand;
import emu.grasscutter.command.commands.ClearCommand;
import emu.grasscutter.command.commands.DPSCommand;
import emu.grasscutter.command.commands.DailyTaskCommand;
import emu.grasscutter.command.commands.EnterDungeonCommand;
import emu.grasscutter.command.commands.EntityCommand;
import emu.grasscutter.command.commands.GiveCommand;
import emu.grasscutter.command.commands.GroupCommand;
import emu.grasscutter.command.commands.KillCommand;
import emu.grasscutter.command.commands.MailCommand;
import emu.grasscutter.command.commands.NameCardCommand;
import emu.grasscutter.command.commands.NpcCommand;
import emu.grasscutter.command.commands.OpenStateCommand;
import emu.grasscutter.command.commands.PermissionCommand;
import emu.grasscutter.command.commands.PlayerCommand;
import emu.grasscutter.command.commands.PositionCommand;
import emu.grasscutter.command.commands.ProtoCommand;
import emu.grasscutter.command.commands.QuestCommand;
import emu.grasscutter.command.commands.ResetShopLimitCommand;
import emu.grasscutter.command.commands.RestoreCommand;
import emu.grasscutter.command.commands.SayCommand;
import emu.grasscutter.command.commands.SendMailCommand;
import emu.grasscutter.command.commands.SetPropCommand;
import emu.grasscutter.command.commands.SetSceneTagCommand;
import emu.grasscutter.command.commands.SgvCommand;
import emu.grasscutter.command.commands.SoundCommand;
import emu.grasscutter.command.commands.SpawnCommand;
import emu.grasscutter.command.commands.StatueCommand;
import emu.grasscutter.command.commands.SupportCommand;
import emu.grasscutter.command.commands.TeamCommand;
import emu.grasscutter.command.commands.TeapotCommand;
import emu.grasscutter.command.commands.TeleportCommand;
import emu.grasscutter.command.commands.TrackMatCommand;
import emu.grasscutter.command.commands.TpsCommand;
import emu.grasscutter.command.commands.TrialAvatarActivityCommand;
import emu.grasscutter.command.commands.UnbanCommand;
import emu.grasscutter.command.commands.UnlockAllCommand;
import emu.grasscutter.command.commands.WaypointsCommand;
import emu.grasscutter.command.commands.WeatherCommand;
import emu.grasscutter.command.commands.WindyCommand;
import emu.grasscutter.command.commands.seCommand;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameMainQuest;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestManager;
import emu.grasscutter.game.quest.enums.QuestState;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import org.jline.shell.Shell;
import org.jline.terminal.Terminal;
import org.jline.terminal.impl.DumbTerminal;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

/** Business failures must drive real JLine 4 {@code &&} / {@code ||} decisions. */
final class CommandFailureStatusTest {
    @Command(
            label = "probe",
            targetRequirement = Command.TargetRequirement.NONE,
            dispatchCompatible = true)
    private static final class ProbeCommand implements CommandHandler {
        private final AtomicInteger executions;

        private ProbeCommand(AtomicInteger executions) {
            this.executions = executions;
        }

        @Override
        public CommandLine createCommandLine(Player sender, Player targetPlayer) {
            return new CommandLine(new Probe(executions));
        }

        @CommandLine.Command(name = "probe")
        private static final class Probe implements Callable<Integer> {
            private final AtomicInteger executions;

            private Probe(AtomicInteger executions) {
                this.executions = executions;
            }

            @Override
            public Integer call() {
                executions.incrementAndGet();
                CommandOutput.sendMessage(null, "probe ran");
                return 0;
            }
        }
    }

    @Test
    void convertedFailuresAndSuccessesDriveRealShellChains() throws Exception {
        var original = Grasscutter.getPermissionHandler();
        Grasscutter.setPermissionHandler(new DefaultPermissionHandler());
        try {
            var executions = new AtomicInteger();
            var commands = new CommandMap(false, ServerRunMode.GAME_ONLY);
            commands.registerCommand("proto", new ProtoCommand());
            commands.registerCommand("barrier", new BarrierCommand());
            commands.registerCommand("announce", new AnnounceCommand());
            commands.registerCommand("unban", new UnbanCommand());
            commands.registerCommand("sendMail", new SendMailCommand());
            commands.registerCommand("probe", new ProbeCommand(executions));
            var out = new ByteArrayOutputStream();

            try (var terminal = new DumbTerminal("shell-test", Terminal.TYPE_DUMB,
                            new ByteArrayInputStream(new byte[0]), out, StandardCharsets.UTF_8);
                    var shell = ServerShellFactory.create(commands, terminal)) {
                shell.dispatcher().initialize(null);
                assertChain(shell, out, executions, "proto mode bogus",
                        "Unknown packet logging mode", 0, 1);
                assertChain(shell, out, executions, "barrier on",
                        "Barrier control requires an online player.", 0, 1);
                assertChain(shell, out, executions, "announce template 0",
                        "Announcement ID must be positive.", 0, 1);
                assertChain(shell, out, executions, "proto",
                        "Changes apply immediately and are not saved to config.json.", 1, 0);
                assertChain(shell, out, executions, "unban bogus",
                        "Invalid ban target: bogus", 0, 1);
                assertChain(shell, out, executions, "sendMail",
                        "Invalid arguments.", 0, 1);
                shell.dispatcher().cleanUp();
            }
        } finally {
            Grasscutter.setPermissionHandler(original);
        }
    }

    @Test
    void questFinishReportsARejectedStateTransition() {
        var data = new Gson().fromJson(
                """
                {"subId":999001,"mainId":999,"finishCond":[],"failCond":[],
                 "finishExec":[{"type":"QUEST_EXEC_UPDATE_PARENT_QUEST_REWARD_INDEX","param":["bad"]}]}
                """, QuestData.class);
        var target = new Player() {
            private final QuestManager commands = new QuestManager(this) {
                @Override
                public GameQuest getQuestById(int questId) {
                    return questId == 999001 ? quest : null;
                }
            };
            private final GameQuest quest = new GameQuest(new GameMainQuest() {
                @Override
                public Player getOwner() {
                    return targetPlayer();
                }
            }, data);

            private Player targetPlayer() {
                return this;
            }

            @Override
            public QuestManager getQuestManager() {
                return commands;
            }
        };
        target.quest.setState(QuestState.QUEST_STATE_UNFINISHED);

        var messages = new ArrayList<String>();
        assertEquals(1, CommandOutput.withConsoleOutput(messages::add,
                () -> new QuestCommand().createCommandLine(null, target).execute("finish", "999001")));
        assertEquals(QuestState.QUEST_STATE_UNFINISHED, target.quest.getState());
        assertTrue(messages.stream().anyMatch(line -> line.contains("did not transition to finished")));
    }

    @Test
    void convertedBodiesExposeExplicitZeroAndOne() {
        assertTrue(commandObject(new ProtoCommand(), "mode") instanceof Callable<?>);
        assertTrue(commandObject(new AchievementCommand(), "grant") instanceof Callable<?>);
        assertTrue(commandObject(new AchievementCommand(), "revoke") instanceof Callable<?>);
        assertTrue(commandObject(new AchievementCommand(), "progress") instanceof Callable<?>);
        assertTrue(commandObject(new BarrierCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new BattlePassCommand(), "buy") instanceof Callable<?>);
        assertTrue(commandObject(new BattlePassCommand(), "paid") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "load") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "reset") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "city") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "finish") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "support") instanceof Callable<?>);
        assertTrue(commandObject(new DailyTaskCommand(), "bonus") instanceof Callable<?>);
        assertTrue(commandObject(new DPSCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new DPSCommand(), "start") instanceof Callable<?>);
        assertTrue(commandObject(new DPSCommand(), "stop") instanceof Callable<?>);
        assertTrue(commandObject(new AnnounceCommand(), "template") instanceof Callable<?>);
        assertTrue(commandObject(new ClearCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new EnterDungeonCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new EntityCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new GroupCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new GroupCommand(), "refresh") instanceof Callable<?>);
        assertTrue(commandObject(new KillCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new KillCommand(), "all") instanceof Callable<?>);
        assertTrue(commandObject(new NameCardCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new NpcCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new OpenStateCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new OpenStateCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new PermissionCommand(), "add") instanceof Callable<?>);
        assertTrue(commandObject(new PermissionCommand(), "remove") instanceof Callable<?>);
        assertTrue(commandObject(new PermissionCommand(), "clear") instanceof Callable<?>);
        assertTrue(commandObject(new PermissionCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new PlayerCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new PlayerCommand(), "info") instanceof Callable<?>);
        assertTrue(commandObject(new PlayerCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new PositionCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new ResetShopLimitCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SetPropCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SgvCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SoundCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SpawnCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SupportCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TrackMatCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new WaypointsCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new WeatherCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new seCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new AvatarCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new AvatarCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new AvatarCommand(), "max") instanceof Callable<?>);
        assertTrue(commandObject(new TeamCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TeamCommand(), "add") instanceof Callable<?>);
        assertTrue(commandObject(new TeamCommand(), "switch") instanceof Callable<?>);
        assertTrue(commandObject(new TeapotCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TeapotCommand(), "setlevel") instanceof Callable<?>);
        assertTrue(commandObject(new TeapotCommand(), "unlockmodule") instanceof Callable<?>);
        assertTrue(commandObject(new TeapotCommand(), "lockmodule") instanceof Callable<?>);
        assertTrue(commandObject(new TeapotCommand(), "giveallfurniture") instanceof Callable<?>);
        assertTrue(commandObject(new RestoreCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new RestoreCommand(), "hp") instanceof Callable<?>);
        assertTrue(commandObject(new RestoreCommand(), "energy") instanceof Callable<?>);
        assertTrue(commandObject(new RestoreCommand(), "all") instanceof Callable<?>);
        assertTrue(commandObject(new TeleportCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TeleportCommand(), "pos") instanceof Callable<?>);
        assertTrue(commandObject(new TeleportCommand(), "scene") instanceof Callable<?>);
        assertTrue(commandObject(new TeleportCommand(), "all") instanceof Callable<?>);
        assertTrue(commandObject(new TrialAvatarActivityCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TrialAvatarActivityCommand(), "change") instanceof Callable<?>);
        assertTrue(commandObject(new TrialAvatarActivityCommand(), "toggledungeon") instanceof Callable<?>);
        assertTrue(commandObject(new TrialAvatarActivityCommand(), "togglereward") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "fps") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "speed") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "hide-ui") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "no-fog") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "remove-censorship") instanceof Callable<?>);
        assertTrue(commandObject(new WindyCommand(), "uid") instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), "add") instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), "remove") instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), "unlock") instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), "reset") instanceof Callable<?>);
        assertTrue(commandObject(new SetSceneTagCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "lock") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "unlock") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "status") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "level") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "city") instanceof Callable<?>);
        assertTrue(commandObject(new StatueCommand(), "reset") instanceof Callable<?>);
        assertTrue(commandObject(new UnlockAllCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new UnlockAllCommand(), "all") instanceof Callable<?>);
        assertTrue(commandObject(new UnlockAllCommand(), "map") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "forcefinish") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "add") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "finish") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "running") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "talking") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "dungeons") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "debug") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "triggers") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "grouptriggers") instanceof Callable<?>);
        assertTrue(commandObject(new QuestCommand(), "list") instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), "give") instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), "accessory") instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), "wear") instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), "refill") instanceof Callable<?>);
        assertTrue(commandObject(new TpsCommand(), "ammo") instanceof Callable<?>);
        assertTrue(commandObject(new GiveCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new SendMailCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new MailCommand(), null) instanceof Callable<?>);
        assertTrue(commandObject(new MailCommand(), "send") instanceof Callable<?>);
        assertTrue(commandObject(new MailCommand(), "system") instanceof Callable<?>);
        CommandLine mailSystem = new MailCommand().createCommandLine(null, null).getSubcommands().get("system");
        assertTrue(mailSystem.getSubcommands().get("send").getCommandSpec().userObject() instanceof Callable<?>);
        assertTrue(mailSystem.getSubcommands().get("update").getCommandSpec().userObject() instanceof Callable<?>);
        assertTrue(mailSystem.getSubcommands().get("retitle").getCommandSpec().userObject() instanceof Callable<?>);
        assertTrue(mailSystem.getSubcommands().get("delete").getCommandSpec().userObject() instanceof Callable<?>);
        assertTrue(mailSystem.getSubcommands().get("clear").getCommandSpec().userObject() instanceof Callable<?>);

        assertEquals(1, new ProtoCommand().createCommandLine(null, null).execute("mode", "bogus"));
        assertEquals(0, new ProtoCommand().createCommandLine(null, null).execute());
        assertEquals(1, new BarrierCommand().createCommandLine(null, null).execute("on"));
        assertEquals(1, new AnnounceCommand().createCommandLine(null, null).execute("template", "0"));
        assertEquals(1, new AccountCommand().createCommandLine(null, null).execute("create", "sample", "@123", "@456"));
        assertEquals(1, new SayCommand().createCommandLine(null, null).execute(" "));
        assertEquals(1, new UnbanCommand().createCommandLine(null, null).execute("bogus"));
        assertEquals(1, new ClearCommand().createCommandLine(null, null).execute("materials", "--level", "-1"));
        assertEquals(1, new EnterDungeonCommand().createCommandLine(null, null).execute("1001"));
        assertEquals(1, new EntityCommand().createCommandLine(null, null).execute("101"));
        assertEquals(1, new GroupCommand().createCommandLine(null, null).execute());
        assertEquals(1, new NameCardCommand().createCommandLine(null, null).execute("-1"));
        assertEquals(1, new PlayerCommand().createCommandLine(null, null).execute());
        assertEquals(1, new SoundCommand().createCommandLine(null, null).execute());
        assertEquals(1, new SoundCommand().createCommandLine(null, null).execute("list", "--page", "0"));
        assertEquals(1, new TrackMatCommand().createCommandLine(null, null).execute("not-a-real-material-name-xyz"));
        assertEquals(1, new SupportCommand().createCommandLine(null, null).execute("bogus"));
        assertEquals(1, new SupportCommand().createCommandLine(null, null).execute("pierro", "maybe"));
        assertEquals(1, new AvatarCommand().createCommandLine(null, null).execute());
        assertEquals(1, new AvatarCommand().createCommandLine(null, null).execute("list"));
        assertEquals(1, new AvatarCommand().createCommandLine(null, null).execute("constellation", "set", "7"));
        assertEquals(1, new AvatarCommand().createCommandLine(null, null).execute("talent", "set", "10001", "10"));
        assertEquals(1, new TeamCommand().createCommandLine(null, null).execute());
        assertEquals(1, new TeamCommand().createCommandLine(null, null).execute("add", "10000002"));
        assertEquals(1, new TeamCommand().createCommandLine(null, null).execute("switch", "99"));
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute());
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute("list"));
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute("load"));
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute("reset"));
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute("bonus"));
        assertEquals(1, new DailyTaskCommand().createCommandLine(null, null).execute("finish", "1"));
        assertEquals(1, new DPSCommand().createCommandLine(null, null).execute());
        assertEquals(1, new DPSCommand().createCommandLine(null, null).execute("start", "0"));
        assertEquals(1, new DPSCommand().createCommandLine(null, null).execute("stop"));
        assertEquals(1, new KillCommand().createCommandLine(null, null).execute());
        assertEquals(1, new KillCommand().createCommandLine(null, null).execute("all"));
        assertEquals(1, new TeapotCommand().createCommandLine(null, null).execute());
        assertEquals(1, new TeapotCommand().createCommandLine(null, null).execute("setlevel", "0"));
        assertEquals(1, new TeapotCommand().createCommandLine(null, null).execute("unlockmodule", "0"));
        assertEquals(1, new TeapotCommand().createCommandLine(null, null).execute("lockmodule", "0"));
        assertEquals(1, new TeapotCommand().createCommandLine(null, null).execute("giveallfurniture", "0"));
        assertEquals(1, new RestoreCommand().createCommandLine(null, null).execute());
        assertEquals(1, new RestoreCommand().createCommandLine(null, null).execute("hp"));
        assertEquals(1, new RestoreCommand().createCommandLine(null, null).execute("energy"));
        assertEquals(1, new RestoreCommand().createCommandLine(null, null).execute("all"));
        assertEquals(1, new TeleportCommand().createCommandLine(null, null).execute());
        assertEquals(1, new TeleportCommand().createCommandLine(null, null).execute("0", "bogus"));
        assertEquals(1, new TeleportCommand().createCommandLine(null, null).execute("pos", "a", "1", "2"));
        assertEquals(1, new TeleportCommand().createCommandLine(null, null).execute("scene", "999999"));
        assertEquals(1, new TeleportCommand().createCommandLine(null, null).execute("all"));
        assertEquals(1, new TrialAvatarActivityCommand().createCommandLine(null, null).execute());
        assertEquals(1, new TrialAvatarActivityCommand().createCommandLine(null, null).execute("change", "1"));
        assertEquals(1, new TrialAvatarActivityCommand().createCommandLine(null, null).execute("toggledungeon", "all"));
        assertEquals(1, new TrialAvatarActivityCommand().createCommandLine(null, null).execute("togglereward", "all"));
        assertEquals(1, new WindyCommand().createCommandLine(null, null).execute());
        assertEquals(1, new WindyCommand().createCommandLine(null, null).execute("speed", "bogus"));
        assertEquals(1, new WindyCommand().createCommandLine(null, null).execute("missing-script.luac"));
        assertEquals(1, new SetSceneTagCommand().createCommandLine(null, null).execute());
        assertEquals(1, new SetSceneTagCommand().createCommandLine(null, null).execute("add", "99999999"));
        assertEquals(1, new SetSceneTagCommand().createCommandLine(null, null).execute("remove", "99999999"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute());
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("level", "0", "1"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("level", "1", "0"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("reset", "0"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("city"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("city", "1"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("lock", "1"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("unlock", "1"));
        assertEquals(1, new StatueCommand().createCommandLine(null, null).execute("status", "1"));
        assertEquals(1, new UnlockAllCommand().createCommandLine(null, null).execute());
        assertEquals(1, new QuestCommand().createCommandLine(null, null).execute());
        assertEquals(1, new QuestCommand().createCommandLine(null, null).execute("add", "bogus"));
        assertEquals(1, new QuestCommand().createCommandLine(null, null).execute("list", "--page", "0"));
        assertEquals(1, new TpsCommand().createCommandLine(null, null).execute());
        assertEquals(1, new TpsCommand().createCommandLine(null, null).execute("give", "bogus"));
        assertEquals(1, new TpsCommand().createCommandLine(null, null).execute("ammo", "bogus"));
        assertEquals(1, new TpsCommand().createCommandLine(null, null).execute("ammo", "current", "bogus"));
        assertEquals(1, new GiveCommand().createCommandLine(null, null).execute());
        assertEquals(1, new GiveCommand().createCommandLine(null, null).execute("1002", "0"));
        assertEquals(1, new GiveCommand().createCommandLine(null, null).execute("1002", "--constellation", "7"));
        assertEquals(1, new GiveCommand().createCommandLine(null, null).execute("not-a-real-item-name-xyz"));
        assertEquals(1, new SendMailCommand().createCommandLine(null, null).execute());
        assertEquals(1, new SendMailCommand().createCommandLine(null, null).execute("not-a-uid"));
        assertEquals(0, new SendMailCommand().createCommandLine(null, null).execute("help"));
        assertEquals(1, new MailCommand().createCommandLine(null, null).execute());
        assertEquals(1, new MailCommand().createCommandLine(null, null).execute("system"));
        // Root/usage-only invocations report failure so a trailing && does not run.
        assertEquals(1, new AchievementCommand().createCommandLine(null, null).execute());
        assertEquals(1, new BattlePassCommand().createCommandLine(null, null).execute());
        assertEquals(1, new PermissionCommand().createCommandLine(null, null).execute());
        // Missing player, unavailable resource, and page guards are genuine failures.
        assertEquals(1, new BattlePassCommand().createCommandLine(null, null).execute("buy", "5"));
        assertEquals(1, new BattlePassCommand().createCommandLine(null, null).execute("paid"));
        assertEquals(1, new OpenStateCommand().createCommandLine(null, null).execute());
        assertEquals(1, new OpenStateCommand().createCommandLine(null, null).execute("7100"));
        assertEquals(1, new OpenStateCommand().createCommandLine(null, null).execute("list", "--page", "0"));
    }

    @Test
    void sendMailBuilderPropagatesStepFailuresAndSuccesses() {
        var command = new SendMailCommand();
        assertEquals(0, command.createCommandLine(null, null).execute("all"));
        try {
            assertEquals(1, command.createCommandLine(null, null).execute("finish"));
            assertEquals(0, command.createCommandLine(null, null).execute("Test title"));
            assertEquals(0, command.createCommandLine(null, null).execute("Test body"));
            assertEquals(0, command.createCommandLine(null, null).execute("Test sender"));
            assertEquals(1, command.createCommandLine(null, null).execute("not-an-item-id"));
            assertEquals(0, command.createCommandLine(null, null).execute("help"));
        } finally {
            assertEquals(0, command.createCommandLine(null, null).execute("stop"));
        }
    }

    private static Object commandObject(CommandHandler handler, String subcommand) {
        var commandLine = handler.createCommandLine(null, null);
        var child = subcommand == null ? commandLine : commandLine.getSubcommands().get(subcommand);
        return child.getCommandSpec().userObject();
    }

    private static void assertChain(
            Shell shell,
            ByteArrayOutputStream out,
            AtomicInteger executions,
            String command,
            String expectedText,
            int expectedAfterAnd,
            int expectedAfterOr)
            throws Exception {
        out.reset();
        executions.set(0);
        shell.dispatcher().execute(command + " && probe");
        String andOutput = out.toString(StandardCharsets.UTF_8);
        assertTrue(andOutput.contains(expectedText), command + " && probe: " + andOutput);
        assertEquals(
                expectedAfterAnd,
                executions.get(),
                command + " && probe: execution count, output " + andOutput);

        out.reset();
        executions.set(0);
        shell.dispatcher().execute(command + " || probe");
        String orOutput = out.toString(StandardCharsets.UTF_8);
        assertTrue(orOutput.contains(expectedText), command + " || probe: " + orOutput);
        assertEquals(
                expectedAfterOr,
                executions.get(),
                command + " || probe: execution count, output " + orOutput);
    }
}
