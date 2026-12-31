package emu.grasscutter.scripts;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.game.entity.EntityRegion;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class RegionEventScopeTest {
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

    private SceneGroup group(int id) {
        var group = new SceneGroup();
        group.id = id;
        return group;
    }

    private EntityRegion region(SceneGroup group) {
        var data = new SceneRegion();
        data.group = group;
        data.config_id = 7001;
        data.pos = new Position(1, 2, 3);
        var entity = new EntityRegion(scene, data);
        manager.registerRegion(entity);
        return entity;
    }

    private SceneTrigger listen(SceneGroup group, int event) {
        var trigger = new SceneTrigger();
        trigger.setCurrentGroup(group);
        trigger.setName((event == EventType.EVENT_ENTER_REGION ? "ENTER" : "LEAVE") + "_REGION_7001");
        trigger.setSource("");
        trigger.setEvent(event);
        manager.registerTrigger(trigger);
        return trigger;
    }

    @Test
    void oneGroupCannotConsumeAnotherGroupsOneShotEnterOrLeave() throws Exception {
        for (int event : new int[] {EventType.EVENT_ENTER_REGION, EventType.EVENT_LEAVE_REGION}) {
            var a = listen(group(41), event);
            var b = listen(group(42), event);
            manager.callEvent(new ScriptArgs(41, event, 7001)).get(5, TimeUnit.SECONDS);
            assertFalse(manager.getTriggersByEvent(event).contains(a));
            assertTrue(manager.getTriggersByEvent(event).contains(b));
        }
    }

    @Test
    void playerCallbackRequiresALiveRegionInTheSameGroup() throws Exception {
        List<Integer> seen = new ArrayList<>();
        scene.getPlayers().add(new TestWorld.TestPlayer() {
            @Override public void onEnterRegion(SceneRegion region) { seen.add(region.getGroupId()); }
        });
        region(group(41));
        var actual = group(42);
        listen(actual, EventType.EVENT_ENTER_REGION);
        manager.callEvent(new ScriptArgs(42, EventType.EVENT_ENTER_REGION, 7001))
                .get(5, TimeUnit.SECONDS);
        assertTrue(seen.isEmpty());

        region(actual);
        listen(actual, EventType.EVENT_ENTER_REGION);
        manager.callEvent(new ScriptArgs(42, EventType.EVENT_ENTER_REGION, 7001))
                .get(5, TimeUnit.SECONDS);
        assertEquals(List.of(42), seen);
    }

    @Test
    void unloadingAnIdenticalRegionCannotRemoveANeighbor() {
        var a = region(group(41));
        var b = region(group(42));
        // Remove the second of two equal-shaped regions and then the remaining one.
        manager.deregisterRegion(b.getMetaRegion());
        assertSame(a, manager.getRegionById(a.getId()));
        assertNull(manager.getRegionById(b.getId()));
        var c = region(group(43));
        manager.deregisterRegion(a.getMetaRegion());
        assertSame(c, manager.getRegionById(c.getId()));
        assertNull(manager.getRegionById(a.getId()));
    }

    @Test
    void unscopedBroadcastStillReachesBothGroups() throws Exception {
        listen(group(41), EventType.EVENT_LEAVE_REGION);
        listen(group(42), EventType.EVENT_LEAVE_REGION);
        manager.callEvent(new ScriptArgs(0, EventType.EVENT_LEAVE_REGION, 7001))
                .get(5, TimeUnit.SECONDS);
        assertTrue(manager.getTriggersByEvent(EventType.EVENT_LEAVE_REGION).isEmpty());
    }
}
