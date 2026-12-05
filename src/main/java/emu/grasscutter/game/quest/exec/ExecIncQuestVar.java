package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

@QuestValueExec(QuestExec.QUEST_EXEC_INC_QUEST_VAR)
public class ExecIncQuestVar extends QuestExecHandler {
    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        if (paramStr == null || paramStr.length != 2) return false;
        int index = Integer.parseInt(paramStr[0]);
        var main = quest.getMainQuest();
        if (!main.hasQuestVarSlot(index)) return false;
        main.incQuestVar(index, Integer.parseInt(paramStr[1]));
        return true;
    }
}
