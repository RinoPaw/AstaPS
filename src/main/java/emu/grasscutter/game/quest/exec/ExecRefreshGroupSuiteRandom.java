package emu.grasscutter.game.quest.exec;

import static emu.grasscutter.utils.Utils.random;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import java.util.StringJoiner;

@QuestValueExec(QuestExec.QUEST_EXEC_REFRESH_GROUP_SUITE_RANDOM)
public class ExecRefreshGroupSuiteRandom extends QuestExecHandler {
    private final ExecRefreshGroupSuite refresh = new ExecRefreshGroupSuite();

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... params) {
        if (params == null || params.length < 2 || params[0] == null || params[1] == null)
            return false;

        // Resolve each choice once, before dispatch. An invalid alternative must not
        // cause intermittent failures depending on which suite was drawn.
        var selected = new StringJoiner(";");
        try {
            for (String entry : params[1].split(";", -1)) {
                String[] fields = entry.split(",", -1);
                if (fields.length < 2) return false;
                int group = Integer.parseInt(fields[0].trim());
                if (group <= 0) return false;
                int[] suites = new int[fields.length - 1];
                for (int i = 0; i < suites.length; i++) {
                    suites[i] = Integer.parseInt(fields[i + 1].trim());
                    if (suites[i] < 0) return false;
                }
                selected.add(group + "," + suites[random.nextInt(suites.length)]);
            }
        } catch (NumberFormatException e) {
            return false;
        }

        // Use the same readiness, stale-quest checks and visibility pin as fixed suites.
        return refresh.execute(quest, condition, params[0].trim(), selected.toString());
    }
}
