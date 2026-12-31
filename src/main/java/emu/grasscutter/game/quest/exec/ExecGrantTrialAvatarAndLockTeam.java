package emu.grasscutter.game.quest.exec;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import java.util.ArrayList;
import java.util.List;

/** Grants one or more quest trial avatars and locks party switching until unlocked (#253). */
@QuestValueExec(
        value = QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM,
        aliases = {
            QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_BATCH_AND_LOCK_TEAM,
            QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM_V2,
            QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_BATCH_AND_LOCK_TEAM_V2
        })
public final class ExecGrantTrialAvatarAndLockTeam extends QuestExecHandler {
    static List<Integer> parseTrialAvatarIds(QuestExec type, String... paramStr) {
        if (paramStr == null || paramStr.length == 0) return List.of();
        boolean v2 =
                type == QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM_V2
                        || type == QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_BATCH_AND_LOCK_TEAM_V2;
        int idx = v2 ? 1 : 0;
        if (idx >= paramStr.length || paramStr[idx] == null || paramStr[idx].isBlank()) {
            return List.of();
        }
        var ids = new ArrayList<Integer>();
        for (String token : paramStr[idx].split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) continue;
            try {
                int id = Integer.parseInt(trimmed);
                if (id > 0) ids.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... paramStr) {
        var player = quest.getOwner();
        var team = player.getTeamManager();
        if (team == null) return false;

        var type =
                condition != null
                        ? condition.getType()
                        : QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM;
        var trialIds = parseTrialAvatarIds(type, paramStr);
        if (trialIds.isEmpty()) {
            team.lockAvatarTeam(quest.getMainQuestId(), List.of());
            return true;
        }

        try {
            boolean keepOwned =
                    type == QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM
                            || type == QuestExec.QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM_V2;
            return team.grantQuestTrialAvatarsAndLockTeam(
                    quest.getMainQuestId(), trialIds, keepOwned, false);
        } catch (RuntimeException exception) {
            Grasscutter.getLogger()
                    .warn(
                            "[quest-team] failed to grant trial avatar(s) {} for sub={}",
                            trialIds,
                            quest.getSubQuestId(),
                            exception);
            return false;
        }
    }
}
