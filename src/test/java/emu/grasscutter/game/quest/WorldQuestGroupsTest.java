package emu.grasscutter.game.quest;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import static emu.grasscutter.config.Configuration.SERVER;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.MainQuestData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.scripts.SceneScriptManager;
import emu.grasscutter.scripts.ScriptLoader;
import emu.grasscutter.scripts.data.SceneBlock;
import emu.grasscutter.scripts.data.SceneGroup;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class WorldQuestGroupsTest {
    private static final int GROUP = 133220250;
    private static final int STEP = 7270101;
    private static final int PARENT = 72701;
    private final TestWorld.TestPlayer player = new TestWorld.TestPlayer();
    private final SceneBlock block = new SceneBlock();
    private final SceneGroup group = SceneGroup.of(GROUP);
    private boolean enabled, bigWorld, ready = true;
    private Consumer<Boolean> pending;
    private MainQuestData original;
    private ConfigGlobalCombat combat;
    private TestWorld.TestScene scene;
    private GameQuest quest;
    private int loads;

    @BeforeEach
    void setup() throws Exception {
        enabled = GAME_OPTIONS.questing.enabled;
        bigWorld = SERVER.game.enableScriptInBigWorld;
        combat = GameData.getConfigGlobalCombat();
        original = GameData.getMainQuestDataMap().get(PARENT);
        ScriptLoader.init();
        SERVER.game.enableScriptInBigWorld = false;
        GAME_OPTIONS.questing.enabled = true;
        scene = new TestWorld.TestScene(TestWorld.create(player), 3, SceneType.SCENE_WORLD) {
            private final SceneScriptManager scripts = new SceneScriptManager(this) {
                @Override public boolean isInit() { return ready; }
                @Override public Map<Integer, SceneBlock> getBlocks() { return Map.of(1, block); }
                @Override public void whenInitialized(Consumer<Boolean> callback) { pending = callback; }
            };
            @Override public SceneScriptManager getScriptManager() {
                return scripts == null ? super.getScriptManager() : scripts;
            }
            @Override public boolean loadBlock(SceneBlock unused) { return false; }
            @Override public int loadDynamicGroup(int id) {
                assertEquals(GROUP, id);
                loads++;
                getLoadedGroups().add(group);
                return 1;
            }
        };
        scene.getPlayers().add(player);
        player.setScene(scene);
        group.dynamic_load = true;
        block.groups.put(GROUP, group);
        SERVER.game.enableScriptInBigWorld = true;

        var gson = new Gson();
        GameData.getMainQuestDataMap().put(PARENT,
                gson.fromJson("{id:72701,type:'WQ'}", MainQuestData.class));
        var parent = new GameMainQuest(player, PARENT) {
            @Override public void save() { Assertions.fail("Must not write a synthetic suite"); }
        };
        player.getQuestManager().getMainQuests().put(PARENT, parent);
        var data = gson.fromJson("""
                {subId:7270101,mainId:72701,order:1,guide:{guideScene:3},
                 gainItems:[],finishCondComb:'LOGIC_NONE',beginExec:[],failCond:[],failExec:[],
                 finishCond:[{type:'QUEST_CONTENT_LUA_NOTIFY',param:[0,0],
                    param_str:'133220250',count:1}],
                 finishExec:[{type:'QUEST_EXEC_UNREGISTER_DYNAMIC_GROUP',param:['133220250']}]}
                """, QuestData.class);
        quest = new GameQuest(parent, data) {
            @Override public void triggerStateEvents() {}
            @Override public void save() {}
        };
        quest.setState(QuestState.QUEST_STATE_UNFINISHED);
        parent.getChildQuests().put(STEP, quest);
    }

    @AfterEach
    void restore() {
        if (original == null) GameData.getMainQuestDataMap().remove(PARENT);
        else GameData.getMainQuestDataMap().put(PARENT, original);
        GameData.setConfigGlobalCombat(combat);
        SERVER.game.enableScriptInBigWorld = bigWorld;
        GAME_OPTIONS.questing.enabled = enabled;
    }

    private void tick() {
        for (int i = 0; i < 3; i++) scene.getScheduler().runTasks();
    }

    @Test
    void startingTheQuestInAnEnteredSceneQueuesItsGroup() {
        quest.setState(QuestState.QUEST_STATE_UNSTARTED);
        quest.start();
        tick();
        assertEquals(1, loads);
        assertEquals(QuestState.QUEST_STATE_UNFINISHED, quest.getState());
    }

    @Test
    void enteringAndStartingTogetherLoadOnceWithoutCompletingTheFight() {
        WorldQuestGroups.onSceneEntered(player, scene);
        WorldQuestGroups.onStart(quest);
        tick();
        assertEquals(1, loads);
        assertEquals(QuestState.QUEST_STATE_UNFINISHED, quest.getState());
        assertArrayEquals(new int[] {0}, quest.getFinishProgressList());
        assertTrue(quest.getMainQuest().getQuestGroupSuites().isEmpty());
        scene.getLoadedGroups().clear();
        WorldQuestGroups.onSceneEntered(player, scene);
        tick();
        assertEquals(2, loads);
    }

    @Test
    void waitsForActualReadinessAndRechecksThePlayer() {
        ready = false;
        WorldQuestGroups.onStart(quest);
        tick();
        assertEquals(0, loads);
        assertNotNull(pending);
        ready = true;
        pending.accept(true);
        player.setScene(null);
        tick();
        assertEquals(0, loads);
    }

    @Test
    void delayedInitializationCanResumeAndAnUnsuccessfulOneCannot() {
        ready = false;
        WorldQuestGroups.onStart(quest);
        pending.accept(false);
        tick();
        assertEquals(0, loads);
        WorldQuestGroups.onStart(quest);
        ready = true;
        pending.accept(true);
        tick();
        assertEquals(1, loads);
    }

    @Test
    void finishedAndReplacedQuestsCannotSpawnFromTheQueue() {
        WorldQuestGroups.onStart(quest);
        quest.setState(QuestState.QUEST_STATE_FINISHED);
        tick();
        quest.setState(QuestState.QUEST_STATE_UNFINISHED);
        WorldQuestGroups.onStart(quest);
        player.getQuestManager().getMainQuests().remove(PARENT);
        tick();
        assertEquals(0, loads);
    }

    @Test
    void nativeActionsChangedKeysAndDifferentScenesTakePrecedence() {
        var data = quest.getQuestData();
        assertTrue(WorldQuestGroups.matches(data));
        data.getBeginExec().add(data.getFinishExec().getFirst());
        assertFalse(WorldQuestGroups.matches(data));
        data.getBeginExec().clear();
        data.getGuide().setGuideScene(6);
        assertFalse(WorldQuestGroups.matches(data));
        data.getGuide().setGuideScene(3);
        data.getFinishCond().getFirst().setParamStr("changed");
        assertFalse(WorldQuestGroups.matches(data));
        data.getFinishCond().getFirst().setParamStr("133220250");
        data.getFinishExec().getFirst().setParam(new String[] {"133220250,133220251"});
        assertFalse(WorldQuestGroups.matches(data));
    }

    @Test
    void staticGroupsAndExplicitSuiteChoicesAreNeverReset() {
        group.dynamic_load = false;
        WorldQuestGroups.onStart(quest);
        tick();
        group.dynamic_load = true;
        quest.getMainQuest().rememberRegisteredGroup(
                QuestGroupSuite.of().scene(3).group(GROUP).suite(2).build());
        WorldQuestGroups.onStart(quest);
        tick();
        assertEquals(0, loads);
    }

    @Test
    void guestsAndDisabledQuestingCannotRequestSpawns() {
        WorldQuestGroups.onSceneEntered(new TestWorld.TestPlayer(), scene);
        tick();
        GAME_OPTIONS.questing.enabled = false;
        WorldQuestGroups.onStart(quest);
        tick();
        assertEquals(0, loads);
    }

    @Test
    void deferredGuestSuiteIsNotOverwrittenByTheHostsInitialGroup() {
        var guest = new TestWorld.TestPlayer();
        guest.setUid(9924001);
        guest.setScene(scene);
        scene.getPlayers().add(guest);
        var guestQuest = new GameMainQuest(guest, 99240);
        guest.getQuestManager().getMainQuests().put(99240, guestQuest);
        WorldQuestGroups.onStart(quest);
        guestQuest.rememberRegisteredGroup(
                QuestGroupSuite.of().scene(3).group(GROUP).suite(2).build());
        tick();
        assertEquals(0, loads);
    }

    @Test
    void aStaleEntryCallbackCannotQueueWorkInADifferentInstance() {
        SERVER.game.enableScriptInBigWorld = false;
        var old = new TestWorld.TestScene(scene.getWorld(), 3, SceneType.SCENE_WORLD);
        SERVER.game.enableScriptInBigWorld = true;
        WorldQuestGroups.onSceneEntered(player, old);
        tick();
        assertEquals(0, loads);
    }
}
