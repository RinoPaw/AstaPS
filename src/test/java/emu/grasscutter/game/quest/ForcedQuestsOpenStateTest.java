package emu.grasscutter.game.quest;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.MainQuestData;
import emu.grasscutter.data.excels.OpenStateData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.PlayerProgressManager;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.FinishedParentQuestUpdateNotifyOuterClass.FinishedParentQuestUpdateNotify;
import emu.grasscutter.net.proto.QuestListNotifyOuterClass.QuestListNotify;
import emu.grasscutter.server.packet.send.PacketFinishedParentQuestUpdateNotify;
import emu.grasscutter.server.packet.send.PacketQuestListNotify;
import emu.grasscutter.utils.JsonUtils;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ForcedQuestsOpenStateTest {
    @Test
    @DisplayName(
            "Forced parent quest notify includes finished child quests for known MainQuestData")
    void forcedParentQuestNotifyIncludesFinishedChildQuests() throws Exception {
        int mainId = 999123;
        var mainData =
                JsonUtils.decode(
                        """
                        {"id":999123,"subQuests":[{"subId":99912301},{"subId":99912302}]}
                        """,
                        MainQuestData.class);
        var prev = GameData.getMainQuestDataMap().put(mainId, mainData);
        try {
            var packet = new PacketFinishedParentQuestUpdateNotify(mainId);
            assertEquals(PacketOpcodes.FinishedParentQuestUpdateNotify, packet.getOpcode());
            var notify = FinishedParentQuestUpdateNotify.parseFrom(packet.getData());
            assertEquals(1, notify.getParentQuestListCount());
            var pq = notify.getParentQuestList(0);
            assertEquals(mainId, pq.getParentQuestId());
            assertTrue(pq.getIsFinished());
            assertEquals(2, pq.getChildQuestListCount());
            assertEquals(99912301, pq.getChildQuestList(0).getQuestId());
            assertEquals(
                    QuestState.QUEST_STATE_FINISHED.getValue(), pq.getChildQuestList(0).getState());
            assertEquals(99912302, pq.getChildQuestList(1).getQuestId());
        } finally {
            if (prev == null) GameData.getMainQuestDataMap().remove(mainId);
            else GameData.getMainQuestDataMap().put(mainId, prev);
        }
    }

    @Test
    @DisplayName(
            "Relog QuestListNotify excludes unfinished sub-quests of forced-finished parent quests")
    void relogPacketsExcludeUnfinishedForcedSubQuests() throws Exception {
        int forcedMainId = 303;
        int forcedSubId = 30302;
        int activeMainId = 999125;
        int activeSubId = 99912501;

        var forcedMainData =
                JsonUtils.decode(
                        """
                        {"id":303,"subQuests":[{"subId":30302}]}
                        """,
                        MainQuestData.class);
        var forcedSubData =
                JsonUtils.decode(
                        """
                        {"subId":30302,"mainId":303,"finishCond":[],"failCond":[]}
                        """,
                        QuestData.class);
        var activeSubData =
                JsonUtils.decode(
                        """
                        {"subId":99912501,"mainId":999125,"finishCond":[],"failCond":[]}
                        """,
                        QuestData.class);

        var prevMain = GameData.getMainQuestDataMap().put(forcedMainId, forcedMainData);
        var prevForcedSub = GameData.getQuestDataMap().put(forcedSubId, forcedSubData);
        var prevActiveSub = GameData.getQuestDataMap().put(activeSubId, activeSubData);
        try {
            var player =
                    new Player() {
                        @Override
                        public void save() {}

                        @Override
                        public void sendPacket(BasePacket packet) {}
                    };
            var questManager = new QuestManager(player);
            var qmField = Player.class.getDeclaredField("questManager");
            qmField.setAccessible(true);
            qmField.set(player, questManager);

            // Seed an in-progress sub-quest for forcedMainId and another unrelated active quest.
            var forcedMain = new GameMainQuest(player, forcedMainId);
            var forcedSub = new GameQuest(forcedMain, forcedSubData);
            forcedSub.setState(QuestState.QUEST_STATE_UNFINISHED);
            forcedMain.getChildQuests().put(forcedSubId, forcedSub);
            questManager.getMainQuests().put(forcedMainId, forcedMain);

            var activeMain = new GameMainQuest(player, activeMainId);
            var activeSub = new GameQuest(activeMain, activeSubData);
            activeSub.setState(QuestState.QUEST_STATE_UNFINISHED);
            activeMain.getChildQuests().put(activeSubId, activeSub);
            questManager.getMainQuests().put(activeMainId, activeMain);

            player.getForcedFinishedQuests().add(forcedMainId);

            // Login QuestListNotify must not send unfinished 30302, while keeping active 99912501.
            var questList =
                    QuestListNotify.parseFrom(new PacketQuestListNotify(player).getData());
            var sentSubIds =
                    questList.getQuestListList().stream().map(q -> q.getQuestId()).toList();
            assertFalse(sentSubIds.contains(forcedSubId));
            // Server-side quest record stays untouched (no unintended rewards/side effects).
            assertEquals(QuestState.QUEST_STATE_UNFINISHED, forcedSub.getState());

            // Companion forced-finish update marks 30302 finished consistently.
            var finishedUpdate =
                    FinishedParentQuestUpdateNotify.parseFrom(
                            new PacketFinishedParentQuestUpdateNotify(forcedMainId).getData());
            assertEquals(1, finishedUpdate.getParentQuestListCount());
            assertEquals(forcedSubId, finishedUpdate.getParentQuestList(0).getChildQuestList(0).getQuestId());
            assertEquals(
                    QuestState.QUEST_STATE_FINISHED.getValue(),
                    finishedUpdate.getParentQuestList(0).getChildQuestList(0).getState());
        } finally {
            if (prevMain == null) GameData.getMainQuestDataMap().remove(forcedMainId);
            else GameData.getMainQuestDataMap().put(forcedMainId, prevMain);
            if (prevForcedSub == null) GameData.getQuestDataMap().remove(forcedSubId);
            else GameData.getQuestDataMap().put(forcedSubId, prevForcedSub);
            if (prevActiveSub == null) GameData.getQuestDataMap().remove(activeSubId);
            else GameData.getQuestDataMap().put(activeSubId, prevActiveSub);
        }
    }

    @Test
    @DisplayName("ForcedQuests.apply unlocks OpenStates gated by parent quests and sub-quests")
    void forcedQuestsUnlockQuestGatedOpenStates() throws Exception {
        int mainId = 999124;
        int subId = 99912401;
        int openStateParent = 999801;
        int openStateSub = 999802;

        var questData =
                JsonUtils.decode(
                        """
                        {"subId":99912401,"mainId":999124}
                        """,
                        QuestData.class);
        var osParent =
                JsonUtils.decode(
                        """
                        {"id":999801,"allowClientOpen":false,"cond":[{"condType":"OPEN_STATE_COND_PARENT_QUEST","param":999124}]}
                        """,
                        OpenStateData.class);
        var osSub =
                JsonUtils.decode(
                        """
                        {"id":999802,"allowClientOpen":false,"cond":[{"condType":"OPEN_STATE_COND_QUEST","param":99912401}]}
                        """,
                        OpenStateData.class);

        var prevQuest = GameData.getQuestDataMap().put(subId, questData);
        var openStates = GameData.getOpenStateDataMap();
        var prevOsParent = openStates.put(openStateParent, osParent);
        var prevOsSub = openStates.put(openStateSub, osSub);
        var openStateList = GameData.getOpenStateList();
        openStateList.add(osParent);
        openStateList.add(osSub);
        try {
            var sent = new ArrayList<BasePacket>();
            var player =
                    new Player() {
                        @Override
                        public void save() {}

                        @Override
                        public void sendPacket(BasePacket packet) {
                            sent.add(packet);
                        }
                    };
            var progressManager = new PlayerProgressManager(player);
            var pmField = Player.class.getDeclaredField("progressManager");
            pmField.setAccessible(true);
            pmField.set(player, progressManager);

            // Before force-finish, both open states stay locked.
            progressManager.tryUnlockOpenStates(false);
            assertEquals(0, player.getOpenStates().getOrDefault(openStateParent, 0));
            assertEquals(0, player.getOpenStates().getOrDefault(openStateSub, 0));

            // Applying forced finish unlocks both parent-gated and sub-quest-gated open states.
            int added = ForcedQuests.apply(player, List.of(mainId));
            assertEquals(1, added);
            assertEquals(1, player.getOpenStates().getOrDefault(openStateParent, 0));
            assertEquals(1, player.getOpenStates().getOrDefault(openStateSub, 0));
            assertFalse(sent.isEmpty());
        } finally {
            openStateList.remove(osParent);
            openStateList.remove(osSub);
            if (prevOsParent == null) openStates.remove(openStateParent);
            else openStates.put(openStateParent, prevOsParent);
            if (prevOsSub == null) openStates.remove(openStateSub);
            else openStates.put(openStateSub, prevOsSub);
            if (prevQuest == null) GameData.getQuestDataMap().remove(subId);
            else GameData.getQuestDataMap().put(subId, prevQuest);
        }
    }
}
