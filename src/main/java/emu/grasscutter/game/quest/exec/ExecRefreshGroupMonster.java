package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import emu.grasscutter.server.threading.GameTaskQueues;

@QuestValueExec(QuestExec.QUEST_EXEC_REFRESH_GROUP_MONSTER)
public class ExecRefreshGroupMonster extends QuestExecHandler {

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        if (paramStr.length == 0) return false;
        final int groupId;
        try {
            groupId = Integer.parseInt(paramStr[0]);
        } catch (NumberFormatException invalid) {
            return false;
        }

        var owner = quest.getOwner();
        var context = owner.worldContext();
        var scene = context.scene();
        if (scene == null || context.world() == null || scene.getHost() != owner) return false;
        var phase = quest.getState();
        GameTaskQueues.WORLD.submit(context.world(), () -> {
            if (owner.isCurrent(context) && quest.getState() == phase && scene.getHost() == owner) {
                scene.getScriptManager().refreshGroupMonster(groupId);
            }
        });
        return true;
    }
}
