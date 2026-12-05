package emu.grasscutter.game.quest.exec;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.AmberFlightExamSupport;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import java.util.concurrent.CompletableFuture;

@QuestValueExec(QuestExec.QUEST_EXEC_REGISTER_DYNAMIC_GROUP)
public class ExecRegisterDynamicGroup extends QuestSceneExec {
    @Override
    public CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params) {
        if (params == null || params.length < 2) return CompletableFuture.completedFuture(false);
        final int sceneId, groupId;
        try {
            sceneId = Integer.parseInt(params[0]);
            groupId = Integer.parseInt(params[1]);
        } catch (NumberFormatException invalid) {
            return CompletableFuture.completedFuture(false);
        }
        if (groupId <= 0) return CompletableFuture.completedFuture(false);

        var owner = quest.getOwner();
        if (AmberFlightExamSupport.ownsGroup(quest, sceneId, groupId)) {
            if (context.world() != null && context.world().getHost() == owner
                    && owner.isCurrent(context) && quest.getState() == phase) {
                AmberFlightExamSupport.ensure(quest);
            }
            return CompletableFuture.completedFuture(false);
        }
        return applyToScene(quest, context, phase, sceneId,
                scene -> ExecRegisterDynamicGroupOnly.registerGroups(quest, scene, groupId));
    }
}
