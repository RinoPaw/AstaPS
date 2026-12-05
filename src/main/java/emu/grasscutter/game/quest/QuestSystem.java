package emu.grasscutter.game.quest;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.data.excels.quest.QuestData.*;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.conditions.BaseCondition;
import emu.grasscutter.game.quest.content.BaseContent;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.exec.ExecNotifyGroupLua;
import emu.grasscutter.game.quest.exec.QuestSceneExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import emu.grasscutter.server.game.*;
import it.unimi.dsi.fastutil.ints.*;

public final class QuestSystem extends BaseGameSystem {
    private final Int2ObjectMap<BaseCondition> condHandlers;
    private final Int2ObjectMap<BaseContent> contHandlers;
    private final Int2ObjectMap<QuestExecHandler> execHandlers;

    public QuestSystem(GameServer server) {
        super(server);

        this.condHandlers = new Int2ObjectOpenHashMap<>();
        this.contHandlers = new Int2ObjectOpenHashMap<>();
        this.execHandlers = new Int2ObjectOpenHashMap<>();

        this.registerHandlers();
    }

    public void registerHandlers() {
        this.registerHandlers(this.condHandlers, BaseCondition.class);
        this.registerHandlers(this.contHandlers, BaseContent.class);
        this.registerHandlers(this.execHandlers, QuestExecHandler.class);
    }

    public <T> void registerHandlers(Int2ObjectMap<T> map, Class<T> clazz) {
        var handlerClasses = Grasscutter.reflector.getSubTypesOf(clazz);
        for (var obj : handlerClasses) {
            this.registerHandler(map, obj);
        }
    }

    public <T> void registerHandler(Int2ObjectMap<T> map, Class<? extends T> handlerClass) {
        try {
            int value;
            if (handlerClass.isAnnotationPresent(QuestValueExec.class)) {
                QuestValueExec opcode = handlerClass.getAnnotation(QuestValueExec.class);
                value = opcode.value().getValue();
                var handler = handlerClass.getDeclaredConstructor().newInstance();
                if (value != 0) map.put(value, handler);
                for (var alias : opcode.aliases()) {
                    if (alias.getValue() != 0) map.put(alias.getValue(), handler);
                }
                return;
            } else if (handlerClass.isAnnotationPresent(QuestValueContent.class)) {
                QuestValueContent opcode = handlerClass.getAnnotation(QuestValueContent.class);
                value = opcode.value().getValue();
                var handler = handlerClass.getDeclaredConstructor().newInstance();
                if (value != 0) map.put(value, handler);
                for (var alias : opcode.aliases()) {
                    if (alias.getValue() != 0) map.put(alias.getValue(), handler);
                }
                return;
            } else if (handlerClass.isAnnotationPresent(QuestValueCond.class)) {
                QuestValueCond opcode = handlerClass.getAnnotation(QuestValueCond.class);
                value = opcode.value().getValue();
            } else {
                return;
            }

            if (value <= 0) {
                return;
            }

            map.put(value, handlerClass.getDeclaredConstructor().newInstance());
        } catch (Exception e) {
            Grasscutter.getLogger()
                    .warn("Unable to register handler {}.", handlerClass.getSimpleName(), e);
        }
    }

    // TODO make cleaner

    public boolean triggerCondition(
            Player owner,
            QuestData questData,
            QuestAcceptCondition condition,
            String paramStr,
            int... params) {
        BaseCondition handler = condHandlers.get(condition.getType().getValue());

        if (handler == null || questData == null) {
            Grasscutter.getLogger()
                    .debug(
                            "Could not trigger condition {} at {}",
                            condition.getType().getValue(),
                            questData);
            return false;
        }

        return handler.execute(owner, questData, condition, paramStr, params);
    }

    public boolean triggerContent(
            GameQuest quest, QuestContentCondition condition, String paramStr, int... params) {
        BaseContent handler = contHandlers.get(condition.getType().getValue());

        if (handler == null || quest.getQuestData() == null) {
            Grasscutter.getLogger()
                    .debug(
                            "Could not trigger content {} at {}",
                            condition.getType().getValue(),
                            quest.getQuestData());
            return false;
        }

        return handler.execute(quest, condition, paramStr, params);
    }

