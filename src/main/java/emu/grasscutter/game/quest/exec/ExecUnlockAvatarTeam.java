package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

/** Unlocks party edits/switching after a quest-locked segment (#253). */
@QuestValueExec(
        value = QuestExec.QUEST_EXEC_UNLOCK_AVATAR_TEAM,
        aliases = {QuestExec.QUEST_EXEC_UNLOCK_AVATAR_TEAM_V2})
public final class ExecUnlockAvatarTeam extends QuestExecHandler {
    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        var team = quest.getOwner().getTeamManager();
        if (team == null) return false;
        team.unlockAvatarTeamForQuest(quest.getMainQuestId());
        return true;
    }
}
