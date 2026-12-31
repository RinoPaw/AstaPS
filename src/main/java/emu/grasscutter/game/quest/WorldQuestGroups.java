package emu.grasscutter.game.quest;

import static java.util.Map.entry;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.enums.*;
import emu.grasscutter.game.world.Scene;
import java.util.Arrays;
import java.util.Map;

/**
 * These world quests wait for a signal from a dynamic group and remove it on completion,
 * but have no begin action that loads it. Each route was checked against the scene's block
 * index and the group's AddQuestProgress call. Never infer a group from the signal's spelling.
 */
public final class WorldQuestGroups {
    private WorldQuestGroups() {}

    private record Route(int main, int order, int scene, int group, String signal) {}

    private static final Map<Integer, Route> ROUTES = Map.ofEntries(
            entry(4112005, new Route(41120, 7, 3, 133003604, "133003604")),
            entry(4112207, new Route(41122, 10, 3, 133003608, "133003608")),
            entry(7103725, new Route(71037, 14, 6, 166001522, "166001522")),
            entry(7104110, new Route(71041, 11, 6, 166001084, "166001084")),
            entry(7104505, new Route(71045, 8, 6, 166001059, "166001059")),
            entry(7105105, new Route(71051, 4, 6, 166001071, "166001071")),
            entry(7106303, new Route(71063, 3, 3, 133106430, "7106303finish")),
            entry(7217002, new Route(72170, 3, 3, 133212194, "13321219401")),
            entry(7217101, new Route(72171, 1, 3, 133220215, "13322021501")),
            entry(7223206, new Route(72232, 6, 3, 133212596, "7223206")),
            entry(7227619, new Route(72276, 5, 7, 177001001, "7227619")),
            entry(7270101, new Route(72701, 1, 3, 133220250, "133220250")),
            entry(7270201, new Route(72702, 1, 3, 133220155, "133220155")),
            entry(7270501, new Route(72705, 1, 3, 133220251, "133220251")),
            entry(7270601, new Route(72706, 1, 3, 133213051, "133213051")),
            entry(7270701, new Route(72707, 1, 3, 133213192, "133213192")),
            entry(7270801, new Route(72708, 1, 3, 133213196, "133213196")),
            entry(7270901, new Route(72709, 1, 3, 133212198, "133212198")),
            entry(7271001, new Route(72710, 1, 3, 133212199, "133212199")),
            entry(7305502, new Route(73055, 2, 3, 133308008, "WQ7305502")),
            entry(7310408, new Route(73104, 10, 3, 133304147, "Q7310408")),
            entry(7310902, new Route(73109, 2, 3, 133302225, "Q7310902")),
            entry(7328205, new Route(73282, 5, 3, 133307093, "Q7328205")),
            entry(7366301, new Route(73663, 1, 3, 133302212, "133302212")),
            entry(7366401, new Route(73664, 1, 3, 133302213, "133302213")),
            entry(7366501, new Route(73665, 1, 3, 133304192, "133304192")),
            entry(7366601, new Route(73666, 1, 3, 133304193, "133304193")),
            entry(7366701, new Route(73667, 1, 3, 133304194, "133304194")),
            entry(7366801, new Route(73668, 1, 3, 133303239, "133303239")),
            entry(7366901, new Route(73669, 1, 3, 133303258, "133303258")),
            entry(7367001, new Route(73670, 1, 3, 133303264, "133303264")),
            entry(7367101, new Route(73671, 1, 3, 133301212, "133301212")),
            entry(7367201, new Route(73672, 1, 3, 133301213, "133301213")),
            entry(7380101, new Route(73801, 1, 3, 133304233, "7380101_open")),
            entry(7380107, new Route(73801, 7, 3, 133304235, "7380101")),
            entry(7902103, new Route(79021, 5, 9, 199002008, "7902103finished")),
            entry(7902104, new Route(79021, 6, 9, 199002012, "7902104finished")),
            entry(7902109, new Route(79021, 11, 9, 199002014, "7902109finished")),
            entry(7902110, new Route(79021, 12, 9, 199002015, "7902110finished")),
            entry(7902115, new Route(79021, 18, 9, 199001016, "7902115finished")),
            entry(7902116, new Route(79021, 19, 9, 199001050, "7902116finished")),
            entry(7902121, new Route(79021, 2, 9, 199002046, "7902121finished")));

