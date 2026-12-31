package emu.grasscutter.data.excels.quest;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.data.binout.MainQuestData.SubQuestData;
import emu.grasscutter.game.quest.content.ContentCompleteTalk;
import emu.grasscutter.game.quest.enums.QuestContent;
import java.util.List;
import org.junit.jupiter.api.Test;

final class MissingQuestObjectiveTest {
    private final Gson gson = new Gson();
    private static final String TALK = "{type:'QUEST_CONTENT_COMPLETE_TALK',param:[4207,0]}";

    private QuestData excel(String conditions) {
        return gson.fromJson("{mainId:42,subId:4208,order:2,finishCond:[" + conditions
                + "],acceptCond:[],failCond:[],finishExec:[]}", QuestData.class);
    }

    private SubQuestData chapter(String conditions) {
        return gson.fromJson("{mainId:42,subId:4208,order:2,finishCond:[" + conditions + "]}",
                SubQuestData.class);
    }

    @Test
    void chapterTalkBecomesAnEventObjectiveNotAnAutomaticCompletion() {
        var quest = excel("");
        quest.applyFrom(chapter(TALK));
        quest.applyFrom(chapter(TALK));
        assertEquals(1, quest.getFinishCond().size());
        var condition = quest.getFinishCond().getFirst();
        assertEquals(QuestContent.QUEST_CONTENT_COMPLETE_TALK, condition.getType());
        var handler = new ContentCompleteTalk();
        assertFalse(handler.execute(null, condition, "", 4208));
        assertTrue(handler.execute(null, condition, "", 4207));
    }

    @Test
    void preservesStringKeysAndCounts() {
        var quest = excel("");
        quest.applyFrom(chapter("{type:'QUEST_CONTENT_LUA_NOTIFY',param:[0,0],param_str:'key',count:3}"));
        var goal = quest.getFinishCond().getFirst();
        assertEquals("key", goal.getParamStr());
        assertEquals(3, goal.getCount());
    }

    @Test
    void timeWindowKeepsItsDayOffsetAndRejectsMalformedInput() {
        var quest = excel("");
        String time = "{type:'QUEST_CONTENT_GAME_TIME_TICK',param:[2,0],param_str:'8,10'}";
        for (var bad : List.of("8", "8,bad", "-1,24", "0,27", "12,12")) {
            quest.applyFrom(chapter(time.replace("8,10", bad)));
            assertTrue(quest.getFinishCond().isEmpty());
        }
        quest.applyFrom(chapter(time));
        assertArrayEquals(new int[] {2, 0}, quest.getFinishCond().getFirst().getParam());
    }

    @Test
    void neverReplaceExplicitObjectivesOrMergePartOfAList() {
        var existing = excel(TALK);
        existing.applyFrom(chapter(TALK.replace("4207", "99")));
        assertEquals(4207, existing.getFinishCond().getFirst().getParam()[0]);
        for (var invalid : List.of("", TALK + "," + TALK, TALK + ",null",
                TALK.replace("4207", "-1"), TALK.replace("4207", "'oops'"),
                TALK.replace("COMPLETE_TALK", "UNKNOWN"), TALK.replace("[4207,0]", "[]"),
                "{type:'QUEST_CONTENT_LUA_NOTIFY',param:[0,0]}")) {
            var quest = excel("");
            quest.applyFrom(chapter(invalid));
            assertTrue(quest.getFinishCond().isEmpty(), invalid);
        }
    }

    @Test
    void invalidNumericFieldsCannotBecomeValidIdsOrDefaultCounts() {
        for (String raw : List.of(TALK.replace("4207", "4207.9"), TALK.replace(",0", ",null"),
                TALK.replace("4207", "4294971503"), TALK.replace("}", ",count:1.9}"))) {
            var quest = excel("");
            quest.applyFrom(chapter(raw));
            assertTrue(quest.getFinishCond().isEmpty(), raw);
        }
    }

    @Test
    void mismatchedIdentityOrFailurePathLeavesTheStepUntouched() {
        for (var field : List.of("mainId:41", "subId:4209", "order:3", "failCond:[" + TALK + "]")) {
            var quest = excel("");
            String json = "{mainId:42,subId:4208,order:2,failCond:[],finishCond:[" + TALK + "]}";
            String name = field.substring(0, field.indexOf(':'));
            quest.applyFrom(gson.fromJson(json.replaceFirst(name + ":(?:[0-9]+|\\[\\])", field),
                    SubQuestData.class));
            assertTrue(quest.getFinishCond().isEmpty());
        }
    }

    @Test
    void invalidOptionalParentCannotAbortTheChapterLoad() {
        for (var parent : List.of("42.5", "4294967338", "null", "{}", "[]")) {
            var row = gson.fromJson("{mainId:" + parent
                    + ",subId:4208,order:2,finishCond:[" + TALK + "]}", SubQuestData.class);
            var missing = excel("");
            missing.applyFrom(row);
            assertTrue(missing.getFinishCond().isEmpty(), parent);
            var existing = excel(TALK);
            var goal = existing.getFinishCond().getFirst();
            existing.applyFrom(row);
            assertSame(goal, existing.getFinishCond().getFirst());
        }
    }

    @Test
    void aNumericTypeMustBeAnExactEnumCode() {
        for (var key : List.of("type", "_type")) {
            for (var value : List.of("2.9", "4294967298", "null", "{}")) {
                var quest = excel("");
                quest.applyFrom(chapter("{" + key + ":" + value + ",param:[4207,0]}"));
                assertTrue(quest.getFinishCond().isEmpty(), key + "=" + value);
            }
            var valid = excel("");
            valid.applyFrom(chapter("{" + key + ":2,param:[4207,0]}"));
            assertEquals(QuestContent.QUEST_CONTENT_COMPLETE_TALK,
                    valid.getFinishCond().getFirst().getType());
        }
    }
}
