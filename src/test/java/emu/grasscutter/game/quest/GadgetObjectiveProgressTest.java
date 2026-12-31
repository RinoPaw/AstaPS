package emu.grasscutter.game.quest;

import static emu.grasscutter.game.quest.enums.QuestContent.QUEST_CONTENT_INTERACT_GADGET;
import static org.junit.jupiter.api.Assertions.*;

import com.mongodb.client.MongoClients;
import dev.morphia.Morphia;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.database.MorphiaDocuments;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.utils.JsonUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class GadgetObjectiveProgressTest {
    private final QuestSystem system = new QuestSystem(null);

    private GameQuest quest(int count) {
        var parent = new GameMainQuest(new TestWorld.TestPlayer(), 990501) {
            @Override public void save() {}
        };
        String row = "{type:'QUEST_CONTENT_INTERACT_GADGET',param:[123],count:" + count + "}";
        String json = "{mainId:990501,subId:99050101,finishCond:[" + row + ","
                + row.replace("count:" + count, "count:2") + "],failCond:[" + row + "]}";
        var quest = new GameQuest(parent, JsonUtils.decode(json, QuestData.class));
        parent.getChildQuests().put(quest.getSubQuestId(), quest);
        quest.setState(QuestState.QUEST_STATE_UNFINISHED);
        return quest;
    }

    private boolean hit(GameQuest quest, boolean fail, int... ids) {
        var data = quest.getQuestData();
        return GameMainQuest.updateContentProgress(
                system, quest, fail ? data.getFailCond() : data.getFinishCond(),
                fail ? quest.getFailProgressList() : quest.getFinishProgressList(),
                QUEST_CONTENT_INTERACT_GADGET, "", ids);
    }

    @Test
    void partialMatchesRequestSaveButOnlyCompletedSlotsLatch() {
        var q = quest(3);
        assertFalse(hit(q, false, 321));
        assertTrue(hit(q, false, 123));
        assertArrayEquals(new int[] {0, 0}, q.getFinishProgressList());
        assertTrue(hit(q, false, 123));
        assertArrayEquals(new int[] {0, 1}, q.getFinishProgressList());
        assertTrue(hit(q, true, 123));
        assertArrayEquals(new int[] {0}, q.getFailProgressList());
        assertTrue(hit(q, false, 123));
        assertArrayEquals(new int[] {1, 1}, q.getFinishProgressList());
        assertFalse(hit(q, false, 123));
    }

    @Test
    void rewindDiscardsPartialCountsOnBothSides() {
        var q = quest(2);
        hit(q, false, 123);
        hit(q, true, 123);
        assertTrue(q.clearProgress(false));
        q.setState(QuestState.QUEST_STATE_UNFINISHED);
        hit(q, false, 123);
        hit(q, true, 123);
        assertArrayEquals(new int[] {0, 0}, q.getFinishProgressList());
        assertArrayEquals(new int[] {0}, q.getFailProgressList());
        hit(q, true, 123);
        assertArrayEquals(new int[] {1}, q.getFailProgressList());
    }

    @Test
    void replacingTheTargetOrChangingSlotCountDoesNotReusePartialProgress() {
        var q = quest(3);
        hit(q, false, 123);
        hit(q, false, 123);
        String row = "{type:'QUEST_CONTENT_INTERACT_GADGET',param:[456],count:3}";
        q.setConfig(JsonUtils.decode("{mainId:990501,subId:99050101,finishCond:[" + row + ","
                + row + "],failCond:[]}", QuestData.class));
        hit(q, false, 456);
        assertEquals(0, q.getFinishProgressList()[0]);
        q.setConfig(JsonUtils.decode("{mainId:990501,subId:99050101,finishCond:[" + row
                + "],failCond:[]}", QuestData.class));
        hit(q, false, 456);
        hit(q, false, 456);
        assertEquals(0, q.getFinishProgressList()[0]);
        hit(q, false, 456);
        assertEquals(1, q.getFinishProgressList()[0]);
    }

    @Test
    void partialCountsSurviveBsonReload() {
        var q = quest(3);
        hit(q, false, 123);
        try (var client = MongoClients.create("mongodb://127.0.0.1:1")) {
            var store = Morphia.createDatastore(client, "test");
            var document = MorphiaDocuments.toDocument(store, q);
            var restored = MorphiaDocuments.fromDocument(store, GameQuest.class, document);
            restored.setMainQuest(q.getMainQuest());
            restored.setConfig(q.getQuestData());
            hit(restored, false, 123);
            assertArrayEquals(new int[] {0, 1}, restored.getFinishProgressList());
            hit(restored, false, 123);
            assertArrayEquals(new int[] {1, 1}, restored.getFinishProgressList());
        }
    }

    @Test
    void defaultAndSingleCountsStillLatchOnFirstMatch() {
        for (int count : new int[] {0, 1}) {
            var q = quest(count);
            assertFalse(hit(q, false));
            assertTrue(hit(q, false, 123));
            assertArrayEquals(new int[] {1, 0}, q.getFinishProgressList());
        }
    }
}
