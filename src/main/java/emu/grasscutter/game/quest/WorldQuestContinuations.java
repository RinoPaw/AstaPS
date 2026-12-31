package emu.grasscutter.game.quest;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.MainQuestData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.enums.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reviewed non-root links where the flattened table points at finished quest zero. */
final class WorldQuestContinuations {
    private record Link(int main, int from, int to, int fromOrder, int toOrder,
                        boolean fromHidden, boolean toHidden) {}

    private static final Map<Integer, Link> LINKS = load();

    private WorldQuestContinuations() {}

    private static Map<Integer, Link> load() {
        var stream = WorldQuestContinuations.class.getResourceAsStream("/quests/continuations.tsv");
        if (stream == null) return Map.of();
        var result = new HashMap<Integer, Link>();
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var p = Arrays.stream(line.split("\\t", -1)).mapToInt(Integer::parseInt).toArray();
                if (p.length != 7 || p[0] <= 0 || p[1] <= 0 || p[2] <= 0 || p[3] >= p[4]
                        || p[5] < 0 || p[5] > 1 || p[6] < 0 || p[6] > 1)
                    throw new IllegalArgumentException(line);
                var link = new Link(p[0], p[1], p[2], p[3], p[4], p[5] == 1, p[6] == 1);
                if (result.putIfAbsent(link.from(), link) != null)
                    throw new IllegalArgumentException("Repeated predecessor " + link.from());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.copyOf(result);
    }

    static void afterEvent(QuestManager manager, QuestCond type, int[] params) {
        if (type != QuestCond.QUEST_COND_STATE_EQUAL || params.length < 2
                || params[1] != QuestState.QUEST_STATE_FINISHED.getValue()
                || !QuestManager.isQuestingActive()) return;
        var link = LINKS.get(params[0]);
        if (link != null) resume(manager, manager.getMainQuestById(link.main()), link);
    }

    static void onLogin(GameMainQuest parent) {
        if (!QuestManager.isQuestingActive() || parent.isFinished()) return;
        for (var quest : parent.getChildQuests().values()) {
            if (quest.getState() != QuestState.QUEST_STATE_FINISHED) continue;
            var link = LINKS.get(quest.getSubQuestId());
            if (link != null && resume(parent.getQuestManager(), parent, link)) return;
        }
    }

    private static boolean resume(QuestManager manager, GameMainQuest parent, Link link) {
        if (manager == null || parent == null || manager.getMainQuestById(link.main()) != parent
                || parent.getParentQuestId() != link.main() || parent.isFinished()
                || parent.getState() == ParentQuestState.PARENT_QUEST_STATE_FINISHED) return false;
        var data = GameData.getMainQuestDataMap().get(link.main());
        if (data == null || data.getType() != QuestType.WQ || data.getSubQuests() == null) return false;
        var before = parent.getChildQuestById(link.from());
        var after = parent.getChildQuestById(link.to());
        if (!matches(before, link.main(), link.fromOrder(), link.fromHidden())
                || !matches(after, link.main(), link.toOrder(), link.toHidden())
                || before.getState() != QuestState.QUEST_STATE_FINISHED
                || before.getQuestData().isFinishParent()
                || after.getState() != QuestState.QUEST_STATE_UNSTARTED
                || !waitsOnZero(after.getQuestData())) return false;

        boolean sawFrom = false;
        boolean sawTo = false;
        for (MainQuestData.SubQuestData row : data.getSubQuests()) {
            if (row == null) return false;
            var child = parent.getChildQuestById(row.getSubId());
            if (child == null || child.getQuestData() == null) return false;
            var config = child.getQuestData();
            if (config.getMainId() != link.main() || config.getOrder() != row.getOrder()) return false;
            if (child == before) {
                if (sawFrom) return false;
                sawFrom = true;
            } else if (child == after) {
                if (sawTo || (row.getAcceptCond() != null && !row.getAcceptCond().isEmpty()))
                    return false;
                sawTo = true;
            } else if (config.getOrder() >= link.fromOrder() && config.getOrder() <= link.toOrder()) {
                return false;
            }
            if (config.getOrder() >= link.toOrder()
                    && child.getState() != QuestState.QUEST_STATE_UNSTARTED) return false;
            if (!config.isHidden() && child.getState() == QuestState.QUEST_STATE_UNFINISHED)
                return false;
            if (explicitSuccessor(config, link.from())) return false;
        }
        if (!sawFrom || !sawTo) return false;
        return manager.addQuest(after.getQuestData()) == after;
    }

    private static boolean matches(GameQuest quest, int main, int order, boolean hidden) {
        if (quest == null) return false;
        var config = quest.getQuestData();
        return config != null && config == GameData.getQuestDataMap().get(quest.getSubQuestId())
                && config.getMainId() == main && config.getOrder() == order
                && config.isHidden() == hidden && config.getFinishCond() != null
                && !config.getFinishCond().isEmpty();
    }

    private static boolean waitsOnZero(QuestData data) {
        var conditions = data.getAcceptCond();
        if (conditions == null || conditions.size() != 1) return false;
        var only = conditions.getFirst();
        var rule = data.getAcceptCondComb();
        return (rule == null || rule == LogicType.LOGIC_NONE || rule == LogicType.LOGIC_OR
                || rule == LogicType.LOGIC_AND)
                && only != null && only.getType() == QuestCond.QUEST_COND_STATE_EQUAL
                && Arrays.equals(only.getParam(), new int[] {0, 3})
                && (only.getParamStr() == null || only.getParamStr().isEmpty());
    }

    private static boolean explicitSuccessor(QuestData data, int id) {
        if (data.getAcceptCond() == null) return false;
        for (var gate : data.getAcceptCond()) {
            if (gate == null || gate.getType() != QuestCond.QUEST_COND_STATE_EQUAL) continue;
            var p = gate.getParam();
            if (p != null && p.length >= 2 && p[0] == id && p[1] == 3) return true;
        }
        return false;
    }
}
