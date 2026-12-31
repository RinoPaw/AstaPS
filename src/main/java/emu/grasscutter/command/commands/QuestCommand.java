package emu.grasscutter.command.commands;

import static emu.grasscutter.utils.lang.Language.translate;

import emu.grasscutter.GameConstants;
import emu.grasscutter.command.*;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.GameMainQuest;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestManager;
import emu.grasscutter.game.quest.enums.*;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.SceneDummyPoints;
import emu.grasscutter.server.event.player.PlayerTeleportEvent.TeleportType;
import emu.grasscutter.utils.Utils;
import emu.grasscutter.utils.lang.Language;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import picocli.CommandLine;
import picocli.CommandLine.Parameters;

@Command(
        label = "quest",
        aliases = {"q"},
        permission = "player.quest",
        permissionTargeted = "player.quest.others")
public final class QuestCommand implements CommandHandler {
    private record QuestId(int value) {}

    private record ForceFinishTarget(Integer questId) {
        private boolean all() {
            return questId == null;
        }
    }

    @Override
    public CommandLine createCommandLine(Player sender, Player targetPlayer) {
        var commandLine = new CommandLine(new Root(sender));
        commandLine.setExpandAtFiles(false);

        commandLine.addSubcommand("forcefinish", new ForceFinish(sender, targetPlayer));
        commandLine.addSubcommand("add", new Add(sender, targetPlayer));
        commandLine.addSubcommand("finish", new Finish(sender, targetPlayer));
        commandLine.addSubcommand("skip", new Skip(sender, targetPlayer));
        commandLine.addSubcommand("running", new Running(sender, targetPlayer));
        commandLine.addSubcommand("talking", new Talking(sender, targetPlayer));
        commandLine.addSubcommand("dungeons", new Dungeons(sender, targetPlayer));
        commandLine.addSubcommand("debug", new Debug(sender, targetPlayer));
        commandLine.addSubcommand("triggers", new Triggers(sender, targetPlayer));
        commandLine.addSubcommand("grouptriggers", new GroupTriggers(sender, targetPlayer));
        commandLine.addSubcommand("list", new ListQuests(sender, targetPlayer));
        CommandHandler.registerConverterTree(
                commandLine,
                QuestId.class,
                value -> {
                    try {
                        return new QuestId(Integer.parseInt(value));
                    } catch (NumberFormatException ignored) {
                        throw new CommandLine.TypeConversionException(
                                translate(sender, "commands.quest.invalid_id"));
                    }
                });
        CommandHandler.registerConverterTree(
                commandLine,
                ForceFinishTarget.class,
                value -> {
                    if ("all".equalsIgnoreCase(value)) return new ForceFinishTarget(null);
                    try {
                        return new ForceFinishTarget(Integer.parseInt(value));
                    } catch (NumberFormatException ignored) {
                        throw new CommandLine.TypeConversionException(
                                translate(sender, "commands.quest.invalid_id"));
                    }
                });

        return commandLine;
    }

    @picocli.CommandLine.Command(name = "quest")
    private final class Root implements Runnable {
        private final Player sender;

        private Root(Player sender) {
            this.sender = sender;
        }

        @Override
        public void run() {
            QuestCommand.this.sendUsageMessage(sender);
        }
    }

    private abstract class QuestIdCommand implements Runnable {
        protected final Player sender;
        protected final Player targetPlayer;

        @Parameters(index = "0", paramLabel = "<questId>")
        protected QuestId questId;

        private QuestIdCommand(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }
    }

    @picocli.CommandLine.Command(name = "forcefinish")
    private final class ForceFinish implements Runnable {
        private final Player sender;
        private final Player targetPlayer;

        @Parameters(index = "0", paramLabel = "<questId|all>")
        private ForceFinishTarget selection;

        private ForceFinish(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }

        @Override
        public void run() {
            var ids =
                    selection.all()
                            ? emu.grasscutter.game.quest.ForcedQuests.allMainQuests()
                            : List.of(selection.questId());
            int added = emu.grasscutter.game.quest.ForcedQuests.apply(targetPlayer, ids);
            CommandOutput.sendMessage(
                    sender,
                    "Force-finished "
                            + ids.size()
                            + " main quest(s), "
                            + added
                            + " newly."
                            + " This is saved and re-sent on every login.");
        }
    }

    @picocli.CommandLine.Command(name = "add")
    private final class Add extends QuestIdCommand {
        private Add(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            // Works with questing off too: the added quest line is shown and tracked on its own.
            var quest = targetPlayer.getQuestManager().addQuestByCommand(questId.value());
            if (quest != null) {
                CommandOutput.sendMessage(
                        sender, translate(sender, "commands.quest.added", questId.value()));
                return;
            }
            CommandOutput.sendMessage(sender, translate(sender, "commands.quest.not_found"));
        }
    }

