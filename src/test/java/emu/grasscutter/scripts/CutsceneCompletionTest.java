package emu.grasscutter.scripts;

import static emu.grasscutter.scripts.constants.EventType.EVENT_CUTSCENE_END;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.scripts.data.SceneGroup;
import emu.grasscutter.scripts.data.SceneTrigger;
import emu.grasscutter.scripts.data.ScriptArgs;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.script.SimpleBindings;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.TwoArgFunction;

@ExtendWith(ServerResourceFixture.class)
final class CutsceneCompletionTest {
    private final List<Future<?>> deliveries = new ArrayList<>();
    private SceneScriptManager scripts;
    private ConfigGlobalCombat previousCombat;

    @BeforeEach
    void setup() throws Exception {
        previousCombat = GameData.getConfigGlobalCombat();
        ScriptLoader.init();
        var config = Grasscutter.getConfig().server.game;
        boolean enabled = config.enableScriptInBigWorld;
        config.enableScriptInBigWorld = false;
        try {
            var world = TestWorld.create(new TestWorld.TestPlayer());
            var scene = new TestWorld.TestScene(world, 3, SceneType.SCENE_WORLD);
            scripts = new SceneScriptManager(scene) {
                @Override public Future<?> callEvent(ScriptArgs args) {
                    var delivery = super.callEvent(args);
                    deliveries.add(delivery);
                    return delivery;
                }
            };
        } finally {
            config.enableScriptInBigWorld = enabled;
        }
    }

    @AfterEach
    void restore() {
        GameData.setConfigGlobalCombat(previousCombat);
    }

    private AtomicInteger listen(int groupId, String source) throws Exception {
        var count = new AtomicInteger();
        var group = SceneGroup.of(groupId);
        var bindings = new SimpleBindings();
        bindings.put("resume", new TwoArgFunction() {
            @Override public LuaValue call(LuaValue context, LuaValue event) {
                if (event.get("param1").toint() == 123 && event.get("param2").toint() == 1)
                    count.incrementAndGet();
                return LuaValue.ZERO;
            }
        });
        var field = SceneGroup.class.getDeclaredField("bindings");
        field.setAccessible(true);
        field.set(group, bindings);
        var trigger = new SceneTrigger();
        trigger.setCurrentGroup(group);
        trigger.setName("CUTSCENE_END_" + groupId);
        trigger.setSource(source);
        trigger.setEvent(EVENT_CUTSCENE_END);
        trigger.setAction("resume");
        trigger.setTrigger_count(0);
        scripts.registerTrigger(trigger);
        return count;
    }

    private void finish(int id) throws Exception {
        scripts.finishCutscene(id);
        for (var delivery : deliveries) delivery.get(5, TimeUnit.SECONDS);
    }

    @Test
    void onlyTheRegisteredGroupAndMatchingSourceResumeOnce() throws Exception {
        var match = listen(41, "123");
        var mismatch = listen(42, "456");
        var other = listen(43, "123");
        scripts.registerCutscene(123, 41);
        scripts.registerCutscene(123, 41);
        scripts.registerCutscene(123, 42);
        finish(123);
        finish(123);
        assertEquals(2, deliveries.size());
        assertEquals(1, match.get());
        assertEquals(0, mismatch.get());
        assertEquals(0, other.get());
    }

    @Test
    void wildcardReceivesSuccessAndANewRegistrationCanReplay() throws Exception {
        var count = listen(41, "");
        for (int i = 0; i < 2; i++) {
            scripts.registerCutscene(123, 41);
            finish(123);
        }
        assertEquals(2, count.get());
    }

    @Test
    void unrelatedAndLateAcknowledgementsDoNotDispatch() throws Exception {
        scripts.registerCutscene(123, 41);
        finish(456);
        assertTrue(scripts.hasPendingCutscene(123));
        scripts.onDestroy();
        finish(123);
        assertTrue(deliveries.isEmpty());
    }
}
