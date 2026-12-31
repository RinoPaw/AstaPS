package emu.grasscutter.game.quest.exec;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.ScenePointEntry;
import emu.grasscutter.data.common.PointData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameMainQuest;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.server.packet.send.PacketScenePointUnlockNotify;
import emu.grasscutter.utils.JsonUtils;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class QuestBatchArgumentsTest {
    private final Map<Integer, ScenePointEntry> original = new HashMap<>();
    private final List<BasePacket> packets = new ArrayList<>();
    private final Player player = new Player() {
        @Override public void sendPacket(BasePacket packet) { packets.add(packet); }
        @Override public void save() {}
    };
    private final GameQuest quest = new GameQuest(
            new GameMainQuest(player, 990501),
            JsonUtils.decode("{mainId:990501,subId:99050101,finishCond:[],failCond:[]}", QuestData.class));

    @BeforeEach
    void registerPoints() {
        player.setUid(42);
        for (int id : List.of(233, 831, 832, 833)) {
            var point = JsonUtils.decode("{id:" + id + ",$type:'SceneTransPoint',mapVisibility:'Never'}", PointData.class);
            int key = (3 << 16) + id;
            original.put(key, GameData.getScenePointEntryMap().put(key, new ScenePointEntry(3, point)));
        }
    }

    @AfterEach
    void restore() {
        player.getQuestManager().flushPendingEvents();
        var points = GameData.getScenePointEntryMap();
        original.forEach((key, old) -> {
            if (old == null) points.remove(key);
            else points.put(key, old);
        });
    }

    @Test
    void pairVariablesByPositionAndKeepSignedValues() {
        var handler = new ExecSetQuestGlobalVar();
        assertTrue(handler.execute(quest, null, "700901, 700902", "1, -2"));
        assertEquals(1, player.getQuestGlobalVariables().get(700901));
        assertEquals(-2, player.getQuestGlobalVariables().get(700902));
        assertTrue(handler.execute(quest, null, "700901", "0"));
        assertEquals(0, player.getQuestGlobalVariables().get(700901));
    }

    @Test
    void invalidLaterPairDoesNotPublishTheEarlierWrite() {
        var handler = new ExecSetQuestGlobalVar();
        assertFalse(handler.execute(quest, null, "1,2", "10"));
        assertFalse(handler.execute(quest, null, "1,2", "10,bad"));
        assertFalse(handler.execute(quest, null, "1,", "10,20"));
        assertFalse(handler.execute(quest, null, "1,2", "10,2147483648"));
        assertFalse(handler.execute(quest, null, "1", null));
        assertTrue(player.getQuestGlobalVariables().isEmpty());
        assertTrue(packets.isEmpty());
    }

    @Test
    void pointBatchIncludesEveryDistinctPointAndKeepsSinglePointRetrySemantics() {
        var handler = new ExecUnlockPoint();
        assertTrue(handler.execute(quest, null, "3", "831"));
        assertTrue(handler.execute(quest, null, "3", "831, 832,833,832"));
        assertEquals(Set.of(831, 832, 833), player.getUnlockedScenePoints(3));
        assertFalse(handler.execute(quest, null, "3", "831,832"));
        assertFalse(handler.execute(quest, null, "3", "831"));
        assertEquals(3, packets.stream().filter(PacketScenePointUnlockNotify.class::isInstance).count());
    }

    @Test
    void temporaryQuestEntranceIsNotPermanentlyUnlockedByABatch() {
        var entry = new GameQuest(new GameMainQuest(player, 8000),
                JsonUtils.decode("{mainId:8000,subId:800002,finishCond:[],failCond:[]}", QuestData.class));
        assertTrue(new ExecUnlockPoint().execute(entry, null, "3", "233,831"));
        assertEquals(Set.of(831), player.getUnlockedScenePoints(3));
        assertTrue(player.getPendingTransPointRewards(3).isEmpty());
    }

    @Test
    void malformedPointBatchCannotPartiallyUnlockOrNotify() {
        var handler = new ExecUnlockPoint();
        for (String invalid : List.of("831,0", "831,-1", "831,", "831,invalid", "831,,832")) {
            assertFalse(handler.execute(quest, null, "3", invalid));
        }
        assertFalse(handler.execute(quest, null, "0", "831"));
        assertFalse(handler.execute(quest, null, "3"));
        assertTrue(player.getUnlockedScenePoints(3).isEmpty());
        assertTrue(packets.isEmpty());
    }
}
