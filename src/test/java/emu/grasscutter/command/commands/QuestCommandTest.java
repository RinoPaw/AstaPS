package emu.grasscutter.command.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import emu.grasscutter.data.binout.MainQuestData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameMainQuest;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.QuestListUpdateNotifyOuterClass.QuestListUpdateNotify;
import emu.grasscutter.server.packet.send.PacketQuestListUpdateNotify;
import java.util.ArrayList;
import emu.grasscutter.game.quest.enums.QuestState;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

public final class QuestCommandTest {
    @Test
    void listsUnfinishedQuestsWithoutDebugLogRegistration() {
        // A fresh account has no quest debug log entries, but still has active quests.
        var main =
                mainQuest(
                        subQuest(35202, QuestState.QUEST_STATE_UNFINISHED),
                        subQuest(35203, QuestState.QUEST_STATE_UNSTARTED));

        assertEquals(List.of(35202), ids(QuestCommand.activeQuests(List.of(main), false)));
    }

    @Test
    void listsAllActiveSubquestsInOrderAndExcludesInactiveStates() {
        var first =
                mainQuest(
                        subQuest(48002, QuestState.QUEST_STATE_UNFINISHED),
                        subQuest(48001, QuestState.QUEST_STATE_FINISHED));
        var second =
                mainQuest(
                        subQuest(35202, QuestState.QUEST_STATE_UNFINISHED),
                        subQuest(35203, QuestState.QUEST_STATE_FAILED));

        assertEquals(
                List.of(35202, 48002),
                ids(QuestCommand.activeQuests(List.of(first, second), false)));
        assertEquals(List.of(), QuestCommand.activeQuests(List.of(), false));
    }

    @Test
    void hidesNativeInternalQuestsUnlessAllIsRequested() {
        var hidden = new QuestData();
        var nativeSubquest = new MainQuestData.SubQuestData();
        nativeSubquest.setShowType("QUEST_HIDDEN");
        hidden.applyFrom(nativeSubquest);

        var visible = new QuestData();
        var main =
                mainQuest(
                        subQuest(30302, QuestState.QUEST_STATE_UNFINISHED, hidden),
                        subQuest(30600, QuestState.QUEST_STATE_UNFINISHED, visible));

        assertEquals(List.of(30600), ids(QuestCommand.activeQuests(List.of(main), false)));
        assertEquals(List.of(30302, 30600), ids(QuestCommand.activeQuests(List.of(main), true)));
    }

    @Test
    void treatsMissingTextMapPlaceholdersAsUnknown() {
        assertEquals(null, QuestCommand.readableQuestText("[N/A] 1965198481"));
        assertEquals(null, QuestCommand.readableQuestText(null));
        assertEquals(null, QuestCommand.readableQuestText(" "));
        assertEquals(
                "Meet Lisa at the temple",
                QuestCommand.readableQuestText("Meet Lisa at the temple"));
        assertEquals(
                "First line Second line",
                QuestCommand.readableQuestText("First line\nSecond line"));
        assertEquals(
                "协助安柏、凯亚、丽莎攻略地城",
                QuestCommand.readableQuestText("[CHS] - (test)协助安柏、凯亚、丽莎攻略地城$HIDDEN"));
        assertEquals("蒙德之围", QuestCommand.readableQuestText("(test)蒙德之围$HIDDEN"));
        assertNull(QuestCommand.readableQuestText("$HIDDEN"));
    }

