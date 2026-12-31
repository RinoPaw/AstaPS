package emu.grasscutter.game.quest.exec;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

/** Switches the active scene level tag from LevelTagExcelConfigData (#253). */
@QuestValueExec(QuestExec.QUEST_EXEC_CHANGE_SCENE_LEVEL_TAG)
public final class ExecChangeSceneLevelTag extends QuestExecHandler {
    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        if (paramStr == null || paramStr.length == 0 || paramStr[0] == null) {
            return false;
        }
        final int levelTagId;
        try {
            levelTagId = Integer.parseInt(paramStr[0].trim());
        } catch (NumberFormatException ignored) {
            Grasscutter.getLogger()
                    .warn(
                            "[quest-level-tag] invalid CHANGE_SCENE_LEVEL_TAG param for sub={}: {}",
                            quest.getSubQuestId(),
                            paramStr[0]);
            return false;
        }
        if (levelTagId <= 0) return false;

        var progress = quest.getOwner().getProgressManager();
        return progress != null && progress.changeSceneLevelTag(levelTagId);
    }
}
