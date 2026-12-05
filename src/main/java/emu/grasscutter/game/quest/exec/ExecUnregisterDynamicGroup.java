package emu.grasscutter.game.quest.exec;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import java.util.concurrent.CompletableFuture;

@QuestValueExec(QuestExec.QUEST_EXEC_UNREGISTER_DYNAMIC_GROUP)
public class ExecUnregisterDynamicGroup extends QuestSceneExec {

    @Override
    public CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params) {
        // Native actions may omit the unused second flag, including MQ18000 cleanup.
        int groupId = parseGroupId(params);
        var scene = context.scene();
        if (groupId <= 0 || scene == null) return CompletableFuture.completedFuture(false);

        return applyToScene(quest, context, phase, scene.getId(), target -> {
            if (target != scene || !scene.unregisterDynamicGroup(groupId)) return null;
            return () -> {
                var parent = quest.getMainQuest();
                if (parent.getQuestGroupSuites()
                        .removeIf(suite -> suite.getGroup() == groupId && suite.getScene() == scene.getId())) {
                    parent.save();
                }
                return true;
            };
        });
    }

    static int parseGroupId(String... params) {
        if (params == null || params.length == 0) return 0;
        try {
            int id = Integer.parseInt(params[0]);
            return id > 0 ? id : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