    public static void onSceneEntered(Player player, Scene scene) {
        if (!QuestManager.isQuestingActive() || scene == null || player == null
                || player.getScene() != scene || player != scene.getHost()) return;
        var manager = player.getQuestManager();
        ROUTES.forEach((id, route) -> {
            if (route.scene != scene.getId()) return;
            var parent = manager.getMainQuestById(route.main);
            if (parent == null || parent.isFinished()) return;
            var child = parent.getChildQuestById(id);
            if (child != null) onStart(child);
        });
    }

    static void onStart(GameQuest quest) {
        var route = ROUTES.get(quest.getSubQuestId());
        if (route == null || quest.getState() != QuestState.QUEST_STATE_UNFINISHED
                || !QuestManager.isQuestingActive()) return;
        var owner = quest.getOwner();
        var scene = owner == null ? null : owner.getScene();
        if (scene == null || scene.getId() != route.scene || owner != scene.getHost()) return;
        var scripts = scene.getScriptManager();
        if (scripts.isDestroyed()) return;
        // Run on the scene scheduler, including when initialization finishes on another thread.
        Runnable enqueue = () -> scene.getScheduler().scheduleDelayedTask(
                () -> activate(scene, quest, route), 1);
        if (scripts.isInit()) enqueue.run();
        else scripts.whenInitialized(ready -> {
            if (ready) enqueue.run();
        });
    }

    static boolean matches(QuestData data) {
        if (data == null) return false;
        var route = ROUTES.get(data.getId());
        if (route == null || data.getMainId() != route.main || data.getOrder() != route.order
                || data.getGuide() == null || data.getGuide().getGuideScene() != route.scene
                || data.getBeginExec() == null || !data.getBeginExec().isEmpty()
                || data.getFailExec() == null || !data.getFailExec().isEmpty()
                || data.getFailCond() == null || !data.getFailCond().isEmpty()
                || data.getFinishCondComb() != LogicType.LOGIC_NONE
                || data.getFinishCond() == null || data.getFinishCond().size() != 1
                || data.getFinishExec() == null || data.getFinishExec().size() != 1) return false;
        var goal = data.getFinishCond().getFirst();
        var action = data.getFinishExec().getFirst();
        if (goal == null || goal.getType() != QuestContent.QUEST_CONTENT_LUA_NOTIFY
                || !route.signal.equals(goal.getParamStr()) || goal.getCount() != 1
                || !Arrays.equals(goal.getParam(), new int[] {0, 0})
                || action == null || action.getType() != QuestExec.QUEST_EXEC_UNREGISTER_DYNAMIC_GROUP)
            return false;
        String group = Integer.toString(route.group);
        return Arrays.equals(action.getParam(), new String[] {group})
                || Arrays.equals(action.getParam(), new String[] {group, "0"});
    }

    private static void activate(Scene scene, GameQuest quest, Route route) {
        var scripts = scene.getScriptManager();
        var parent = quest.getMainQuest();
        var owner = scene.getHost();
        if (!QuestManager.isQuestingActive() || !scripts.isInit() || scripts.isDestroyed()
                || owner == null || owner.getScene() != scene || !scene.getPlayers().contains(owner)
                || parent == null || parent.getOwner() != owner || parent.isFinished()
                || parent.getState() != ParentQuestState.PARENT_QUEST_STATE_NONE
                || owner.getQuestManager().getMainQuestById(route.main) != parent
                || parent.getChildQuestById(quest.getSubQuestId()) != quest
                || quest.getState() != QuestState.QUEST_STATE_UNFINISHED
                || !matches(quest.getQuestData())) return;
        var definition = GameData.getMainQuestDataMap().get(route.main);
        if (definition == null || definition.getType() != QuestType.WQ) return;
        if (scene.getLoadedGroups().stream().anyMatch(g -> g.id == route.group)) return;
        // Each entrant can restore a suite. A pending guest restore must also take priority.
        for (var member : scene.getPlayers()) {
            var manager = member.getQuestManager();
            if (manager != null && manager.getSceneGroupSuite(route.scene).stream()
                    .anyMatch(s -> s.getGroup() == route.group)) return;
        }

        // getGroupById can load a group as a side effect. Check its metadata first.
        for (var block : scripts.getBlocks().values()) {
            scene.loadBlock(block);
            if (block.groups == null) continue;
            var group = block.groups.get(route.group);
            if (group == null) continue;
            if (group.dynamic_load && group.id == route.group) {
                // The active step owns this load. Avoid saving a synthetic suite that could reset
                // a partially completed fight or outlive a rewind.
                scene.loadDynamicGroup(route.group);
            }
            return;
        }
    }
}
