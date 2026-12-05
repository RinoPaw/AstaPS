package emu.grasscutter.game.quest.exec;

import static emu.grasscutter.utils.Utils.random;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestValueExec;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;

@QuestValueExec(QuestExec.QUEST_EXEC_REFRESH_GROUP_SUITE_RANDOM)
public class ExecRefreshGroupSuiteRandom extends ExecRefreshGroupSuite {
    @Override
    public CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params) {
        if (params == null || params.length < 2) return CompletableFuture.completedFuture(false);
        var suites = new StringJoiner(";");
        for (String candidate : params[1].split(";")) {
            var options = candidate.split(",");
            if (options.length > 1) {
                suites.add(options[0] + "," + options[random.nextInt(1, options.length)]);
            }
        }
        return suites.length() == 0 ? CompletableFuture.completedFuture(true)
                : super.executeAsync(quest, context, phase, params[0], suites.toString());
    }
}
