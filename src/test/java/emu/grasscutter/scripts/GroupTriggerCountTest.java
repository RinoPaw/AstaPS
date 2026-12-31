package emu.grasscutter.scripts;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class GroupTriggerCountTest {
    private TestWorld.TestScene scene;
    private SceneScriptManager manager;

    private ConfigGlobalCombat previousCombat;

    @AfterEach
    void restoreCombatConfig() {
        GameData.setConfigGlobalCombat(previousCombat);
    }

    @BeforeEach
    void setup() throws Exception {
        previousCombat = GameData.getConfigGlobalCombat();
        ScriptLoader.init();
        var config = Grasscutter.getConfig().server.game;
        boolean previous = config.enableScriptInBigWorld;
        config.enableScriptInBigWorld = false;
        try {
            scene = new TestWorld.TestScene(TestWorld.create(new TestWorld.TestPlayer()), 3, SceneType.SCENE_WORLD);
            manager = scene.getScriptManager();
        } finally {
            config.enableScriptInBigWorld = previous;
        }
    }

    private SceneTrigger trigger(int groupId) {
        var group = new SceneGroup();
        group.id = groupId;
        var t = new SceneTrigger();
        t.setCurrentGroup(group);
        t.setName("GADGET_STATE_CHANGE_101");
        t.setSource("");
        t.setEvent(EventType.EVENT_GADGET_STATE_CHANGE);
        t.setTrigger_count(2);
        return t;
    }

    private boolean registered(SceneTrigger t) {
        return manager.getTriggersByEvent(t.getEvent()).contains(t);
    }

    private void fire(SceneTrigger t) throws Exception {
        manager.callEvent(new ScriptArgs(t.currentGroup.id, t.getEvent(), 101))
                .get(5, TimeUnit.SECONDS);
    }

    @Test
    void sameNameInAnotherGroupHasAnIndependentBudget() throws Exception {
        var left = trigger(41);
        var right = trigger(42);
        manager.registerTrigger(left);
        manager.registerTrigger(right);
        fire(left);
        fire(right);
        assertTrue(registered(left));
        assertTrue(registered(right));
        fire(left);
        assertFalse(registered(left));
        assertTrue(registered(right));
        fire(right);
        assertFalse(registered(right));
    }

    @Test
    void restoringOneSnapshotCannotResetAnotherGroup() throws Exception {
        var left = trigger(41);
        var right = trigger(42);
        manager.restoreTriggerInvocation(left, 1);
        manager.restoreTriggerInvocation(right, 0);
        fire(left);
        assertFalse(registered(left));
        assertTrue(registered(right));
    }

    @Test
    void triggerIdentityIncludesItsGroupEvenOutsideHashCollections() {
        var first = trigger(41);
        assertNotEquals(first, trigger(42));
        assertEquals(first, trigger(41));
        assertEquals(first.hashCode(), trigger(41).hashCode());
    }
}
