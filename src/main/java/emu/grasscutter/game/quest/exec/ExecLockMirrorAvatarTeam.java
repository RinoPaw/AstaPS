package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import java.util.ArrayList;
import java.util.List;

/**
 * Locks a mirror (quest-controlled trial) avatar team, selecting the Traveler branch matching the
 * player's main character when semicolon-separated branches are provided (#253).
 */
@QuestValueExec(
        value = QuestExec.QUEST_EXEC_LOCK_MIRROR_AVATAR_TEAM,
        aliases = {QuestExec.QUEST_EXEC_LOCK_DUNGEON_MIRROR_AVATAR_TEAM})
public final class ExecLockMirrorAvatarTeam extends QuestExecHandler {
    private static final int FEMALE_TRAVELER_ID = 10000007;

    static List<Integer> parseMirrorTrialIds(String spec, int mainCharacterId) {
        if (spec == null || spec.isBlank()) return List.of();
        String[] branches = spec.split(";");
        String chosen =
                branches.length > 1 && mainCharacterId == FEMALE_TRAVELER_ID
                        ? branches[1]
                        : branches[0];
        var ids = new ArrayList<Integer>();
        for (String token : chosen.split(",")) {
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

        String spec = paramStr != null && paramStr.length > 0 ? paramStr[0] : "";
        var trialIds = parseMirrorTrialIds(spec, player.getMainCharacterId());
        return team.lockMirrorAvatarTeam(quest.getMainQuestId(), trialIds);
    }
}
