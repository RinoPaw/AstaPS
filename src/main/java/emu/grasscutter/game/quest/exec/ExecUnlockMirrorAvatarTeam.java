package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;

/** Unlocks a mirror avatar team and retires any trial avatars owned by the parent quest (#253). */
@QuestValueExec(
        value = QuestExec.QUEST_EXEC_UNLOCK_MIRROR_AVATAR_TEAM,
        aliases = {QuestExec.QUEST_EXEC_UNLOCK_DUNGEON_MIRROR_AVATAR_TEAM})
public final class ExecUnlockMirrorAvatarTeam extends QuestExecHandler {
    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        var team = quest.getOwner().getTeamManager();
        if (team == null) return false;
        team.unlockMirrorAvatarTeam(quest.getMainQuestId());
        return true;
    }
}
