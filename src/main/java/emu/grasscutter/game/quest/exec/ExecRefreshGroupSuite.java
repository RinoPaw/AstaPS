package emu.grasscutter.game.quest.exec;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.database.DatabaseHelper;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestGroupSuite;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.scripts.SceneScriptManager;
import emu.grasscutter.server.threading.GameTaskQueues;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import emu.grasscutter.scripts.data.SceneGroup;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/** Apply native group-suite actions after scene scripts initialize, without timed polling. */
@QuestValueExec(QuestExec.QUEST_EXEC_REFRESH_GROUP_SUITE)
public class ExecRefreshGroupSuite extends QuestExecHandler {
    private record AppliedSuites(boolean complete, List<QuestGroupSuite> suites) {}

    @Override
    public boolean execute(GameQuest quest, QuestData.QuestExecParam condition, String... params) {
        return executeAsync(quest, quest.getOwner().worldContext(), quest.getState(), params).getNow(false);
    }

    public CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params) {
        if (params == null || params.length < 2) return CompletableFuture.completedFuture(false);
        final int sceneId;
        try {
            sceneId = Integer.parseInt(params[0]);
        } catch (NumberFormatException invalid) {
            return CompletableFuture.completedFuture(false);
        }
        var owner = quest.getOwner();
        var world = context.world();
        if (sceneId <= 0 || world == null || world.getHost() != owner) {
            return CompletableFuture.completedFuture(false);
        }

        var ownSuites = quest.getMainQuest().getQuestGroupSuites();
        var otherOverrides = owner.getQuestManager().getSceneGroupSuite(sceneId).stream()
                .filter(suite -> ownSuites.stream().noneMatch(own -> own == suite))
                .map(QuestGroupSuite::getGroup)
                .collect(Collectors.toSet());
        return GameTaskQueues.WORLD.submit(world, () -> {
            if (!isCurrent(quest, context, phase)) return null;
            return world.getSceneById(sceneId);
        }).thenCompose(scene -> {
            if (scene == null) return CompletableFuture.completedFuture(false);
            var ready = new CompletableFuture<Boolean>();
            scene.getScriptManager().whenInitialized(ready::complete);
            return ready.thenCompose(initialized -> initialized
                    ? GameTaskQueues.WORLD.submit(world, () -> {
                        if (!isCurrent(quest, context, phase) || world.getScenes().get(sceneId) != scene) {
                            return new AppliedSuites(false, List.of());
                        }
                        return apply(quest, params, sceneId, scene, otherOverrides);
                    }).thenCompose(result -> settle(quest, context, phase, scene, result))
                    : CompletableFuture.completedFuture(false));
        });
    }

    private static boolean isCurrent(GameQuest quest, Player.WorldContext context, QuestState phase) {
        var owner = quest.getOwner();
        return owner.isCurrent(context) && quest.getState() == phase && context.world().getHost() == owner;
    }

    private static CompletableFuture<Boolean> settle(
            GameQuest quest, Player.WorldContext context, QuestState phase, Scene scene, AppliedSuites result) {
        var owner = quest.getOwner();
        return GameTaskQueues.PLAYER.submit(owner.getUid(), () ->
                owner.withCurrentWorldContext(context, () -> {
                    if (quest.getState() != phase || context.world().getHost() != owner
                            || context.world().getScenes().get(scene.getId()) != scene
                            || scene.getScriptManager().isDestroyed()) return false;
                    if (result.suites().isEmpty()) return false;
                    return DatabaseHelper.withPlayerWrites(owner.getUid(), () -> {
                        var saved = quest.getMainQuest().getQuestGroupSuites();
                        boolean changed = false;
                        for (var suite : result.suites()) {
                            changed |= SceneScriptManager.rememberQuestGroupSuite(
                                    saved, suite.getScene(), suite.getGroup(), suite.getSuite());
                        }
                        if (changed) quest.save();
                        return result.complete();
                    });
                }));

    }

    /** Keep a group visible only while a successful quest suite override owns it. */
    static boolean pinAfterRefresh(
            boolean oldPin, boolean success, int suite, boolean anotherOverride) {
        return !success ? oldPin : suite > 0 || anotherOverride;
    }

    static boolean refreshWithVisibilityPin(
            SceneGroup group,
            int suite,
            BooleanSupplier refresh,
            BooleanSupplier anotherOverrideCheck) {
        boolean wasPinned = group.dontUnload;
        group.dontUnload = true;
        boolean success = false;
        try {
            success = refresh.getAsBoolean();
            return success;
        } finally {
            // Restore even when an attempted refresh or ownership check throws.
            group.dontUnload = wasPinned;
            if (success) {
                boolean another = suite == 0 && anotherOverrideCheck.getAsBoolean();
                group.dontUnload = pinAfterRefresh(wasPinned, true, suite, another);
            }
        }
    }

    private AppliedSuites apply(GameQuest quest, String[] params, int sceneId, Scene scene,
            Set<Integer> otherOverrides) {
        var scripts = scene.getScriptManager();
        if (scene.getHost() != quest.getOwner() || !scripts.isInit() || scripts.isDestroyed()) {
            return new AppliedSuites(false, List.of());
        }
        var receipts = new ArrayList<QuestGroupSuite>();
        boolean complete = true;
        for (String entry : params[1].split(";")) {
            String[] pair = entry.split(",");
            if (pair.length != 2) {
                Grasscutter.getLogger()
                        .warn("Quest {} invalid group-suite pair {}", quest.getSubQuestId(), entry);
                complete = false;
                continue;
            }
            final int groupId, suiteId;
            try {
                groupId = Integer.parseInt(pair[0].trim());
                suiteId = Integer.parseInt(pair[1].trim());
            } catch (NumberFormatException e) {
                Grasscutter.getLogger()
                        .warn(
                                "Quest {} malformed group-suite pair {}",
                                quest.getSubQuestId(),
                                entry);
                complete = false;
                continue;
            }
            if (groupId <= 0 || suiteId < 0) {
                complete = false;
                continue;
            }
            var group = scripts.getGroupById(groupId);
            if (group == null) {
                Grasscutter.getLogger()
                        .warn(
                                "Quest {} group {} is missing in scene {}",
                                quest.getSubQuestId(),
                                groupId,
                                sceneId);
                complete = false;
                continue;
            }
            boolean applied =
                    refreshWithVisibilityPin(
                            group,
                            suiteId,
                            () -> scripts.refreshGroupSuite(groupId, suiteId),
                            () -> otherOverrides.contains(groupId));
            if (!applied) {
                Grasscutter.getLogger()
                        .warn(
                                "Quest {} failed to refresh group {} suite {} in scene {}",
                                quest.getSubQuestId(),
                                groupId,
                                suiteId,
                                sceneId);
                complete = false;
            } else {
                receipts.add(QuestGroupSuite.of().scene(sceneId).group(groupId).suite(suiteId).build());
            }
        }
        return new AppliedSuites(complete, receipts);
    }
}
