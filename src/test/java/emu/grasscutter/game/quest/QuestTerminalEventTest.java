package emu.grasscutter.game.quest;

import static emu.grasscutter.game.quest.enums.QuestContent.QUEST_CONTENT_COMPLETE_TALK;
import static emu.grasscutter.game.quest.enums.QuestState.*;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.systems.TestPlayers;
import emu.grasscutter.server.game.GameServer;
import emu.grasscutter.utils.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class QuestTerminalEventTest {
    private final List<Integer> finished = new ArrayList<>();
    private boolean closed;
    private GameMainQuest parent;
    private int failures;

    @BeforeEach
    void setup() throws Exception {
        var server = TestPlayers.server();
        var field = GameServer.class.getDeclaredField("questSystem");
        field.setAccessible(true);
        field.set(server, new QuestSystem(server));
        parent = new GameMainQuest(new TestPlayers.TestPlayer(server, 42), 990501) {
            @Override public void save() {}
            @Override public boolean isFinished() { return closed; }
        };
    }

    private GameQuest child(int id, int order, boolean terminal, Runnable effect) {
        String json = "{mainId:990501,subId:" + id + ",order:" + order + ",finishParent:" + terminal
                + ",finishCond:[{type:'QUEST_CONTENT_COMPLETE_TALK',param:[123]}],"
                + "failCond:[],failExec:[]}";
        var q = new GameQuest(parent, JsonUtils.decode(json, QuestData.class)) {
            @Override public void finish() {
                finished.add(getSubQuestId());
                setState(QUEST_STATE_FINISHED);
                if (terminal) closed = true;
                effect.run();
            }

            @Override public void triggerStateEvents() { failures++; }
        };
        q.setState(QUEST_STATE_UNFINISHED);
        parent.getChildQuests().put(id, q);
        return q;
    }

    @Test
    void normalSiblingsSettleInOrderBeforeAnyParentCloser() {
        child(16, 1, true, () -> {});
        child(18, 3, false, () -> {});
        child(19, 2, false, () -> {});
        child(20, 2, false, () -> {});
        child(21, 4, true, () -> {});
        parent.tryFinishSubQuests(QUEST_CONTENT_COMPLETE_TALK, "", 123);
        assertEquals(List.of(19, 20, 18, 16), finished);
    }

    @Test
    void siblingCancelledDuringDispatchDoesNotReceiveTheStaleEvent() {
        var cancelled = child(17, 2, false, () -> {});
        child(16, 1, false, () -> cancelled.setState(QUEST_STATE_UNSTARTED));
        parent.tryFinishSubQuests(QUEST_CONTENT_COMPLETE_TALK, "", 123);
        assertEquals(List.of(16), finished);
        assertEquals(0, cancelled.getFinishProgressList()[0]);
    }

    @Test
    void failureEffectsRunOnceAndCannotOverwriteSuccess() {
        var q = child(16, 1, false, () -> {});
        q.fail();
        q.fail();
        assertEquals(QUEST_STATE_FAILED, q.getState());
        assertEquals(1, failures);
        q.setState(QUEST_STATE_FINISHED);
        q.fail();
        assertEquals(QUEST_STATE_FINISHED, q.getState());
        assertEquals(1, failures);
    }
}
