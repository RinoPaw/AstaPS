package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

@QuestValueExec(QuestExec.QUEST_EXEC_UNREGISTER_DYNAMIC_GROUP)
public class ExecUnregisterDynamicGroup extends QuestExecHandler {

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        // Flags following the first field do not contain group IDs.
        if (paramStr == null || paramStr.length == 0 || quest == null || quest.getOwner() == null)
            return false;
        int[] groups = ExecRegisterDynamicGroupOnly.parseGroupIds(paramStr[0]);
        var scene = quest.getOwner().getScene();
        if (groups.length == 0 || scene == null) return false;

        var parent = quest.getMainQuest();
        var saved = parent.getQuestGroupSuites();
        boolean success = true;
        boolean changed = false;
        for (int group : groups) {
            if (!scene.unregisterDynamicGroup(group)) {
                success = false;
                continue;
            }
            if (saved != null) {
                synchronized (saved) {
                    changed |= saved.removeIf(entry -> entry != null
                            && entry.getScene() == scene.getId() && entry.getGroup() == group);
                }
            }
        }
        if (changed) parent.save();
        return success;
    }
}