    static boolean isImmediatePersonalFinish(QuestExec type) {
        return switch (type) {
            case QUEST_EXEC_SET_QUEST_VAR, QUEST_EXEC_INC_QUEST_VAR, QUEST_EXEC_DEC_QUEST_VAR,
                    QUEST_EXEC_BATCH_SET_QUEST_VAR, QUEST_EXEC_RANDOM_QUEST_VAR,
                    QUEST_EXEC_RANDOM_CLOSED_QUEST_VAR, QUEST_EXEC_SET_QUEST_GLOBAL_VAR,
                    QUEST_EXEC_INC_QUEST_GLOBAL_VAR, QUEST_EXEC_DEC_QUEST_GLOBAL_VAR,
                    QUEST_EXEC_INIT_TIME_VAR, QUEST_EXEC_CLEAR_TIME_VAR,
                    QUEST_EXEC_ACTIVE_ITEM_GIVING, QUEST_EXEC_DEACTIVE_ITEM_GIVING,
                    QUEST_EXEC_DEL_PACK_ITEM, QUEST_EXEC_DEL_PACK_ITEM_BATCH,
                    QUEST_EXEC_DEL_ALL_SPECIFIC_PACK_ITEM,
                    QUEST_EXEC_SET_OPEN_STATE, QUEST_EXEC_SET_OPEN_STATE_V2,
                    QUEST_EXEC_BATCH_SET_OPEN_STATE, QUEST_EXEC_ADD_QUEST_PROGRESS,
                    QUEST_EXEC_SET_MAP_LAYER_UNLOCK_STATE, QUEST_EXEC_CHANGE_MAP_AREA_STATE,
                    QUEST_EXEC_SET_IS_FLYABLE, QUEST_EXEC_LOCK_POINT,
                    QUEST_EXEC_HIDE_SCENE_POINT, QUEST_EXEC_UNHIDE_SCENE_POINT,
                    QUEST_EXEC_UNLOCK_AREA, QUEST_EXEC_UNLOCK_PLAYER_WORLD_SCENE,
                    QUEST_EXEC_ADD_SCENE_TAG, QUEST_EXEC_DEL_SCENE_TAG,
                    QUEST_EXEC_START_BARGAIN, QUEST_EXEC_STOP_BARGAIN -> true;
            default -> false;
        };
    }

    boolean executeFinishActions(GameQuest quest, java.util.List<QuestExecParam> actions) {
        boolean succeeded = true;
        for (var action : actions) {
            var type = action.getType();
            if (type == null || type == QuestExec.QUEST_EXEC_UPDATE_PARENT_QUEST_REWARD_INDEX) continue;
            if (isImmediatePersonalFinish(type)) {
                if (succeeded) succeeded = executePersonalFinish(quest, action);
            } else {
                triggerExec(quest, action, action.getParam());
            }
        }
        return succeeded;
    }

    boolean executePersonalFinish(GameQuest quest, QuestExecParam action) {
        var handler = execHandlers.get(action.getType().getValue());
        if (handler == null) return false;
        try {
            return handler.execute(quest, action, action.getParam());
        } catch (RuntimeException failure) {
            Grasscutter.getLogger().warn("Quest {} finish action {} failed",
                    quest.getSubQuestId(), action.getType(), failure);
            return false;
        }
    }

    public void triggerExec(GameQuest quest, QuestExecParam execParam, String... params) {
        var type = execParam.getType();
        if (type == null) return;
        QuestExecHandler handler = execHandlers.get(type.getValue());

        if (handler == null || quest.getQuestData() == null) {
            Grasscutter.getLogger()
                    .debug("Could not trigger exec {} at {}", type, quest.getQuestData());
            return;
        }

        if (handler instanceof QuestSceneExec sceneAction) {
            var owner = quest.getOwner();
            var context = owner.worldContext();
            var phase = quest.getState();
            owner.getQuestManager().enqueue(() -> sceneAction.executeAsync(quest, context, phase, params)
                    .whenComplete((applied, failure) -> {
                        if (failure != null) {
                            Grasscutter.getLogger().warn("Quest {} world action {} failed", quest.getSubQuestId(), type, failure);
                        } else if (!applied) {
                            Grasscutter.getLogger().debug("Quest {} world action {} did not settle", quest.getSubQuestId(), type);
                        }
                    }));
            return;
        }

        var actionState = quest.getState();
        Runnable execute =
                () -> {
                    boolean executed =
                            handler instanceof ExecNotifyGroupLua notify
                                    ? notify.executeForState(quest, actionState, params)
                                    : handler.execute(quest, execParam, params);
                    if (!executed) {
                        Grasscutter.getLogger()
                                .debug(
                                        "Execute trigger failed for {} at {}.",
                                        type,
                                        quest.getQuestData());
                    }
                };
        // Completing a quest can settle the current dungeon in the same call.
        if (type == QuestExec.QUEST_EXEC_MODIFY_DUNGEON_EXIT_POINT) {
            execute.run();
        } else {
            quest.getOwner().getQuestManager().enqueue(execute);
        }
    }
}
