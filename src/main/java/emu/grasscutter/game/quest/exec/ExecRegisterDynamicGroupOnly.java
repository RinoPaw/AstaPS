package emu.grasscutter.game.quest.exec;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestGroupSuite;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.Scene;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/** Register the resource's dynamic groups in the quest owner's current scene. */
@QuestValueExec(QuestExec.QUEST_EXEC_REGISTER_DYNAMIC_GROUP_ONLY)
public final class ExecRegisterDynamicGroupOnly extends QuestSceneExec {
    @Override
    public CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params) {
        int[] groups = parseGroupIds(params);
        var scene = context.scene();
        if (groups.length == 0 || scene == null) return CompletableFuture.completedFuture(false);

        return applyToScene(quest, context, phase, scene.getId(),
                target -> target == scene ? registerGroups(quest, target, groups) : null);
    }

    static int[] parseGroupIds(String... params) {
        if (params == null || params.length != 1 || params[0] == null) return new int[0];
        try {
            var ids =
                    Arrays.stream(params[0].split(",", -1))
                            .map(String::trim)
                            .mapToInt(Integer::parseInt)
                            .distinct()
                            .toArray();
            return Arrays.stream(ids).allMatch(id -> id > 0) ? ids : new int[0];
        } catch (NumberFormatException ignored) {
            return new int[0];
        }
    }

    static BooleanSupplier registerGroups(GameQuest quest, Scene scene, int... groups) {
        var registered = new ArrayList<QuestGroupSuite>();
        for (int group : groups) {
            int initialSuite = scene.loadDynamicGroup(group);
            if (initialSuite < 0) continue;
            registered.add(QuestGroupSuite.of()
                    .scene(scene.getId()).group(group).suite(initialSuite).build());
        }
        if (registered.isEmpty()) return null;

        return () -> {
            var parent = quest.getMainQuest();
            boolean changed = false;
            for (var suite : registered) changed |= parent.rememberRegisteredGroup(suite);
            if (changed) parent.save();
            return registered.size() == groups.length;
        };
    }
}