    @Test
    void skipFinishesOnlyTheShownStepsInProgress() {
        var main =
                mainQuest(
                        subQuest(35202, QuestState.QUEST_STATE_UNFINISHED),
                        subQuest(35203, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(35201, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35204, QuestState.QUEST_STATE_UNSTARTED));

        assertEquals(List.of(35202), ids(QuestCommand.skipTargets(main)));
    }

    @Test
    void skipFallsBackToHiddenStepsWhenNothingIsShown() {
        var main =
                mainQuest(
                        subQuest(30302, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(30301, QuestState.QUEST_STATE_FINISHED));

        assertEquals(List.of(30302), ids(QuestCommand.skipTargets(main)));
        assertEquals(List.of(), ids(QuestCommand.skipTargets(mainQuest())));
    }

    @Test
    void skipWithoutIdOnlyConsidersLinesWithAShownStep() {
        var shown = mainQuest(480, subQuest(48002, QuestState.QUEST_STATE_UNFINISHED));
        var hiddenOnly =
                mainQuest(303, subQuest(30302, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        var idle = mainQuest(352, subQuest(35202, QuestState.QUEST_STATE_UNSTARTED));
        var other = mainQuest(3521, subQuest(35212, QuestState.QUEST_STATE_UNFINISHED));

        assertEquals(
                List.of(480),
                QuestCommand.skippableMainQuests(List.of(hiddenOnly, shown, idle)).stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());
        assertEquals(
                List.of(480, 3521),
                QuestCommand.skippableMainQuests(List.of(other, shown)).stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());
    }

    @Test
    void formatsQuestLabelsWithTitlesOrUnknownFallback() {
        assertEquals("1000 (请仙)", QuestCommand.formatQuestLabel(1000, "请仙"));
        assertEquals("352 (Unknown)", QuestCommand.formatQuestLabel(352, "Unknown"));
        assertEquals("352 (Unknown)", QuestCommand.formatQuestLabel(352, " "));
        assertEquals("352 (Unknown)", QuestCommand.formatQuestLabel(352, null));
    }

    @Test
    void parsesSingleMultiAndAllSkipRequests() {
        java.util.function.IntPredicate known = id -> id == 360 || id == 36003;

        var single = QuestCommand.parseSkipRequest(null, null, null, false, known);
        assertNull(single.errorKey());
        assertNull(single.questId());
        assertEquals(1, single.maxRounds());

        var shorthandCount = QuestCommand.parseSkipRequest("5", null, null, false, known);
        assertNull(shorthandCount.errorKey());
        assertNull(shorthandCount.questId());
        assertEquals(5, shorthandCount.maxRounds());

        var optionCount = QuestCommand.parseSkipRequest(null, null, 4, false, known);
        assertNull(optionCount.errorKey());
        assertNull(optionCount.questId());
        assertEquals(4, optionCount.maxRounds());

        var allPositional = QuestCommand.parseSkipRequest("all", null, null, false, known);
        assertNull(allPositional.errorKey());
        assertNull(allPositional.questId());
        assertTrue(allPositional.allSteps());
        assertEquals(QuestCommand.MAX_SKIP_ALL_ROUNDS, allPositional.maxRounds());

        var idWithSteps = QuestCommand.parseSkipRequest("360", "3", null, false, known);
        assertNull(idWithSteps.errorKey());
        assertEquals(360, idWithSteps.questId());
        assertEquals(3, idWithSteps.maxRounds());

        var idWithAll = QuestCommand.parseSkipRequest("360", "all", null, false, known);
        assertNull(idWithAll.errorKey());
        assertEquals(360, idWithAll.questId());
        assertTrue(idWithAll.allSteps());

        var idWithOption = QuestCommand.parseSkipRequest("36003", null, 2, false, known);
        assertNull(idWithOption.errorKey());
        assertEquals(36003, idWithOption.questId());
        assertEquals(2, idWithOption.maxRounds());

        // Numbers above the shorthand limit remain quest IDs so typos report "not found".
        var unknownLargeId = QuestCommand.parseSkipRequest("999", null, null, false, known);
        assertNull(unknownLargeId.errorKey());
        assertEquals(999, unknownLargeId.questId());
        assertEquals(1, unknownLargeId.maxRounds());

        assertEquals(
                "commands.quest.skip.invalid_steps",
                QuestCommand.parseSkipRequest("0", null, null, false, known).errorKey());
        assertEquals(
                "commands.quest.skip.invalid_steps",
                QuestCommand.parseSkipRequest("360", "0", null, false, known).errorKey());
        assertEquals(
                "commands.quest.skip.invalid_steps",
                QuestCommand.parseSkipRequest(null, null, 3, true, known).errorKey());
        assertEquals(
                "commands.quest.invalid_id",
                QuestCommand.parseSkipRequest("abc", null, null, false, known).errorKey());
    }

    @Test
    void picksStartedVisibleQuestSittingOnHiddenStepOrCompanionGate() {
        var statueBookkeeping =
                mainQuest(303, subQuest(30302, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));

        var endHiddenStep =
                mainQuest(
                        352,
                        subQuest(35204, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35205, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        assertEquals(
                List.of(352),
                QuestCommand.skippableMainQuests(List.of(statueBookkeeping, endHiddenStep)).stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());

        var stepWaitingOn361 =
                new Gson()
                        .fromJson(
                                """
                                {"subId":35502,"mainId":355,"acceptCond":[
                                  {"type":"QUEST_COND_STATE_EQUAL","param":[36101,3,0]}
                                ]}
                                """,
                                QuestData.class);
        var main355 =
                mainQuest(
                        355,
                        subQuest(35501, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35502, QuestState.QUEST_STATE_UNSTARTED, stepWaitingOn361));
        var hidden361 =
                mainQuest(
                        361,
                        subQuest(36100, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(36101, QuestState.QUEST_STATE_UNSTARTED, hiddenData()));

        var active = List.of(statueBookkeeping, main355, hidden361);
        assertEquals(List.of(36100), ids(QuestCommand.blockingHiddenTargets(main355, active)));
        assertEquals(List.of(36100), ids(QuestCommand.hiddenBridgeTargets(main355, active)));
        assertEquals(
                List.of(355),
                QuestCommand.skippableMainQuests(active).stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());

        // Inside main 356, hidden plot step 35605 bridges 35604 -> 35606 while parallel hidden
        // listener 35602 is unrelated and must remain untouched.
        var step35606 =
                new Gson()
                        .fromJson(
                                """
                                {"subId":35606,"mainId":356,"acceptCond":[
                                  {"type":"QUEST_COND_STATE_EQUAL","param":[35605,3,0]}
                                ]}
                                """,
                                QuestData.class);
        var main356 =
                mainQuest(
                        356,
                        subQuest(35602, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(35604, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35605, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(35606, QuestState.QUEST_STATE_UNSTARTED, step35606));
        assertEquals(
                List.of(35605), ids(QuestCommand.hiddenBridgeTargets(main356, List.of(main356))));

        // Hidden finishParent step 35205 at the end of main 352 is also bridged automatically.
        var finishParentHidden = hiddenData();
        setField(finishParentHidden, "finishParent", true);
        var main352 =
                mainQuest(
                        352,
                        subQuest(35204, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35205, QuestState.QUEST_STATE_UNFINISHED, finishParentHidden));
        assertEquals(
                List.of(35205), ids(QuestCommand.hiddenBridgeTargets(main352, List.of(main352))));

        // Main quests whose very first step is hidden (e.g. 357 starting on 35721) must still be
        // selectable when no visible step is active, while pure-hidden lines (303, 363) are not.
        var pureHidden363 =
                mainQuest(363, subQuest(36301, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        var hiddenEntry357 =
                mainQuest(
                        357,
                        subQuest(35721, QuestState.QUEST_STATE_UNFINISHED, hiddenData()),
                        subQuest(35722, QuestState.QUEST_STATE_UNSTARTED));
        assertEquals(
                List.of(357),
                QuestCommand.skippableMainQuests(
                                List.of(statueBookkeeping, pureHidden363, hiddenEntry357))
                        .stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());

        // Finished main quests with dangling parallel hidden steps (e.g. 35312 holding
        // BAN_GROUP_TRANSPORT_MAP after 35311 finishes main 353) must be detected for cleanup.
        var finished353 =
                mainQuest(
                        353,
                        subQuest(35311, QuestState.QUEST_STATE_FINISHED),
                        subQuest(35312, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        assertEquals(List.of(), ids(QuestCommand.danglingChildrenOnFinish(finished353)));
        setField(finished353, "isFinished", true);
        assertEquals(List.of(35312), ids(QuestCommand.danglingChildrenOnFinish(finished353)));
    }

    @Test
    void deferredQuestUpdatesSuppressIntermediateUnfinishedStates() throws Exception {
        var sentPackets = new ArrayList<BasePacket>();
        var player =
                new Player() {
                    @Override
                    public void sendPacket(BasePacket packet) {
                        sentPackets.add(packet);
                    }
                };
        var main = mainQuest(360);
        main.setAddedByCommand(true);

        var first = subQuest(36003, QuestState.QUEST_STATE_UNFINISHED);
        var middleDialogue = subQuest(36004, QuestState.QUEST_STATE_UNSTARTED);
        var landing = subQuest(36005, QuestState.QUEST_STATE_UNSTARTED);
        for (var q : List.of(first, middleDialogue, landing)) {
            q.setMainQuest(main);
            setField(q, "mainQuestId", 360);
        }

        var manager = player.getQuestManager();
        manager.runWithDeferredQuestUpdates(
                () -> {
                    first.setState(QuestState.QUEST_STATE_FINISHED);
                    manager.sendQuestUpdate(first);

                    // Intermediate dialogue step starts as UNFINISHED then immediately finishes.
                    middleDialogue.setState(QuestState.QUEST_STATE_UNFINISHED);
                    manager.sendQuestUpdate(middleDialogue);
                    middleDialogue.setState(QuestState.QUEST_STATE_FINISHED);
                    manager.sendQuestUpdate(middleDialogue);

                    landing.setState(QuestState.QUEST_STATE_UNFINISHED);
                    manager.sendQuestUpdate(landing);
                });

        assertEquals(1, sentPackets.size());
        assertTrue(sentPackets.get(0) instanceof PacketQuestListUpdateNotify);
        var notify = QuestListUpdateNotify.parseFrom(sentPackets.get(0).getData());
        assertEquals(3, notify.getQuestListCount());
        assertEquals(36003, notify.getQuestList(0).getQuestId());
        assertEquals(QuestState.QUEST_STATE_FINISHED.getValue(), notify.getQuestList(0).getState());
        assertEquals(36004, notify.getQuestList(1).getQuestId());
        assertEquals(QuestState.QUEST_STATE_FINISHED.getValue(), notify.getQuestList(1).getState());
        assertEquals(36005, notify.getQuestList(2).getQuestId());
        assertEquals(
                QuestState.QUEST_STATE_UNFINISHED.getValue(), notify.getQuestList(2).getState());
    }

    @Test
    void flushFinishedQuestUpdatesPreservesParentCompletionOrdering() throws Exception {
        var events = new ArrayList<String>();
        var player =
                new Player() {
                    @Override
                    public void sendPacket(BasePacket packet) {
                        if (packet instanceof PacketQuestListUpdateNotify) {
                            try {
                                var proto = QuestListUpdateNotify.parseFrom(packet.getData());
                                var items =
                                        proto.getQuestListList().stream()
                                                .map(q -> q.getQuestId() + ":" + q.getState())
                                                .collect(Collectors.joining(","));
                                events.add("sub[" + items + "]");
                            } catch (Exception e) {
                                throw new AssertionError(e);
                            }
                        }
                    }
                };
        var main360 = mainQuest(360);
        main360.setAddedByCommand(true);
        var main356 = mainQuest(356);
        main356.setAddedByCommand(true);

        var finalStep = subQuest(36005, QuestState.QUEST_STATE_UNFINISHED);
        finalStep.setMainQuest(main360);
        setField(finalStep, "mainQuestId", 360);

        var successorStep = subQuest(35601, QuestState.QUEST_STATE_UNSTARTED);
        successorStep.setMainQuest(main356);
        setField(successorStep, "mainQuestId", 356);

        var manager = player.getQuestManager();
        manager.runWithDeferredQuestUpdates(
                () -> {
                    finalStep.setState(QuestState.QUEST_STATE_FINISHED);
                    manager.sendQuestUpdate(finalStep);

                    // Simulate GameMainQuest.finish() flushing completed children before parent
                    // notify.
                    manager.flushFinishedQuestUpdates();
                    events.add("parentFinished[360]");

                    successorStep.setState(QuestState.QUEST_STATE_UNFINISHED);
                    manager.sendQuestUpdate(successorStep);
                });

        assertEquals(
                List.of("sub[36005:3]", "parentFinished[360]", "sub[35601:2]"),
                events);
    }

    @Test
    void extractsUnambiguousTalkIdsAndSkipsMultiBranchOrTalks() {
        var gson = new Gson();
        var singleTalk =
                gson.fromJson(
                        """
                        {"subId":35604,"mainId":356,"finishCond":[
                          {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[35604,0]}
                        ]}
                        """,
                        QuestData.class);
        assertEquals(List.of(35604), QuestCommand.skippableTalkIds(singleTalk));

        var andTalks =
                gson.fromJson(
                        """
                        {"subId":10001,"mainId":100,"finishCondComb":"LOGIC_AND","finishCond":[
                          {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[10001,0]},
                          {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[10002,0]}
                        ]}
                        """,
                        QuestData.class);
        assertEquals(List.of(10001, 10002), QuestCommand.skippableTalkIds(andTalks));

        var orBranchTalks =
                gson.fromJson(
                        """
                        {"subId":10003,"mainId":100,"finishCondComb":"LOGIC_OR","finishCond":[
                          {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[10003,0]},
                          {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[10004,0]}
                        ]}
                        """,
                        QuestData.class);
        assertEquals(List.of(), QuestCommand.skippableTalkIds(orBranchTalks));
    }

    @Test
    void excludesRollbackSubquestsFromAutomaticSkipTargets() {
        var gson = new Gson();
        var rollbackData =
                gson.fromJson(
                        """
                        {"subId":99002,"mainId":990,"finishExec":[
                          {"type":"QUEST_EXEC_ROLLBACK_QUEST","param":["99001"]}
                        ]}
                        """,
                        QuestData.class);
        var normal = subQuest(99001, QuestState.QUEST_STATE_UNFINISHED);
        var rollback = subQuest(99002, QuestState.QUEST_STATE_UNFINISHED, rollbackData);
        var main = mainQuest(990, normal, rollback);

        assertTrue(QuestCommand.isRollbackQuest(rollback));
        assertFalse(QuestCommand.isRollbackQuest(normal));
        assertEquals(List.of(99001), ids(QuestCommand.skipTargets(main)));
        assertEquals(List.of(), ids(QuestCommand.skipTargets(mainQuest(991, rollback))));
    }

    @Test
    void decidesSceneRefreshAndRepositionRulesCorrectly() {
        var gson = new Gson();
        var triggerStep =
                subQuest(
                        35200,
                        QuestState.QUEST_STATE_FINISHED,
                        gson.fromJson(
                                """
                                {"subId":35200,"mainId":352,"finishCond":[
                                  {"type":"QUEST_CONTENT_TRIGGER_FIRE","param":[1021,0]}
                                ]}
                                """,
                                QuestData.class));
        var talkStep =
                subQuest(
                        35202,
                        QuestState.QUEST_STATE_FINISHED,
                        gson.fromJson(
                                """
                                {"subId":35202,"mainId":352,"finishCond":[
                                  {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[35216,0]}
                                ]}
                                """,
                                QuestData.class));
        var dungeonStep =
                subQuest(
                        35721,
                        QuestState.QUEST_STATE_FINISHED,
                        gson.fromJson(
                                """
                                {"subId":35721,"mainId":357,"finishCond":[
                                  {"type":"QUEST_CONTENT_ENTER_DUNGEON","param":[2004,67]}
                                ]}
                                """,
                                QuestData.class));

        assertFalse(QuestCommand.needsSceneRefresh(false, List.of(triggerStep), false, false));
        assertFalse(
                QuestCommand.needsReposition(false, false, List.of(triggerStep), false, false));

        assertTrue(QuestCommand.needsSceneRefresh(false, List.of(talkStep), false, false));
        assertFalse(QuestCommand.needsReposition(false, false, List.of(talkStep), false, false));

        assertTrue(QuestCommand.needsSceneRefresh(false, List.of(dungeonStep), false, false));
        assertTrue(QuestCommand.needsReposition(false, false, List.of(dungeonStep), false, false));

        assertTrue(QuestCommand.needsReposition(false, true, List.of(triggerStep), true, false));
        assertTrue(QuestCommand.needsReposition(false, false, List.of(triggerStep), false, true));
        assertTrue(QuestCommand.needsReposition(true, false, List.of(triggerStep), false, false));
    }

    @Test
    void extractsCompletedDungeonsWhenSkippingDungeonQuestsAndPicksHiddenStoryBridges() {
        var gson = new Gson();
        var enterAmberDungeon =
                subQuest(
                        30602,
                        QuestState.QUEST_STATE_FINISHED,
                        gson.fromJson(
                                """
                                {"subId":30602,"mainId":306,"finishCond":[
                                  {"type":"QUEST_CONTENT_ENTER_DUNGEON","param":[1001,20]}
                                ]}
                                """,
                                QuestData.class));
        var finishMain306 = subQuest(30604, QuestState.QUEST_STATE_FINISHED);
        var main306 = mainQuest(306, enterAmberDungeon, finishMain306);

        // ENTER alone is never a global clear, even after completing its parent.
        assertTrue(QuestCommand.requiredDungeonIds(enterAmberDungeon.getQuestData()).isEmpty());
        setField(main306, "isFinished", true);
        assertTrue(QuestCommand.requiredDungeonIds(finishMain306.getQuestData()).isEmpty());

        var finishDungeonStep =
                subQuest(
                        1101502,
                        QuestState.QUEST_STATE_FINISHED,
                        gson.fromJson(
                                """
                                {"subId":1101502,"mainId":11015,"finishCond":[
                                  {"type":"QUEST_CONTENT_FINISH_DUNGEON","param":[1126,0]}
                                ]}
                                """,
                                QuestData.class));
        assertEquals(
                java.util.Set.of(1126),
                QuestCommand.requiredDungeonIds(finishDungeonStep.getQuestData()));

        // Pure-hidden story-bridge quests with suggestTrackMainQuestList (e.g. 309 -> 370) are
        // selected as a final fallback while bookkeeping lines (303, 359, 363) stay ignored.
        var hidden303 =
                mainQuest(303, subQuest(30302, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        var hidden359 =
                mainQuest(359, subQuest(35901, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        var hidden309 =
                mainQuest(309, subQuest(30901, QuestState.QUEST_STATE_UNFINISHED, hiddenData()));
        assertEquals(
                List.of(309),
                QuestCommand.skippableMainQuests(
                                List.of(hidden303, hidden359, hidden309), id -> id == 309)
                        .stream()
                        .map(GameMainQuest::getParentQuestId)
                        .toList());
    }

    @Test
    void computesGameTimeWindowAdvanceForWaitSteps() {
        var gson = new Gson();
        var waitMidnight =
                gson.fromJson(
                        """
                        {"subId":37703,"mainId":377,"finishCond":[
                          {"type":"QUEST_CONTENT_GAME_TIME_TICK","param":[0,0],"param_str":"0,6"}
                        ]}
                        """,
                        QuestData.class);
        assertEquals(0, QuestCommand.targetGameTimeMinutesForTick(waitMidnight, 12));
        assertNull(QuestCommand.targetGameTimeMinutesForTick(waitMidnight, 2));

        var waitNight =
                gson.fromJson(
                        """
                        {"subId":37502,"mainId":375,"finishCond":[
                          {"type":"QUEST_CONTENT_GAME_TIME_TICK","param":[0,0],"param_str":"18,6"}
                        ]}
                        """,
                        QuestData.class);
        assertEquals(18 * 60, QuestCommand.targetGameTimeMinutesForTick(waitNight, 10));
        assertNull(QuestCommand.targetGameTimeMinutesForTick(waitNight, 22));
        assertNull(QuestCommand.targetGameTimeMinutesForTick(waitNight, 3));

        var anyTime =
                gson.fromJson(
                        """
                        {"subId":37702,"mainId":377,"finishCond":[
                          {"type":"QUEST_CONTENT_GAME_TIME_TICK","param":[0,0],"param_str":"0,24"}
                        ]}
                        """,
                        QuestData.class);
        assertNull(QuestCommand.targetGameTimeMinutesForTick(anyTime, 12));
    }

    @Test
    void optionalBranchesDoNotReplayTalksAdvanceTimeOrAwardDungeonClears() {
        var gson = new Gson();
        var mixed = gson.fromJson("""
                {"finishCondComb":"LOGIC_OR","finishCond":[
                {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[45202,0]},
                {"type":"QUEST_CONTENT_ADD_QUEST_PROGRESS","param":[45203,0]}]}
                """, QuestData.class);
        assertEquals(List.of(), QuestCommand.skippableTalkIds(mixed));
        var defaultOr = gson.fromJson("""
                {"finishCondComb":"LOGIC_NONE","finishCond":[
                {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[7701208,0]},
                {"type":"QUEST_CONTENT_COMPLETE_TALK","param":[7701213,0]}]}
                """, QuestData.class);
        assertEquals(List.of(), QuestCommand.skippableTalkIds(defaultOr));
        var choice = gson.fromJson("""
                {"finishCondComb":"LOGIC_OR","finishCond":[
                {"type":"QUEST_CONTENT_GAME_TIME_TICK","param":[1,0],"param_str":"0,6"},
                {"type":"QUEST_CONTENT_FINISH_DUNGEON","param":[1136,0]}]}
                """, QuestData.class);
        assertNull(QuestCommand.targetGameTimeMinutesForTick(choice, 12));
        var finish = subQuest(1203909, QuestState.QUEST_STATE_FINISHED, choice);
        assertEquals(java.util.Set.of(), QuestCommand.requiredDungeonIds(finish.getQuestData()));
        var enter = gson.fromJson("""
                {"finishCondComb":"LOGIC_OR","finishCond":[
                {"type":"QUEST_CONTENT_ENTER_DUNGEON","param":[1162,0]},
                {"type":"QUEST_CONTENT_ENTER_DUNGEON","param":[8001,0]},
                {"type":"QUEST_CONTENT_ENTER_ROOM","param":[1075,0]}]}
                """, QuestData.class);
        var optional = subQuest(302225, QuestState.QUEST_STATE_UNSTARTED, enter);
        var parent = mainQuest(3022, optional);
        setField(parent, "isFinished", true);
        assertEquals(java.util.Set.of(), QuestCommand.requiredDungeonIds(null));
        optional.setState(QuestState.QUEST_STATE_FINISHED);
        assertEquals(java.util.Set.of(), QuestCommand.requiredDungeonIds(optional.getQuestData()));
    }

    @Test
    void batchEmitsBufferedProgressEvenWhenActionThrowsAndRejectsOverlappingSkip() throws Exception {
        var sent = new ArrayList<BasePacket>();
        var player = new Player() {
            @Override public void sendPacket(BasePacket packet) { sent.add(packet); }
        };
        var manager = player.getQuestManager();
        var main = mainQuest(360);
        main.setAddedByCommand(true);
        var q = subQuest(36003, QuestState.QUEST_STATE_FINISHED);
        q.setMainQuest(main);
        var failure = new IllegalStateException("step failed");
        assertEquals(failure, org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> manager.runWithDeferredQuestUpdates(() -> {
                    manager.sendQuestUpdate(q);
                    assertTrue(manager.runWithDeferredQuestUpdates(() -> {}));
                    var other = java.util.concurrent.CompletableFuture.supplyAsync(
                            () -> manager.runWithDeferredQuestUpdates(() -> org.junit.jupiter.api.Assertions.fail("overlap mutated state")));
                    assertFalse(other.orTimeout(2, java.util.concurrent.TimeUnit.SECONDS).join());
                    throw failure;
                })));
        assertEquals(1, sent.size());
        var notify = QuestListUpdateNotify.parseFrom(sent.get(0).getData());
        assertEquals(36003, notify.getQuestList(0).getQuestId());
        assertTrue(manager.runWithDeferredQuestUpdates(() -> manager.sendQuestUpdate(q)));
        assertEquals(2, sent.size());
    }

    @Test
    void selectsOnlyTheConcreteActionsRequiredByThisStep() {
        var gson = new Gson();
        var three = gson.fromJson("""
                {finishCondComb:"LOGIC_AND",finishCond:[
                {type:"QUEST_CONTENT_FINISH_DUNGEON",param:[1001]},{type:"QUEST_CONTENT_FINISH_DUNGEON",param:[1]},
                {type:"QUEST_CONTENT_FINISH_DUNGEON",param:[1003]}]}
                """, QuestData.class);
        assertEquals(List.of(1001, 1, 1003), List.copyOf(QuestCommand.requiredDungeonIds(three)));
        var single = gson.fromJson("""
                {finishCond:[{type:"QUEST_CONTENT_COMPLETE_ANY_TALK",param_str:"7065601"}]}
                """, QuestData.class);
        assertEquals(List.of(7065601), QuestCommand.skippableTalkIds(single));
        var mixed = gson.fromJson("""
                {finishCond:[{type:"QUEST_CONTENT_COMPLETE_ANY_TALK",param_str:"7103312"},
                {type:"QUEST_CONTENT_FINISH_PLOT",param:[7103401]}]}
                """, QuestData.class);
        assertEquals(List.of(), QuestCommand.skippableTalkIds(mixed));
    }

    @Test
    void exactWorldWaitUsesEarliestValidWindowIncludingWrappedAndAlternativeWindows() {
        var gson = new Gson();
        var timeOr = gson.fromJson("""
                {finishCond:[{type:"QUEST_CONTENT_GAME_TIME_TICK",param:[0],param_str:"16,24"},
                {type:"QUEST_CONTENT_GAME_TIME_TICK",param:[1],param_str:"0,24"},
                {type:"QUEST_CONTENT_GAME_TIME_TICK",param:[2],param_str:"0,24"}]}
                """, QuestData.class);
        assertEquals(16*60, QuestSkipTime.earliest(timeOr, 0, 12*60).orElseThrow());
        assertEquals(17*60, QuestSkipTime.earliest(timeOr, 0, 17*60).orElseThrow());
        var night = gson.fromJson("""
                {finishCond:[{type:"QUEST_CONTENT_GAME_TIME_TICK",param:[1],param_str:"18,6"}]}
                """, QuestData.class);
        assertEquals(1440+18*60, QuestSkipTime.earliest(night, 0, 1440+60).orElseThrow());
        var dawn = gson.fromJson("""
                {finishCond:[{type:"QUEST_CONTENT_GAME_TIME_TICK",param:[1],param_str:"6,12"}]}
                """, QuestData.class);
        assertEquals(1440+6*60, QuestSkipTime.earliest(dawn, 0, 18*60).orElseThrow());
    }

    private static QuestData hiddenData() {
        var hidden = new QuestData();
        var nativeSubquest = new MainQuestData.SubQuestData();
        nativeSubquest.setShowType("QUEST_HIDDEN");
        hidden.applyFrom(nativeSubquest);
        return hidden;
    }

    private static List<Integer> ids(List<GameQuest> quests) {
        return quests.stream().map(GameQuest::getSubQuestId).collect(Collectors.toList());
    }

    private static GameMainQuest mainQuest(int id, GameQuest... quests) {
        var main = mainQuest(quests);
        setField(main, "parentQuestId", id);
        return main;
    }

    private static GameMainQuest mainQuest(GameQuest... quests) {
        var main = new GameMainQuest();
        var children = new HashMap<Integer, GameQuest>();
        for (var quest : quests) {
            children.put(quest.getSubQuestId(), quest);
        }
        setField(main, "childQuests", children);
        return main;
    }

    private static GameQuest subQuest(int id, QuestState state) {
        return subQuest(id, state, null);
    }

    private static GameQuest subQuest(int id, QuestState state, QuestData data) {
        var quest = new GameQuest();
        setField(quest, "subQuestId", id);
        setField(quest, "questData", data);
        quest.setState(state);
        return quest;
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
