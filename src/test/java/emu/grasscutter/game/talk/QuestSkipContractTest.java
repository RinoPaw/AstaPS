package emu.grasscutter.game.talk;

import static org.junit.jupiter.api.Assertions.*;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.TalkConfigData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameMainQuest;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
class QuestSkipContractTest {
    @Test void vetoThenRetryCompletesExactlyOneActualOwnerAndThreeNormalEvents() {
        var player = new Player();
        var other = new GameMainQuest(player, 5018) { public void save() {} };
        var actual = new GameMainQuest(player, 5007) { public void save() {} };
        player.getQuestManager().getMainQuests().put(5018, other);
        player.getQuestManager().getMainQuests().put(5007, actual);
        var data = new TalkConfigData();
        data.setId(500712); data.setQuestId(5007);
        data.setFinishExec(List.of(new TalkConfigData.TalkExecParam()));
        var before = GameData.getTalkConfigDataMap().put(500712, data);
        try {
            var events = new ArrayList<String>();
            var admitted = new boolean[]{false};
            var tm = new TalkManager(player, e -> {
                events.add("veto:" + e.getTalkId()); return admitted[0];
            }, (d,e) -> events.add("exec"), (t,id) -> events.add(t.toString()));
            assertNull(tm.prepareQuestSkipTalk(500712));
            assertEquals(List.of("veto:500712"), events);
            assertTrue(actual.getTalks().isEmpty());
            admitted[0] = true;
            try (var prepared = tm.prepareQuestSkipTalk(500712)) {
                tm.triggerTalkAction(500712, 17); // real packet overlaps skip, must not duplicate
                prepared.run(); prepared.run();
            }
            try (var replay = tm.prepareQuestSkipTalk(500712)) { replay.run(); }
            assertEquals(List.of("veto:500712", "veto:500712", "exec",
                    "QUEST_CONTENT_COMPLETE_ANY_TALK", "QUEST_CONTENT_COMPLETE_TALK",
                    "QUEST_COND_COMPLETE_TALK"), events);
            assertTrue(actual.getTalks().containsKey(500712));
            assertTrue(other.getTalks().isEmpty());
        } finally {
            if (before == null) GameData.getTalkConfigDataMap().remove(500712);
            else GameData.getTalkConfigDataMap().put(500712,before);
        }
    }
}