    @picocli.CommandLine.Command(name = "finish")
    private final class Finish extends QuestIdCommand {
        private Finish(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            var quest = targetPlayer.getQuestManager().getQuestById(questId.value());
            if (quest == null) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.not_found"));
                return;
            }
            quest.finish();
            CommandOutput.sendMessage(
                    sender, translate(sender, "commands.quest.finished", questId.value()));
        }
    }

    private static final SceneDummyPoints SKIP_DUMMY_POINTS = new SceneDummyPoints();
    private static final float UNDERGROUND_Y_THRESHOLD = -50f;

    static final int MAX_SKIP_ALL_ROUNDS = 128;
    static final int SHORTHAND_STEP_LIMIT = 99;

    record SkipRequest(Integer questId, int maxRounds, boolean allSteps, String errorKey) {
        static SkipRequest ok(Integer questId, int maxRounds, boolean allSteps) {
            return new SkipRequest(questId, maxRounds, allSteps, null);
        }

        static SkipRequest error(String errorKey) {
            return new SkipRequest(null, 0, false, errorKey);
        }
    }

    static SkipRequest parseSkipRequest(
            String firstArg,
            String secondArg,
            Integer stepsOption,
            boolean skipAllOption,
            IntPredicate isKnownQuestId) {
        if (skipAllOption && stepsOption != null) {
            return SkipRequest.error("commands.quest.skip.invalid_steps");
        }
        if (stepsOption != null && stepsOption < 1) {
            return SkipRequest.error("commands.quest.skip.invalid_steps");
        }

        if (secondArg != null) {
            if (stepsOption != null || skipAllOption) {
                return SkipRequest.error("commands.quest.skip.invalid_steps");
            }
            int parsedQuestId;
            try {
                parsedQuestId = Integer.parseInt(firstArg);
            } catch (NumberFormatException ignored) {
                return SkipRequest.error("commands.quest.invalid_id");
            }
            if ("all".equalsIgnoreCase(secondArg)) {
                return SkipRequest.ok(parsedQuestId, MAX_SKIP_ALL_ROUNDS, true);
            }
            int steps;
            try {
                steps = Integer.parseInt(secondArg);
            } catch (NumberFormatException ignored) {
                return SkipRequest.error("commands.quest.skip.invalid_steps");
            }
            if (steps < 1) {
                return SkipRequest.error("commands.quest.skip.invalid_steps");
            }
            return SkipRequest.ok(parsedQuestId, steps, false);
        }

        if (firstArg == null) {
            if (skipAllOption) return SkipRequest.ok(null, MAX_SKIP_ALL_ROUNDS, true);
            return SkipRequest.ok(null, stepsOption != null ? stepsOption : 1, false);
        }

        if ("all".equalsIgnoreCase(firstArg)) {
            if (stepsOption != null) {
                return SkipRequest.error("commands.quest.skip.invalid_steps");
            }
            return SkipRequest.ok(null, MAX_SKIP_ALL_ROUNDS, true);
        }

        int value;
        try {
            value = Integer.parseInt(firstArg);
        } catch (NumberFormatException ignored) {
            return SkipRequest.error("commands.quest.invalid_id");
        }

        if (stepsOption == null && !skipAllOption) {
            if (value < 1) {
                return SkipRequest.error("commands.quest.skip.invalid_steps");
            }
            if (value <= SHORTHAND_STEP_LIMIT && !isKnownQuestId.test(value)) {
                return SkipRequest.ok(null, value, false);
            }
            return SkipRequest.ok(value, 1, false);
        }

        if (skipAllOption) {
            return SkipRequest.ok(value, MAX_SKIP_ALL_ROUNDS, true);
        }
        return SkipRequest.ok(value, stepsOption, false);
    }

    /**
     * Finishes one or more steps of a quest line so it advances through normal finish execs,
     * rewards and follow-up triggers while coalescing intermediate {@code UNFINISHED} packets so
     * the client does not auto-play intermediate dialogues or cutscenes.
     */
    @picocli.CommandLine.Command(name = "skip")
    private final class Skip implements Runnable {
        private final Player sender;
        private final Player targetPlayer;

        @picocli.CommandLine.Option(
                names = {"-n", "--steps"},
                paramLabel = "<steps>",
                description = "Number of quest steps to skip")
        private Integer stepsOption;

        @picocli.CommandLine.Option(
                names = {"-a", "--all"},
                description = "Skip all remaining steps of the main quest")
        private boolean skipAllOption;

        @picocli.CommandLine.Option(
                names = {"--tp"},
                description = "Teleport to the next step's safe location after skipping")
        private boolean teleportToNextOption;

        @picocli.CommandLine.Option(
                names = {"--no-refresh"},
                description = "Do not reload the scene after skipping")
        private boolean noRefreshOption;

        @Parameters(
                index = "0",
                arity = "0..1",
                paramLabel = "<questId|steps|all>")
        private String firstArg;

        @Parameters(
                index = "1",
                arity = "0..1",
                paramLabel = "<steps|all>")
        private String secondArg;

        private Skip(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }

        @Override
        public void run() {
            // Real dungeon entry is asynchronous. Never wait for a client handshake on Netty.
            Thread.startVirtualThread(() -> {
                try { runSkip(); }
                catch (RuntimeException unexpected) {
                    emu.grasscutter.Grasscutter.getLogger().error("Quest skip failed for uid {}", targetPlayer.getUid(), unexpected);
                    CommandOutput.sendMessage(sender, translate(sender, "commands.quest.skip.execution_failed"));
                }
            });
        }

        private void runSkip() {
            var questManager = targetPlayer.getQuestManager();
            var request =
                    parseSkipRequest(
                            firstArg,
                            secondArg,
                            stepsOption,
                            skipAllOption,
                            id ->
                                    questManager.getMainQuestById(id) != null
                                            || questManager.getQuestById(id) != null
                                            || GameData.getMainQuestDataMap().get(id) != null
                                            || GameData.getQuestDataMap().get(id) != null);
            if (request.errorKey() != null) {
                CommandOutput.sendMessage(sender, translate(sender, request.errorKey()));
                return;
            }

            var language = questLanguage(sender, targetPlayer);
            GameMainQuest targetMain;
            GameQuest explicitSubQuest = null;

            if (request.questId() == null) {
                var candidates = skippableMainQuests(questManager.getActiveMainQuests());
                if (candidates.isEmpty()) {
                    CommandOutput.sendMessage(sender, translate(sender, "commands.quest.skip.none"));
                    return;
                }
                if (candidates.size() > 1) {
                    var lines =
                            candidates.stream()
                                    .map(main ->
                                            main.getParentQuestId()
                                                    + ": "
                                                    + mainQuestTitle(
                                                            main.getParentQuestId(), language))
                                    .collect(Collectors.joining("\n"));
                    CommandOutput.sendMessage(
                            sender, translate(sender, "commands.quest.skip.ambiguous", lines));
                    return;
                }
                targetMain = candidates.get(0);
            } else {
                int requestedId = request.questId();
                var main = questManager.getMainQuestById(requestedId);
                if (main != null) {
                    targetMain = main;
                } else {
                    var quest = questManager.getQuestById(requestedId);
                    if (quest == null) {
                        CommandOutput.sendMessage(
                                sender, translate(sender, "commands.quest.not_found"));
                        return;
                    }
                    if (!isInProgress(quest)) {
                        CommandOutput.sendMessage(
                                sender,
                                translate(
                                        sender,
                                        "commands.quest.skip.not_running",
                                        formatQuestLabel(
                                                quest.getSubQuestId(),
                                                subQuestTitle(quest, language))));
                        return;
                    }
                    targetMain = quest.getMainQuest();
                    explicitSubQuest = quest;
                }
            }

            if (explicitSubQuest == null && !canAdvanceMainQuest(targetMain, questManager)) {
                CommandOutput.sendMessage(
                        sender,
                        translate(
                                sender,
                                "commands.quest.skip.not_running",
                                formatQuestLabel(
                                        targetMain.getParentQuestId(),
                                        mainQuestTitle(targetMain.getParentQuestId(), language))));
                return;
            }

            var completed = new ArrayList<GameQuest>();
            var initialSubQuest = explicitSubQuest;
            boolean acquired;
            try {
                acquired = questManager.runWithDeferredQuestUpdates(
                    () -> {
                        int roundsDone = 0;
                        if (initialSubQuest != null) {
                            finishAndRecord(List.of(initialSubQuest), questManager, completed);
                            roundsDone++;
                            questManager.flushPendingEvents();
                            unblockHiddenBridges(targetMain, questManager, completed);
                        }

                        while (roundsDone < request.maxRounds() && !targetMain.isFinished()) {
                            var visibleTargets =
                                    filterNonRollback(activeQuests(List.of(targetMain), false));
                            if (!visibleTargets.isEmpty()) {
                                int before = completed.size();
                                finishAndRecord(visibleTargets, questManager, completed);
                                if (completed.size() == before) break;
                                roundsDone++;
                                questManager.flushPendingEvents();
                                unblockHiddenBridges(targetMain, questManager, completed);
                                continue;
                            }

                            int before = completed.size();
                            unblockHiddenBridges(targetMain, questManager, completed);
                            if (completed.size() > before) {
                                roundsDone++;
                                continue;
                            }

                            var fallbackHidden =
                                    filterNonRollback(activeQuests(List.of(targetMain), true));
                            if (fallbackHidden.isEmpty()) break;
                            finishAndRecord(fallbackHidden, questManager, completed);
                            if (completed.size() == before) break;
                            roundsDone++;
                            questManager.flushPendingEvents();
                            unblockHiddenBridges(targetMain, questManager, completed);
                        }

                    });
            } catch (SkipActionBlocked blocked) {
                CommandOutput.sendMessage(sender, translate(sender, blocked.key, blocked.id));
                return;
            } catch (SkipClockUnavailable blocked) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.skip.clock_blocked"));
                return;
            } catch (QuestManager.QuestEventsPendingException pending) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.skip.pending"));
                return;
            }
            if (!acquired) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.skip.busy"));
                return;
            }

            int mainQuestId = targetMain.getParentQuestId();
            var mainLabel = formatQuestLabel(mainQuestId, mainQuestTitle(mainQuestId, language));
            if (completed.isEmpty()) {
                CommandOutput.sendMessage(
                        sender, translate(sender, "commands.quest.skip.not_running", mainLabel));
                return;
            }

            var nextSteps = targetMain.isFinished() ? List.<GameQuest>of() : skipTargets(targetMain);
            if (!noRefreshOption) {
                refreshSceneAfterSkip(
                        targetPlayer,
                        targetMain,
                        completed,
                        nextSteps,
                        teleportToNextOption);
            }

            var stepLabels =
                    completed.stream()
                            .map(quest ->
                                    formatQuestLabel(
                                            quest.getSubQuestId(), subQuestTitle(quest, language)))
                            .collect(Collectors.joining(", "));
            if (targetMain.isFinished()) {
                var successorNote = formatSuccessorHint(targetMain, questManager, language);
                CommandOutput.sendMessage(
                        sender,
                        translate(
                                        sender,
                                        "commands.quest.skip.skipped_finished",
                                        mainLabel,
                                        completed.size(),
                                        stepLabels)
                                + successorNote);
                return;
            }

            if (!nextSteps.isEmpty()) {
                var nextLabels =
                        nextSteps.stream()
                                .map(quest ->
                                        formatQuestLabel(
                                                quest.getSubQuestId(),
                                                subQuestTitle(quest, language)))
                                .collect(Collectors.joining(", "));
                CommandOutput.sendMessage(
                        sender,
                        translate(
                                sender,
                                "commands.quest.skip.skipped_next",
                                mainLabel,
                                completed.size(),
                                stepLabels,
                                nextLabels));
                return;
            }

            CommandOutput.sendMessage(
                    sender,
                    translate(
                            sender,
                            "commands.quest.skip.skipped_blocked",
                            mainLabel,
                            completed.size(),
                            stepLabels));
        }
    }

    record SafeDestination(int sceneId, Position position) {}

    /** An action is implied only if the author's finish formula cannot pass without it.
     * For positive formulas, setting every other condition true tests every alternative at once.
     * NOT never entails a positive action; malformed compound formulas grant nothing. */
    private static Set<Integer> requiredConditionIds(QuestData data, QuestContent type) {
        var result = new LinkedHashSet<Integer>();
        if (data == null || data.getFinishCond() == null) return result;
        var conditions = data.getFinishCond();
        var logic = Objects.requireNonNullElse(data.getFinishCondComb(), LogicType.LOGIC_NONE);
        if (conditions.isEmpty() || logic == LogicType.LOGIC_NOT) return result;
        if ((logic == LogicType.LOGIC_A_AND_B_AND_ETCOR || logic == LogicType.LOGIC_A_OR_B_OR_ETCAND
                || logic == LogicType.LOGIC_A_AND_B_OR_ETCAND) && conditions.size() < 3) return result;
        if ((logic == LogicType.LOGIC_A_AND_ETCOR || logic == LogicType.LOGIC_A_OR_ETCAND)
                && conditions.size() < 2) return result;
        int[] ids = new int[conditions.size()];
        for (int i = 0; i < ids.length; i++) {
            var condition = conditions.get(i);
            if (condition == null) continue;
            if (type == QuestContent.QUEST_CONTENT_COMPLETE_TALK
                    && condition.getType() == QuestContent.QUEST_CONTENT_COMPLETE_ANY_TALK) {
                var paramStr = condition.getParamStr();
                if (paramStr == null || paramStr.isBlank()) continue;
                try {
                    var options = Arrays.stream(paramStr.split(",")).map(String::trim)
                            .mapToInt(Integer::parseInt).distinct().toArray();
                    if (options.length == 1 && options[0] > 0) {
                        ids[i] = options[0]; result.add(ids[i]);
                    }
                } catch (NumberFormatException ignored) { }
                continue;
            }
            if (condition.getType() != type) continue;
            var param = condition.getParam();
            if (param != null && param.length > 0 && param[0] > 0) {
                ids[i] = param[0];
                result.add(ids[i]);
            }
        }
        result.removeIf(id -> LogicType.calculate(logic,
                Arrays.stream(ids).map(value -> value == id ? 0 : 1).toArray()));
        return result;
    }

    static List<Integer> skippableTalkIds(QuestData data) {
        return List.copyOf(requiredConditionIds(data, QuestContent.QUEST_CONTENT_COMPLETE_TALK));
    }

    static Set<Integer> requiredDungeonIds(QuestData data) {
        return requiredConditionIds(data, QuestContent.QUEST_CONTENT_FINISH_DUNGEON);
    }

    static List<Integer> orderedDungeons(Set<Integer> required, int current) {
        var order = new ArrayList<>(required);
        if (order.remove(Integer.valueOf(current))) order.addFirst(current);
        return order;
    }

    private static class SkipActionBlocked extends IllegalStateException {
        final String key;
        final int id;
        SkipActionBlocked(String key, int id) { this.key = key; this.id = id; }
    }

    static boolean isRollbackQuest(GameQuest quest) {
        var data = quest == null ? null : quest.getQuestData();
        if (data == null || data.getFinishExec() == null) return false;
        for (var exec : data.getFinishExec()) {
            if (exec == null || exec.getType() == null) continue;
            if (exec.getType() == QuestExec.QUEST_EXEC_ROLLBACK_QUEST
                    || exec.getType() == QuestExec.QUEST_EXEC_ROLLBACK_PARENT_QUEST) {
                return true;
            }
        }
        return false;
    }

    static List<GameQuest> filterNonRollback(List<GameQuest> quests) {
        return quests.stream().filter(q -> !isRollbackQuest(q)).toList();
    }

    static boolean hasDungeonOrSceneTransition(List<GameQuest> completed) {
        for (var quest : completed) {
            var data = quest == null ? null : quest.getQuestData();
            if (data == null || data.getFinishCond() == null) continue;
            for (var cond : data.getFinishCond()) {
                if (cond == null || cond.getType() == null) continue;
                switch (cond.getType()) {
                    case QUEST_CONTENT_ENTER_DUNGEON,
                            QUEST_CONTENT_ENTER_MY_WORLD,
                            QUEST_CONTENT_PRESENT_AT_SPECIFIC_SCENE,
                            QUEST_CONTENT_ENTER_ROOM -> {
                        return true;
                    }
                    default -> {}
                }
            }
        }
        return false;
    }

    static boolean hasClientActorStep(List<GameQuest> completed) {
        for (var quest : completed) {
            var data = quest == null ? null : quest.getQuestData();
            if (data == null || data.getFinishCond() == null) continue;
            for (var cond : data.getFinishCond()) {
                if (cond == null || cond.getType() == null) continue;
                switch (cond.getType()) {
                    case QUEST_CONTENT_COMPLETE_TALK,
                            QUEST_CONTENT_FINISH_PLOT,
                            QUEST_CONTENT_LEAVE_SCENE -> {
                        return true;
                    }
                    default -> {}
                }
            }
        }
        return false;
    }

    static boolean needsSceneRefresh(
            boolean mainFinished,
            List<GameQuest> completed,
            boolean playerInDungeon,
            boolean underground) {
        return underground
                || (playerInDungeon && mainFinished)
                || mainFinished
                || completed.size() > 1
                || hasDungeonOrSceneTransition(completed)
                || hasClientActorStep(completed);
    }

    static boolean needsReposition(
            boolean forceTeleport,
            boolean mainFinished,
            List<GameQuest> completed,
            boolean playerInDungeon,
            boolean underground) {
        return forceTeleport
                || underground
                || (playerInDungeon && mainFinished)
                || hasDungeonOrSceneTransition(completed);
    }

    private static void refreshSceneAfterSkip(
            Player player,
            GameMainQuest targetMain,
            List<GameQuest> completed,
            List<GameQuest> nextSteps,
            boolean forceTeleport) {
        var world = player.getWorld();
        var scene = player.getScene();
        if (world == null || scene == null) return;

        boolean playerInDungeon = scene.getSceneType() == SceneType.SCENE_DUNGEON;
        var currentPos = player.getPosition();
        boolean underground =
                currentPos == null
                        || !Float.isFinite(currentPos.getY())
                        || currentPos.getY() < UNDERGROUND_Y_THRESHOLD;
        boolean mainFinished = targetMain.isFinished();

        if (!forceTeleport
                && !needsSceneRefresh(mainFinished, completed, playerInDungeon, underground)) {
            return;
        }

        boolean reposition =
                needsReposition(
                        forceTeleport, mainFinished, completed, playerInDungeon, underground);
        SafeDestination dest =
                resolveSkipDestination(
                        player, targetMain, nextSteps, reposition, playerInDungeon, underground);
        if (dest == null) return;

        // TeleportType.INTERNAL forces a clean PacketPlayerEnterSceneNotify reload (clearing
        // stale client-local quest NPCs and stuck AQ scripts) without firing
        // QUEST_CONTENT_ANY_MANUAL_TRANSPORT.
        world.transferPlayerToScene(player, dest.sceneId(), TeleportType.INTERNAL, dest.position());
    }

    private static SafeDestination resolveSkipDestination(
            Player player,
            GameMainQuest targetMain,
            List<GameQuest> nextSteps,
            boolean reposition,
            boolean playerInDungeon,
            boolean underground) {
        if (reposition) {
            var landingCandidates = new ArrayList<GameQuest>(nextSteps);
            if (landingCandidates.isEmpty() && targetMain.isFinished()) {
                var mainData = GameData.getMainQuestDataMap().get(targetMain.getParentQuestId());
                if (mainData != null && mainData.getSuggestTrackMainQuestList() != null) {
                    for (int nextMainId : mainData.getSuggestTrackMainQuestList()) {
                        var nextMain = player.getQuestManager().getMainQuestById(nextMainId);
                        if (nextMain != null && !nextMain.isFinished()) {
                            landingCandidates.addAll(skipTargets(nextMain));
                        }
                    }
                }
            }
            for (var candidate : landingCandidates) {
                var resolved = resolveQuestSafeDestination(candidate);
                if (resolved != null) return resolved;
            }
            if (underground || playerInDungeon) {
                var prevPos = player.getPrevPos();
                int prevScene = player.getPrevScene();
                if (prevScene > 0
                        && prevScene != player.getSceneId()
                        && prevPos != null
                        && Float.isFinite(prevPos.getY())
                        && prevPos.getY() >= UNDERGROUND_Y_THRESHOLD) {
                    var prevSceneData = GameData.getSceneDataMap().get(prevScene);
                    if (prevSceneData != null
                            && prevSceneData.getSceneType() != SceneType.SCENE_DUNGEON) {
                        return new SafeDestination(prevScene, prevPos.clone());
                    }
                }
                return new SafeDestination(3, GameConstants.START_POSITION.clone());
            }
        }

        var pos = player.getPosition();
        if (pos == null || !Float.isFinite(pos.getY()) || pos.getY() < UNDERGROUND_Y_THRESHOLD) {
            return new SafeDestination(3, GameConstants.START_POSITION.clone());
        }
        return new SafeDestination(player.getSceneId(), pos.clone());
    }

    private static SafeDestination resolveQuestSafeDestination(GameQuest quest) {
        if (quest == null) return null;
        int subId = quest.getSubQuestId();

        var teleportData = GameData.getTeleportDataMap().get(subId);
        if (teleportData != null
                && teleportData.getTransmit_points() != null
                && !teleportData.getTransmit_points().isEmpty()) {
            var tp = teleportData.getTransmit_points().getFirst();
            if (tp != null) {
                var resolved = resolveSafeDummyPoint(tp.getScene_id(), tp.getPos());
                if (resolved != null) return resolved;
            }
        }

        var data = quest.getQuestData();
        var guide = data == null ? null : data.getGuide();
        int guideScene = guide == null ? 0 : guide.getGuideScene();

        var rewindData = GameData.getRewindDataMap().get(subId);
        if (rewindData != null && rewindData.getAvatar() != null) {
            var resolved = resolveSafeDummyPoint(guideScene, rewindData.getAvatar().getPos());
            if (resolved != null) return resolved;
        }

        if (guide != null
                && "QUEST_GUIDE_LOCATION".equals(guide.getType())
                && guide.getParam() != null
                && !guide.getParam().isEmpty()) {
            return resolveSafeDummyPoint(guideScene, guide.getParam().getFirst());
        }
        return null;
    }

    private static SafeDestination resolveSafeDummyPoint(int sceneId, String pointName) {
        if (sceneId <= 0 || pointName == null || pointName.isBlank()) return null;
        var sceneData = GameData.getSceneDataMap().get(sceneId);
        if (sceneData == null || sceneData.getSceneType() == SceneType.SCENE_DUNGEON) return null;
        var pos = SKIP_DUMMY_POINTS.resolve(sceneId, pointName);
        if (pos == null
                || !Float.isFinite(pos.getX())
                || !Float.isFinite(pos.getY())
                || !Float.isFinite(pos.getZ())
                || pos.getY() < UNDERGROUND_Y_THRESHOLD) {
            return null;
        }
        return new SafeDestination(sceneId, pos);
    }

    private static String formatSuccessorHint(
            GameMainQuest finishedMain, QuestManager questManager, String language) {
        var mainData = GameData.getMainQuestDataMap().get(finishedMain.getParentQuestId());
        if (mainData == null || mainData.getSuggestTrackMainQuestList() == null) return "";
        var hints = new ArrayList<String>();
        for (int nextId : mainData.getSuggestTrackMainQuestList()) {
            var nextMain = questManager.getMainQuestById(nextId);
            if (nextMain == null || nextMain.isFinished()) continue;
            var active = skipTargets(nextMain);
            if (active.isEmpty()) continue;
            var nextMainLabel = formatQuestLabel(nextId, mainQuestTitle(nextId, language));
            var stepSummary =
                    active.stream()
                            .map(q ->
                                    formatQuestLabel(
                                                    q.getSubQuestId(),
                                                    subQuestTitle(q, language))
                                            + (q.getQuestData() != null
                                                            && q.getQuestData().isHidden()
                                                    ? " [hidden]"
                                                    : ""))
                            .collect(Collectors.joining(", "));
            hints.add(nextMainLabel + " -> " + stepSummary);
        }
        if (hints.isEmpty()) return "";
        return " Next: " + String.join("; ", hints) + ".";
    }

    static Integer targetGameTimeMinutesForTick(QuestData data, int currentHour) {
        long now = currentHour * 60L;
        var next = QuestSkipTime.earliest(data, 0, now);
        return next.isPresent() && next.getAsLong() != now ? (int) (next.getAsLong() % 1440) : null;
    }

    private static final class SkipClockUnavailable extends IllegalStateException {}

    private static void handleSkipClock(GameQuest quest, boolean apply) {
        var data = quest.getQuestData();
        if (data == null || data.getFinishCond() == null || data.getFinishCond().stream().noneMatch(
                c -> c != null && c.getType() == QuestContent.QUEST_CONTENT_GAME_TIME_TICK)) return;
        var world = quest.getOwner().getWorld();
        if (world == null) throw new SkipClockUnavailable();
        java.util.function.LongUnaryOperator earliest = now -> QuestSkipTime.earliest(data, quest.getStartGameDay(), now)
                .orElseThrow(SkipClockUnavailable::new);
        if (apply) world.advanceQuestClock(earliest);
        else earliest.applyAsLong(world.getTotalGameTimeMinutes());
    }

    static void finishAndRecord(
            List<GameQuest> targets, QuestManager questManager, List<GameQuest> completed) {
        for (var quest : targets) {
            var preparedTalks = new ArrayList<emu.grasscutter.game.talk.TalkManager.PreparedTalk>();
            try {
            if (quest.finishForSkip(() -> {
                handleSkipClock(quest, false);
                for (var id : skippableTalkIds(quest.getQuestData())) {
                    var effect = quest.getOwner().getTalkManager().prepareQuestSkipTalk(id);
                    if (effect == null) throw new SkipActionBlocked("commands.quest.skip.talk_blocked", id);
                    preparedTalks.add(effect);
                }
            }, () -> {
                var owner = quest.getOwner();
                var required = requiredDungeonIds(quest.getQuestData());
                var current = owner.getScene() == null ? null : owner.getScene().getDungeonManager();
                int currentId = current == null ? 0 : current.getDungeonData().getId();
                for (var id : orderedDungeons(required, currentId)) {
                    if (owner.getPlayerProgress().hasCompletedDungeon(id)) continue;
                    var system = owner.getServer().getDungeonSystem();
                    if (!system.leaveSettledQuestRun(owner, required) || !system.finishForQuestSkip(owner, id,
                            () -> isInProgress(quest) && !quest.getMainQuest().isFinished()))
                        throw new SkipActionBlocked("commands.quest.skip.dungeon_blocked", id);
                    questManager.flushPendingEvents();
                }
                handleSkipClock(quest, true);
                preparedTalks.forEach(Runnable::run);
            })) completed.add(quest);
            } finally { preparedTalks.forEach(emu.grasscutter.game.talk.TalkManager.PreparedTalk::close); }
        }
    }

    private static boolean canAdvanceMainQuest(GameMainQuest main, QuestManager questManager) {
        if (main == null || main.isFinished()) return false;
        return !skipTargets(main).isEmpty()
                || !hiddenBridgeTargets(main, questManager.getActiveMainQuests()).isEmpty();
    }

    private static void unblockHiddenBridges(
            GameMainQuest main, QuestManager questManager, List<GameQuest> completed) {
        for (int guard = 0;
                guard < 16
                        && !main.isFinished()
                        && filterNonRollback(activeQuests(List.of(main), false)).isEmpty();
                guard++) {
            var bridges = hiddenBridgeTargets(main, questManager.getActiveMainQuests());
            if (bridges.isEmpty()) return;
            int before = completed.size();
            finishAndRecord(bridges, questManager, completed);
            if (completed.size() == before) return;
            questManager.flushPendingEvents();
        }
    }

    private static boolean isInProgress(GameQuest quest) {
        return quest.getState() != null
                && quest.getState().getValue() == QuestState.QUEST_STATE_UNFINISHED.getValue();
    }

    static boolean hasFinishedVisibleStep(GameMainQuest main) {
        return main.getChildQuests().values().stream()
                .anyMatch(
                        quest ->
                                quest.getState() != null
                                        && quest.getState().getValue()
                                                == QuestState.QUEST_STATE_FINISHED.getValue()
                                        && (quest.getQuestData() == null
                                                || !quest.getQuestData().isHidden()));
    }

    static boolean isPureHiddenMainQuest(GameMainQuest main) {
        return !main.getChildQuests().isEmpty()
                && main.getChildQuests().values().stream()
                        .allMatch(
                                quest ->
                                        quest.getQuestData() != null
                                                && quest.getQuestData().isHidden());
    }

    private static Set<Integer> requiredFinishedSubQuestIds(GameMainQuest main) {
        var requiredSubIds = new HashSet<Integer>();
        for (var child : main.getChildQuests().values()) {
            if (child.getState() == null
                    || child.getState().getValue() != QuestState.QUEST_STATE_UNSTARTED.getValue()) {
                continue;
            }
            var data = child.getQuestData();
            if (data == null || data.getAcceptCond() == null) continue;
            for (var cond : data.getAcceptCond()) {
                if (cond == null || cond.getType() != QuestCond.QUEST_COND_STATE_EQUAL) continue;
                var param = cond.getParam();
                if (param != null
                        && param.length >= 2
                        && param[1] == QuestState.QUEST_STATE_FINISHED.getValue()) {
                    requiredSubIds.add(param[0]);
                }
            }
        }
        return requiredSubIds;
    }

    /**
     * Hidden active steps bridging {@code main} to its next visible step or parent completion:
     * either {@code main}'s own hidden prerequisite / {@code finishParent} steps (e.g. 35605 or
     * 35205) or an active pure-hidden companion quest (e.g. 361 gating 35502). Unrelated parallel
     * hidden listeners (such as 35602) are left untouched.
     */
    static List<GameQuest> hiddenBridgeTargets(
            GameMainQuest main, Collection<GameMainQuest> activeMainQuests) {
        if (main == null || main.isFinished()) return List.of();
        if (!activeQuests(List.of(main), false).isEmpty()) return List.of();

        var requiredSubIds = requiredFinishedSubQuestIds(main);
        var ownBridges =
                filterNonRollback(activeQuests(List.of(main), true)).stream()
                        .filter(
                                quest -> {
                                    var data = quest.getQuestData();
                                    return data != null
                                            && data.isHidden()
                                            && (data.isFinishParent()
                                                    || requiredSubIds.contains(
                                                            quest.getSubQuestId()));
                                })
                        .toList();
        if (!ownBridges.isEmpty()) return ownBridges;

        return filterNonRollback(blockingHiddenTargets(main, activeMainQuests, requiredSubIds));
    }

    /**
     * Active steps of pure-hidden companion main quests that an unstarted step of {@code main}
     * directly waits on (such as hidden plot quest 361 gating 35502).
     */
    static List<GameQuest> blockingHiddenTargets(
            GameMainQuest main, Collection<GameMainQuest> activeMainQuests) {
        if (main == null || main.isFinished()) return List.of();
        return blockingHiddenTargets(main, activeMainQuests, requiredFinishedSubQuestIds(main));
    }

    private static List<GameQuest> blockingHiddenTargets(
            GameMainQuest main,
            Collection<GameMainQuest> activeMainQuests,
            Set<Integer> requiredSubIds) {
        if (requiredSubIds.isEmpty()) return List.of();

        var companionMains =
                activeMainQuests.stream()
                        .filter(
                                other ->
                                        other != null
                                                && !other.isFinished()
                                                && other.getParentQuestId()
                                                        != main.getParentQuestId()
                                                && isPureHiddenMainQuest(other)
                                                && other.getChildQuests().keySet().stream()
                                                        .anyMatch(requiredSubIds::contains))
                        .toList();
        return activeQuests(companionMains, true);
    }

    static List<GameQuest> danglingChildrenOnFinish(GameMainQuest main) {
        if (main == null || !main.isFinished()) return List.of();
        return activeQuests(List.of(main), true);
    }

    /**
     * The steps "/quest skip" finishes for a quest line: its shown steps in progress, or its hidden
     * ones when nothing is shown, so a line waiting on internal bookkeeping can still move on.
     */
    static List<GameQuest> skipTargets(GameMainQuest main) {
        var visible = filterNonRollback(activeQuests(List.of(main), false));
        return visible.isEmpty() ? filterNonRollback(activeQuests(List.of(main), true)) : visible;
    }

    /** Quest lines with a shown step in progress: what "/quest skip" may pick without an id. */
    static List<GameMainQuest> skippableMainQuests(Collection<GameMainQuest> mainQuests) {
        return skippableMainQuests(mainQuests, QuestCommand::hasSuccessorMainQuest);
    }

    static List<GameMainQuest> skippableMainQuests(
            Collection<GameMainQuest> mainQuests, IntPredicate hasSuccessorMainQuest) {
        var withVisible =
                mainQuests.stream()
                        .filter(main -> !main.isFinished())
                        .filter(
                                main ->
                                        !filterNonRollback(activeQuests(List.of(main), false))
                                                .isEmpty())
                        .sorted(Comparator.comparingInt(GameMainQuest::getParentQuestId))
                        .toList();
        if (!withVisible.isEmpty()) return withVisible;

        // Fallback for normal (non-pure-hidden) quest lines currently on a hidden entry/bridge/end
        // step (e.g. 35721, 35205) or a started visible line waiting on a pure-hidden companion
        // quest (e.g. 355 -> 361). Pure-hidden bookkeeping lines like 303 and 363 are excluded.
        var mixedOnHidden =
                mainQuests.stream()
                        .filter(main -> !main.isFinished() && !isPureHiddenMainQuest(main))
                        .filter(
                                main ->
                                        !activeQuests(List.of(main), true).isEmpty()
                                                || (hasFinishedVisibleStep(main)
                                                        && !blockingHiddenTargets(main, mainQuests)
                                                                .isEmpty()))
                        .sorted(Comparator.comparingInt(GameMainQuest::getParentQuestId))
                        .toList();
        if (!mixedOnHidden.isEmpty()) return mixedOnHidden;

        // Final fallback for pure-hidden story-bridge quests that unlock a successor main quest
        // (such as 309 -> 370 after the three Mondstadt temples), while still excluding 303/359/363.
        return mainQuests.stream()
                .filter(
                        main ->
                                !main.isFinished()
                                        && isPureHiddenMainQuest(main)
                                        && !filterNonRollback(activeQuests(List.of(main), true))
                                                .isEmpty()
                                        && hasSuccessorMainQuest.test(main.getParentQuestId()))
                .sorted(Comparator.comparingInt(GameMainQuest::getParentQuestId))
                .toList();
    }

    private static boolean hasSuccessorMainQuest(int mainQuestId) {
        var data = GameData.getMainQuestDataMap().get(mainQuestId);
        return data != null
                && data.getSuggestTrackMainQuestList() != null
                && data.getSuggestTrackMainQuestList().length > 0;
    }

    static String formatQuestLabel(int id, String title) {
        if (title == null || title.isBlank()) return id + " (Unknown)";
        return id + " (" + title + ")";
    }

    private static String mainQuestTitle(int mainQuestId, String language) {
        var data = GameData.getMainQuestDataMap().get(mainQuestId);
        return questName(data == null ? 0 : data.getTitleTextMapHash(), language);
    }

    private static String subQuestTitle(GameQuest quest, String language) {
        var data = quest.getQuestData();
        return questName(data == null ? 0 : data.getDescTextMapHash(), language);
    }

    private static String questLanguage(Player sender, Player targetPlayer) {
        var preferred = sender != null ? sender : targetPlayer;
        if (preferred != null && preferred.getAccount() != null) {
            var language = Utils.getLanguageCode(preferred.getAccount().getLocale());
            if (Language.TextStrings.MAP_GC_LANGUAGES.containsKey(language)) return language;
        }
        return "en-US";
    }

    @picocli.CommandLine.Command(name = "running")
    private final class Running extends QuestIdCommand {
        private Running(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            var quest = targetPlayer.getQuestManager().getQuestById(questId.value());
            if (quest == null) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.not_found"));
                return;
            }

            CommandOutput.sendMessage(
                    sender,
                    translate(
                            sender,
                            "commands.quest.running",
                            questId.value(),
                            translate(
                                    sender,
                                    switch (quest.state) {
                                        case QUEST_STATE_NONE, NONE -> "commands.quest.state.none";
                                        case QUEST_STATE_UNSTARTED, UNSTARTED ->
                                                "commands.quest.state.unstarted";
                                        case QUEST_STATE_UNFINISHED, UNFINISHED ->
                                                "commands.quest.state.unfinished";
                                        case QUEST_STATE_FINISHED, FINISHED ->
                                                "commands.quest.state.finished";
                                        case QUEST_STATE_FAILED, FAILED ->
                                                "commands.quest.state.failed";
                                    }),
                            quest.getState().getValue()));
        }
    }

    @picocli.CommandLine.Command(name = "talking")
    private final class Talking extends QuestIdCommand {
        private Talking(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            var mainQuest = targetPlayer.getQuestManager().getMainQuestByTalkId(questId.value());
            if (mainQuest == null) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.not_found"));
                return;
            }

            var talk = mainQuest.getTalks().get(questId.value());
            CommandOutput.sendMessage(
                    sender,
                    translate(
                            sender,
                            "commands.quest.talking",
                            questId.value(),
                            talk == null
                                    ? translate(sender, "commands.quest.state.not_exists")
                                    : translate(sender, "commands.quest.state.exists"),
                            mainQuest.getParentQuestId(),
                            mainQuest.getState().getValue()));
        }
    }

    @picocli.CommandLine.Command(name = "dungeons")
    private final class Dungeons implements Runnable {
        private final Player sender;
        private final Player targetPlayer;

        private Dungeons(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }

        @Override
        public void run() {
            var dungeons = targetPlayer.getPlayerProgress().getCompletedDungeons();
            CommandOutput.sendMessage(
                    sender,
                    "Dungeons completed: "
                            + String.join(
                                    ", ", dungeons.intStream().mapToObj(String::valueOf).toList()));
        }
    }

    @picocli.CommandLine.Command(name = "debug")
    private final class Debug extends QuestIdCommand {
        private Debug(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            var loggedQuests = targetPlayer.getQuestManager().getLoggedQuests();
            var shouldAdd = !loggedQuests.contains(questId.value());
            if (shouldAdd) loggedQuests.add(questId.value());
            else loggedQuests.remove(questId.value());

            CommandOutput.sendMessage(
                    sender,
                    "Quest %s will %s."
                            .formatted(
                                    questId.value(),
                                    shouldAdd ? "now be logged" : "no longer be logged"));
        }
    }

    @picocli.CommandLine.Command(name = "triggers")
    private final class Triggers extends QuestIdCommand {
        private Triggers(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            var quest = targetPlayer.getQuestManager().getQuestById(questId.value());
            if (quest == null) {
                CommandOutput.sendMessage(sender, translate(sender, "commands.quest.not_found"));
                return;
            }
            CommandOutput.sendMessage(
                    sender,
                    "Triggers registered for %s: %s."
                            .formatted(
                                    questId.value(),
                                    String.join(", ", quest.getTriggers().keySet())));
        }
    }

    @picocli.CommandLine.Command(name = "grouptriggers")
    private final class GroupTriggers extends QuestIdCommand {
        private GroupTriggers(Player sender, Player targetPlayer) {
            super(sender, targetPlayer);
        }

        @Override
        public void run() {
            if (targetPlayer.getScene() == null) {
                CommandOutput.sendMessage(sender, "Target player has no active scene.");
                return;
            }
            var scriptManager = targetPlayer.getScene().getScriptManager();
            var group = scriptManager.getGroupById(questId.value());
            if (group == null || group.triggers == null) {
                CommandOutput.sendMessage(sender, "The group does not exist or has no triggers.");
                return;
            }

            CommandOutput.sendMessage(
                    sender,
                    group.triggers.entrySet().stream()
                            .map(entry -> "%s: %s".formatted(entry.getKey(), entry.getValue()))
                            .collect(Collectors.joining(", ")));
        }
    }

    // A quest may be running in the server while deliberately hidden from the client.
    // This is common for statue / waypoint unlock bookkeeping (e.g. main quest 303).
    static List<GameQuest> activeQuests(
            Collection<GameMainQuest> mainQuests,
            boolean includeHidden) {
        return mainQuests.stream()
                .flatMap(main -> main.getActiveQuests().stream())
                .filter(quest ->
                        includeHidden
                                || quest.getQuestData() == null
                                || !quest.getQuestData().isHidden())
                .sorted(Comparator.comparingInt(GameQuest::getSubQuestId))
                .toList();
    }

    /**
     * Reject placeholder strings generated when the requested hash is absent from TextMap, and
     * strip internal developer markers such as {@code [CHS] - }, {@code (test)} and {@code $HIDDEN}
     * from hidden subquest text.
     */
    static String readableQuestText(String text) {
        if (text == null || text.isBlank() || text.startsWith("[N/A]")) return null;
        var cleaned =
                text.replaceAll("[\\r\\n]+", " ")
                        .trim()
                        .replaceAll("(?i)\\$HIDDEN$", "")
                        .replaceAll("^(?:\\[[A-Za-z-]+\\]\\s*-\\s*|\\(test\\)\\s*|（test）\\s*)+", "")
                        .trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static String questName(long textMapHash, String language) {
        if (textMapHash == 0) return "Unknown";
        // The Quest and TextMap dumps can differ by 512 hashes, as with item names.
        for (long candidate : new long[] {textMapHash, textMapHash + 512L}) {
            var text = Language.getTextMapKey(candidate);
            if (text == null) continue;
            var name = readableQuestText(text.getGC(language));
            if (name != null) return name;
        }
        return "Unknown";
    }

    @picocli.CommandLine.Command(name = "list")
    private final class ListQuests implements Runnable {
        private static final int PAGE_SIZE = 10;
        private final Player sender;
        private final Player targetPlayer;

        @picocli.CommandLine.Option(
                names = {"-a", "--all"},
                description = "Include hidden internal quests")
        private boolean includeHidden;

        @picocli.CommandLine.Option(
                names = {"-p", "--page"},
                defaultValue = "1",
                description = "Page number")
        private int page;

        @picocli.CommandLine.Option(
                names = {"--lang"},
                description = "Quest text language, e.g. zh-CN")
        private String requestedLanguage;

        private ListQuests(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }

        @Override
        public void run() {
            var mainQuests = targetPlayer.getQuestManager().getActiveMainQuests();
            var all = activeQuests(mainQuests, true);
            var visible = activeQuests(mainQuests, false);
            var selected = includeHidden ? all : visible;
            var hiddenCount = all.size() - visible.size();

            int pages = Math.max(1, (selected.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            if (page < 1 || page > pages) {
                CommandOutput.sendMessage(
                        sender, "Quest list page must be between 1 and " + pages + ".");
                return;
            }

            String language =
                    requestedLanguage != null
                            ? requestedLanguage
                            : Utils.getLanguageCode(targetPlayer.getAccount().getLocale());
            if (!Language.TextStrings.MAP_GC_LANGUAGES.containsKey(language)) {
                CommandOutput.sendMessage(sender, "Unsupported quest text language: " + language);
                return;
            }
            String header =
                    "Quests: "
                            + selected.size()
                            + " active"
                            + (includeHidden
                                    ? " (including hidden)"
                                    : ", " + hiddenCount + " hidden")
                            + " - page "
                            + page
                            + "/"
                            + pages;

            var entries =
                    selected
                            .subList(
                                    (page - 1) * PAGE_SIZE,
                                    Math.min(page * PAGE_SIZE, selected.size()))
                            .stream()
                            .map(quest -> {
                                QuestData data = quest.getQuestData();
                                var mainData =
                                        GameData.getMainQuestDataMap().get(quest.getMainQuestId());
                                String name =
                                        questName(
                                                data == null ? 0 : data.getDescTextMapHash(),
                                                language);
                                String mainName =
                                        questName(
                                                mainData == null
                                                        ? 0
                                                        : mainData.getTitleTextMapHash(),
                                                language);
                                return "%d: %s (main %d: %s)%s"
                                        .formatted(
                                                quest.getSubQuestId(),
                                                name,
                                                quest.getMainQuestId(),
                                                mainName,
                                                data != null && data.isHidden() ? " [hidden]" : "");
                            })
                            .toList();
            CommandOutput.sendMessage(
                    sender,
                    header
                            + (entries.isEmpty()
                                    ? "\n(no active quests)"
                                    : "\n" + String.join("\n", entries))
                            + (!includeHidden && hiddenCount > 0
                                    ? "\nUse quest list --all to inspect hidden quests."
                                    : ""));
        }
    }
}
