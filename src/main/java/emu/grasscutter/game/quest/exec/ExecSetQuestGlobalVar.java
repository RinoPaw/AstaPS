package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

@QuestValueExec(QuestExec.QUEST_EXEC_SET_QUEST_GLOBAL_VAR)
public class ExecSetQuestGlobalVar extends QuestExecHandler {
    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        if (paramStr == null || paramStr.length < 2 || paramStr[0] == null || paramStr[1] == null)
            return false;
        String[] keys = paramStr[0].split(",", -1);
        String[] values = paramStr[1].split(",", -1);
        if (keys.length != values.length) return false;

        // A write publishes quest events. Parse the entire batch before the first write.
        int[] ids = new int[keys.length];
        int[] numbers = new int[keys.length];
        try {
            for (int i = 0; i < keys.length; i++) {
                ids[i] = Integer.parseInt(keys[i].trim());
                numbers[i] = Integer.parseInt(values[i].trim());
            }
        } catch (NumberFormatException e) {
            return false;
        }
        var manager = quest.getOwner().getQuestManager();
        for (int i = 0; i < ids.length; i++) {
            manager.setQuestGlobalVarValue(ids[i], numbers[i]);
        }
        return true;
    }
}
