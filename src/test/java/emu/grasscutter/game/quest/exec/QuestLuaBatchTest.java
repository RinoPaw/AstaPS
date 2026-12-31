package emu.grasscutter.game.quest.exec;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.GameMainQuest;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.*;
import emu.grasscutter.scripts.SceneScriptManager;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.SceneGroup;
import emu.grasscutter.scripts.data.ScriptArgs;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class QuestLuaBatchTest {
    private final ExecNotifyGroupLua handler = new ExecNotifyGroupLua();
    private final List<ScriptArgs> events = new ArrayList<>();
    private final List<Integer> resolved = new ArrayList<>();
    private ConfigGlobalCombat previous;
    private GameQuest quest;
    private Consumer<Boolean> initialized;
    private Runnable entered;
    private Runnable ready;

    @BeforeEach
    void setup() throws Exception {
        previous = GameData.getConfigGlobalCombat();
        var player = new TestWorld.TestPlayer();
        var world = TestWorld.create(player);
        var scenes = World.class.getDeclaredField("scenes");
        scenes.setAccessible(true);
        scenes.set(world, new Int2ObjectOpenHashMap<Scene>());
        var config = Grasscutter.getConfig().server.game;
        boolean enabled = config.enableScriptInBigWorld;
        config.enableScriptInBigWorld = false;
        try {
            var scene = new TestWorld.TestScene(world, 3, SceneType.SCENE_WORLD) {
                @Override public void runWhenPlayerEnters(Player owner, Runnable callback) {
                    entered = callback;
                }
                @Override public void runWhenFinished(Runnable callback) { ready = callback; }
            };
            var manager = new SceneScriptManager(scene) {
                @Override public void whenInitialized(Consumer<Boolean> callback) {
                    initialized = callback;
                }
                @Override public SceneGroup getGroupById(int id) {
                    resolved.add(id);
                    return id == 99 ? null : SceneGroup.of(id);
                }
                @Override public Future<?> callEvent(ScriptArgs args) {
                    events.add(args);
                    return CompletableFuture.completedFuture(null);
                }
            };
            var field = Scene.class.getDeclaredField("scriptManager");
            field.setAccessible(true);
            field.set(scene, manager);
            player.setScene(scene);
            player.setSceneId(3);
            world.getScenes().put(3, scene);
            quest = new GameQuest(new GameMainQuest(player, 990501), JsonUtils.decode(
                    "{mainId:990501,subId:99050101,finishCond:[],failCond:[]}", QuestData.class));
            quest.setState(QuestState.QUEST_STATE_UNFINISHED);
        } finally {
            config.enableScriptInBigWorld = enabled;
        }
    }

    @AfterEach
    void restore() { GameData.setConfigGlobalCombat(previous); }

    private void deliver() {
        assertNull(entered);
        initialized.accept(true);
        assertNull(ready);
        entered.run();
        assertTrue(resolved.isEmpty());
        ready.run();
    }

    @Test
    void oneSceneGateDeliversDistinctGroupsAndPreservesTheCapturedPhase() {
        assertTrue(handler.executeForState(quest, QuestState.QUEST_STATE_FINISHED,
                "3", "41, 42,41"));
        deliver();
        assertEquals(List.of(41, 42), resolved);
        assertEquals(List.of(41, 42), events.stream().map(ScriptArgs::getGroupId).toList());
        for (var args : events) {
            assertEquals(EventType.EVENT_QUEST_FINISH, args.type);
            assertEquals(99050101, args.param1);
            assertEquals(1, args.param2);
            assertEquals("99050101", args.getEventSource());
        }
    }

    @Test
    void missingGroupDoesNotSuppressLaterListeners() {
        assertTrue(handler.execute(quest, null, "3", "99,42"));
        deliver();
        assertEquals(List.of(99, 42), resolved);
        assertEquals(1, events.size());
        assertEquals(EventType.EVENT_QUEST_START, events.getFirst().type);
        assertEquals(42, events.getFirst().getGroupId());
    }

    @Test
    void lateCallbacksCannotDeliverAfterRollback() {
        assertTrue(handler.execute(quest, null, "3", "41,42"));
        quest.setState(QuestState.QUEST_STATE_UNSTARTED);
        deliver();
        assertTrue(resolved.isEmpty());
        assertTrue(events.isEmpty());
    }

    @Test
    void malformedTailCannotSchedulePartialWork() {
        for (var invalid : List.of("41,0", "41,", "41,42x", "41,-1", "41,2147483648"))
            assertFalse(handler.execute(quest, null, "3", invalid));
        assertFalse(handler.execute(quest, null, "3"));
        assertNull(initialized);
    }

    @Test
    void singleGroupFailureStillSendsTheUnsuccessfulFinishSignal() {
        assertTrue(handler.executeForState(quest, QuestState.QUEST_STATE_FAILED, "3", "41"));
        deliver();
        assertEquals(1, events.size());
        assertEquals(EventType.EVENT_QUEST_FINISH, events.getFirst().type);
        assertEquals(0, events.getFirst().param2);
    }
}
