package emu.grasscutter.scripts;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import static emu.grasscutter.config.Configuration.SERVER;
import static emu.grasscutter.scripts.constants.EventType.EVENT_QUEST_START;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.*;
import emu.grasscutter.scripts.data.*;
import java.util.*;
import java.util.concurrent.*;
import javax.script.SimpleBindings;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;

@ExtendWith(ServerResourceFixture.class)
final class ReviewedQuestEventTest {
    private final List<ScriptArgs> sent = new ArrayList<>();
    private final List<String> actions = new CopyOnWriteArrayList<>();
    private boolean enabled, bigWorld;
    private ConfigGlobalCombat combat;
    private SceneScriptManager scripts;
    private GameQuest quest;

    @BeforeEach
    void setup() throws Exception {
        combat = GameData.getConfigGlobalCombat();
        enabled = GAME_OPTIONS.questing.enabled;
        bigWorld = SERVER.game.enableScriptInBigWorld;
        ScriptLoader.init();
        GAME_OPTIONS.questing.enabled = true;
        SERVER.game.enableScriptInBigWorld = false;
        var player = new TestWorld.TestPlayer();
        var scene = new TestWorld.TestScene(TestWorld.create(player), 3, SceneType.SCENE_WORLD);
        player.setScene(scene);
        scripts = new SceneScriptManager(scene) {
            @Override public Future<?> callEvent(ScriptArgs args) {
                sent.add(args);
                return CompletableFuture.completedFuture(null);
            }
        };
        var field = Scene.class.getDeclaredField("scriptManager");
        field.setAccessible(true);
        field.set(scene, scripts);
        var parent = new GameMainQuest(player, 79001);
        var data = new Gson().fromJson("{subId:7900107,mainId:79001,finishCond:[],failCond:[],"
                + "beginExec:[],finishExec:[],failExec:[],gainItems:[]}", QuestData.class);
        quest = new GameQuest(parent, data) {
            @Override public void triggerStateEvents() {}
            @Override public void save() {}
        };
        parent.getChildQuests().put(quest.getSubQuestId(), quest);
        player.getQuestManager().getMainQuests().put(79001, parent);
        SERVER.game.enableScriptInBigWorld = true;
    }

    @AfterEach
    void restore() {
        GameData.setConfigGlobalCombat(combat);
        GAME_OPTIONS.questing.enabled = enabled;
        SERVER.game.enableScriptInBigWorld = bigWorld;
    }

    private SceneTrigger listen(String triggerName, String source) throws Exception {
        var group = SceneGroup.of(133001004);
        var bindings = new SimpleBindings();
        bindings.put("record", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue context, LuaValue event) {
                actions.add(triggerName);
                return LuaValue.ZERO;
            }
        });
        var field = SceneGroup.class.getDeclaredField("bindings");
        field.setAccessible(true);
        field.set(group, bindings);
        var t = new SceneTrigger();
        t.setCurrentGroup(group);
        t.setSource(source);
        t.setName(triggerName);
        t.setEvent(EVENT_QUEST_START);
        t.setAction("record");
        scripts.registerTrigger(t);
        return t;
    }

    private void deliver() throws Exception {
        var dispatch = SceneScriptManager.class.getDeclaredMethod("realCallEvent", ScriptArgs.class);
        dispatch.setAccessible(true);
        for (var args : sent) dispatch.invoke(scripts, args);
    }

    @Test
    void startOnlyResumesTheReviewedListenerOnce() throws Exception {
        listen("QUEST_START_4016", "7900107");
        listen("unrelated", "");
        quest.start();
        quest.start();
        assertEquals(1, sent.size());
        assertEquals("7900107", sent.getFirst().getEventSource());
        assertEquals(7900107, sent.getFirst().param1);
        assertEquals(0, sent.getFirst().param2);
        deliver();
        assertEquals(List.of("QUEST_START_4016"), actions);
    }

    @Test
    void replacementListenerCannotInheritQueuedWork() throws Exception {
        var old = listen("QUEST_START_4016", "7900107");
        quest.start();
        assertEquals(1, sent.size());
        scripts.deregisterTrigger(old);
        listen("QUEST_START_4016", "7900107");
        deliver();
        assertTrue(actions.isEmpty());
    }

    @Test
    void closingParentRetiresAQueuedStart() throws Exception {
        listen("QUEST_START_4016", "7900107");
        quest.start();
        var field = GameMainQuest.class.getDeclaredField("isFinished");
        field.setAccessible(true);
        field.setBoolean(quest.getMainQuest(), true);
        deliver();
        assertTrue(actions.isEmpty());
    }

    @Test
    void changingSourceToWildcardCannotBroadenAQueuedNotification() throws Exception {
        var trigger = listen("QUEST_START_4016", "7900107");
        quest.start();
        trigger.setSource("");
        deliver();
        assertTrue(actions.isEmpty());
    }

    @Test
    void rollbackInvalidatesPendingCallbacks() throws Exception {
        listen("QUEST_START_4016", "7900107");
        quest.start();
        assertEquals(1, sent.size());
        quest.setState(QuestState.QUEST_STATE_UNSTARTED);
        deliver();
        assertTrue(actions.isEmpty());
    }

    @Test
    void neverLoadsMissingGroupsOrGuessesAtOtherListeners() throws Exception {
        listen("QUEST_START_4016", "111");
        listen("different", "7900107");
        quest.start();
        assertTrue(sent.isEmpty());
    }

    @Test
    void staleWorkCannotCrossARestartOfTheSameObject() throws Exception {
        listen("QUEST_START_4016", "7900107");
        quest.start();
        quest.setState(QuestState.QUEST_STATE_UNSTARTED);
        quest.start();
        assertEquals(2, sent.size());
        deliver();
        assertEquals(List.of("QUEST_START_4016"), actions);
    }

    @Test
    void disabledWorldScriptsDoNotEmitFallbacks() throws Exception {
        listen("QUEST_START_4016", "7900107");
        SERVER.game.enableScriptInBigWorld = false;
        quest.start();
        assertTrue(sent.isEmpty());
    }
}
