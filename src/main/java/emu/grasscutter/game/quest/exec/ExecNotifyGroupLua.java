package emu.grasscutter.game.quest.exec;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.ScriptArgs;
import emu.grasscutter.server.threading.GameTaskQueues;

/** Deliver quest Lua notifications to the action's target scene, including after dungeon return. */
@QuestValueExec(QuestExec.QUEST_EXEC_NOTIFY_GROUP_LUA)
public class ExecNotifyGroupLua extends QuestExecHandler {
    @Override
    public boolean execute(GameQuest quest, QuestData.QuestExecParam condition, String... params) {
        return executeForState(quest, quest.getState(), params);
    }

    public boolean executeForState(GameQuest quest, QuestState actionState, String... params) {
        if (params == null || params.length < 2) return false;
        final int sceneId, groupId;
        try {
            sceneId = Integer.parseInt(params[0]);
            groupId = Integer.parseInt(params[1]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (sceneId <= 0 || groupId <= 0) return false;

        var player = quest.getOwner();
        var context = player.worldContext();
        var world = context.world();
        var session = context.session();
        if (world == null || world.getHost() != player || session == null) return false;

        // Keep the event type from the original action even when a prior rollback changed its phase.
        var queuedPhase = quest.getState();
        GameTaskQueues.WORLD.submit(world, () -> {
            if (player.getWorld() != world || world.getHost() != player
                    || player.getSession() != session || !session.isActive()) return;
            var scene = world.getSceneById(sceneId);
            if (scene == null) return;
            var scripts = scene.getScriptManager();
            Runnable dispatch = () -> GameTaskQueues.WORLD.submit(world, () -> {
                if (player.getWorld() != world || world.getHost() != player
                        || player.getSession() != session || !session.isActive()
                        || player.getScene() != scene || scripts.isDestroyed()
                        || !canDeliver(queuedPhase, quest.getState(), sceneId, player.getSceneId(),
                                world.getScenes().get(sceneId) != scene)) return;

                // Resolve groups outside the visible grid before sending the native Lua event.
                if (scripts.getGroupById(groupId) == null) {
                    Grasscutter.getLogger().warn("Quest {} could not notify Lua group {} in scene {}",
                            quest.getSubQuestId(), groupId, sceneId);
                    return;
                }
                scripts.callEvent(new ScriptArgs(groupId, eventTypeFor(actionState),
                        quest.getSubQuestId(), questSucceeded(actionState))
                        .setEventSource(quest.getSubQuestId()));
            }).whenComplete((ignored, failure) -> logFailure(quest, groupId, failure));

            // Some dungeon quest notifications target the overworld and wait for the player's return.
            scripts.whenInitialized(ready -> {
                if (ready) {
                    scene.runWhenPlayerEnters(player, () -> scene.runWhenFinished(dispatch));
                } else {
                    Grasscutter.getLogger().warn("Quest {} Lua group {} cannot initialize scripts in scene {}",
                            quest.getSubQuestId(), groupId, sceneId);
                }
            });
        }).whenComplete((ignored, failure) -> logFailure(quest, groupId, failure));
        return true;
    }

    private static void logFailure(GameQuest quest, int groupId, Throwable failure) {
        if (failure != null) {
            Grasscutter.getLogger().warn("Quest {} could not notify Lua group {}",
                    quest.getSubQuestId(), groupId, failure);
        }
    }

    static boolean canDeliver(
            QuestState dispatched,
            QuestState actual,
            int targetSceneId,
            int playerSceneId,
            boolean sceneGone) {
        return dispatched == actual && targetSceneId == playerSceneId && !sceneGone;
    }

    static int eventTypeFor(QuestState state) {
        return state == QuestState.QUEST_STATE_FINISHED || state == QuestState.QUEST_STATE_FAILED
                ? EventType.EVENT_QUEST_FINISH
                : EventType.EVENT_QUEST_START;
    }

    static int questSucceeded(QuestState state) {
        return state == QuestState.QUEST_STATE_FINISHED ? 1 : 0;
    }
}
