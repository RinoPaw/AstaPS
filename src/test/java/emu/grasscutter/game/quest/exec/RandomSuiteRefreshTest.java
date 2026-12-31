package emu.grasscutter.game.quest.exec;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.world.*;
import emu.grasscutter.scripts.SceneScriptManager;
import emu.grasscutter.scripts.data.SceneGroup;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class RandomSuiteRefreshTest {
    private final ExecRefreshGroupSuiteRandom handler = new ExecRefreshGroupSuiteRandom();
    private final List<Integer> choices = new ArrayList<>();
    private final SceneGroup group = SceneGroup.of(41);
    private boolean ready;
    private java.util.function.Consumer<Boolean> complete;
    private GameQuest quest;
    private TestWorld.TestScene scene;

    private ConfigGlobalCombat previousCombat;

    @AfterEach
    void restoreCombatConfig() {
        GameData.setConfigGlobalCombat(previousCombat);
    }

    @BeforeEach
    void setup() throws Exception {
        previousCombat = GameData.getConfigGlobalCombat();
        var player = new TestWorld.TestPlayer();
        var world = TestWorld.create(player);
        var scenes = World.class.getDeclaredField("scenes");
        scenes.setAccessible(true);
        scenes.set(world, new Int2ObjectOpenHashMap<Scene>());
        var config = Grasscutter.getConfig().server.game;
        boolean previous = config.enableScriptInBigWorld;
        config.enableScriptInBigWorld = false;
        try {
            scene = new TestWorld.TestScene(world, 3, SceneType.SCENE_WORLD);
            var scripts = new SceneScriptManager(scene) {
                @Override public boolean isInit() { return ready; }
                @Override public void whenInitialized(java.util.function.Consumer<Boolean> callback) {
                    complete = callback;
                }
                @Override public SceneGroup getGroupById(int id) { return id == 41 ? group : null; }
                @Override public boolean refreshGroupSuite(int id, int suite, GameQuest owner) {
                    choices.add(suite);
                    return true;
                }
            };
            var field = Scene.class.getDeclaredField("scriptManager");
            field.setAccessible(true);
            field.set(scene, scripts);
        } finally {
            config.enableScriptInBigWorld = previous;
        }
        player.setScene(scene);
        world.getScenes().put(3, scene);
        var parent = new GameMainQuest(player, 990501);
        quest = new GameQuest(parent, JsonUtils.decode(
                "{mainId:990501,subId:99050101,finishCond:[],failCond:[]}", QuestData.class));
    }

    @Test
    void delayedChoiceAppliesOnceOnSceneTickAndPinsTheGroup() {
        assertTrue(handler.execute(quest, null, "3", "41,2,4,6"));
        assertTrue(choices.isEmpty());
        ready = true;
        complete.accept(true);
        assertTrue(choices.isEmpty());
        scene.getScheduler().runTasks();
        scene.getScheduler().runTasks();
        assertEquals(1, choices.size());
        assertTrue(Set.of(2, 4, 6).contains(choices.getFirst()));
        assertTrue(group.dontUnload);
    }

    @Test
    void staleQuestCannotRefreshAfterInitialization() {
        assertTrue(handler.execute(quest, null, "3", "41,5"));
        assertTrue(choices.isEmpty());
        assertNotNull(complete);
        quest.setState(emu.grasscutter.game.quest.enums.QuestState.QUEST_STATE_FAILED);
        ready = true;
        complete.accept(true);
        scene.getScheduler().runTasks();
        scene.getScheduler().runTasks();
        assertTrue(choices.isEmpty());
    }

    @Test
    void failedInitializationDoesNotDispatchOnLaterTicks() {
        assertTrue(handler.execute(quest, null, "3", "41,1"));
        assertNotNull(complete);
        complete.accept(false);
        ready = true;
        scene.getScheduler().runTasks();
        scene.getScheduler().runTasks();
        assertTrue(choices.isEmpty());
    }

    @Test
    void invalidAlternativesNeverPartiallyDispatch() {
        ready = true;
        for (String bad : List.of("41", "41,1;", "41,2;41,3,bad", "41,1,", "0,2", "41,-1")) {
            assertFalse(handler.execute(quest, null, "3", bad));
        }
        assertTrue(choices.isEmpty());
    }

    @Test
    void immediateSingleChoicesUseNormalVisibilityRules() {
        ready = true;
        assertTrue(handler.execute(quest, null, "3", "41,4;41,2"));
        assertEquals(List.of(4, 2), choices);
        assertTrue(group.dontUnload);
    }
}
