package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import java.util.ArrayList;
import java.util.List;

/** Locks party edits/switching for quest-controlled segments (#253). */
@QuestValueExec(
        value = QuestExec.QUEST_EXEC_LOCK_AVATAR_TEAM,
        aliases = {QuestExec.QUEST_EXEC_LOCK_AVATAR_TEAM_V2})
public final class ExecLockAvatarTeam extends QuestExecHandler {
    static List<Integer> parseAvatarIds(QuestExec type, String... paramStr) {
        if (paramStr == null || paramStr.length == 0) return List.of();
        int startIndex = type == QuestExec.QUEST_EXEC_LOCK_AVATAR_TEAM_V2 ? 1 : 0;
        var ids = new ArrayList<Integer>();
        for (int i = startIndex; i < paramStr.length; i++) {
            String raw = paramStr[i];
            if (raw == null || raw.isBlank()) continue;
            for (String token : raw.split(",")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty()) continue;
                try {
                    int id = Integer.parseInt(trimmed);
                    if (id > 0) ids.add(id);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return ids;
    }

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        var team = quest.getOwner().getTeamManager();
        if (team == null) return false;
        var type = condition != null ? condition.getType() : QuestExec.QUEST_EXEC_LOCK_AVATAR_TEAM;
        team.lockAvatarTeam(quest.getMainQuestId(), parseAvatarIds(type, paramStr));
        return true;
    }
}
