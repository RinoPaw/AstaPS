package emu.grasscutter.command.commands;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.content.ContentGameTimeTick;
import emu.grasscutter.game.quest.enums.*;
import java.util.*;

/** Earliest minute satisfying the authored clock expression, with non-clock alternatives available. */
final class QuestSkipTime {
    private record Window(int from, int to, int days) {}

    static OptionalLong earliest(QuestData quest, long startDay, long now) {
        if (quest == null || quest.getFinishCond() == null) return OptionalLong.of(now);
        var conditions = quest.getFinishCond();
        var logic = Objects.requireNonNullElse(quest.getFinishCondComb(), LogicType.LOGIC_NONE);
        if (logic == LogicType.LOGIC_NOT) return OptionalLong.of(now);
        if (conditions.size() < 2 && (logic == LogicType.LOGIC_A_AND_B_AND_ETCOR
                || logic == LogicType.LOGIC_A_OR_B_OR_ETCAND || logic == LogicType.LOGIC_A_AND_B_OR_ETCAND))
            return OptionalLong.empty();
        var windows = new Window[conditions.size()];
        var days = new TreeSet<Long>();
        long today = now / 1440;
        days.add(today);
        days.add(today + 1);
        var hours = new TreeSet<Integer>(List.of(0));
        boolean any = false;
        for (int i = 0; i < conditions.size(); i++) {
            var c = conditions.get(i);
            if (c == null || c.getType() != QuestContent.QUEST_CONTENT_GAME_TIME_TICK) continue;
            any = true;
            try {
                var range = c.getParamStr().split(",");
                int from = Integer.parseInt(range[0].trim()), to = Integer.parseInt(range[1].trim());
                int wait = c.getParam()[0];
                if (range.length != 2 || from < 0 || from > 23 || to < 0 || to > 24 || wait < 0)
                    throw new IllegalArgumentException();
                windows[i] = new Window(from, to, wait);
                hours.add(from);
                if (to < 24) hours.add(to);
                long threshold = startDay + wait;
                days.add(threshold);
                days.add(threshold + 1);
            } catch (RuntimeException badResource) {
                windows[i] = new Window(-1, -1, 0); // Cannot witness a malformed time predicate.
            }
        }
        if (!any || matches(windows, logic, startDay, now)) return OptionalLong.of(now);
        for (long day : days) for (int hour : hours) {
            long candidate = day * 1440 + hour * 60L;
            if (candidate > now && matches(windows, logic, startDay, candidate))
                return OptionalLong.of(candidate);
        }
        return OptionalLong.empty();
    }

    private static boolean matches(Window[] windows, LogicType logic, long startDay, long minute) {
        int[] state = new int[windows.length];
        int hour = (int) (minute % 1440 / 60);
        for (int i = 0; i < windows.length; i++) {
            var w = windows[i];
            state[i] = w == null || (w.from >= 0 &&
                    ContentGameTimeTick.matches(w.from, w.to, w.days, minute / 1440 - startDay, hour)) ? 1 : 0;
        }
        return LogicType.calculate(logic, state);
    }
}
