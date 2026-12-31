package emu.grasscutter.game.world;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.scripts.SceneScriptManager;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class SceneGroupLoadEventTest {
    private final List<Integer> events = new ArrayList<>();
    private final List<Integer> loads = new ArrayList<>();
    private final Map<Integer, SceneGroupInstance> instances = new HashMap<>();
    private TestWorld.TestScene scene;

    private ConfigGlobalCombat previousCombat;

    @AfterEach
    void restoreCombatConfig() {
        GameData.setConfigGlobalCombat(previousCombat);
    }

    @BeforeEach
    void setup() throws Exception {
        previousCombat = GameData.getConfigGlobalCombat();
        var config = Grasscutter.getConfig().server.game;
        boolean previous = config.enableScriptInBigWorld;
        config.enableScriptInBigWorld = false;
        try {
            var player = new TestWorld.TestPlayer();
            scene = new TestWorld.TestScene(TestWorld.create(player), 3, SceneType.SCENE_WORLD);
            var scripts = new SceneScriptManager(scene) {
                @Override public void loadGroupFromScript(SceneGroup group) {
                    loads.add(group.id);
                    instances.put(group.id, new SceneGroupInstance(group, player));
                }

                @Override public SceneGroupInstance getGroupInstanceById(int id) {
                    return instances.get(id);
                }

                @Override public SceneGroupInstance getCachedGroupInstanceById(int id) {
                    return null;
                }

                @Override public int restoreGroup(SceneGroupInstance instance, int suite) {
                    return 1;
                }

                @Override public Future<?> callEvent(ScriptArgs args) {
                    if (args.type == EventType.EVENT_GROUP_LOAD) events.add(args.getGroupId());
                    return CompletableFuture.completedFuture(null);
                }
            };
            scripts.getLoadedGroupSetPerBlock().put(1, new HashSet<>());
            var field = Scene.class.getDeclaredField("scriptManager");
            field.setAccessible(true);
            field.set(scene, scripts);
        } finally {
            config.enableScriptInBigWorld = previous;
        }
    }

    private SceneGroup group(int id) {
        var group = SceneGroup.of(id);
        group.block_id = 1;
        group.init_config = new SceneInitConfig();
        group.init_config.suite = 1;
        return group;
    }

    @Test
    void repeatRegistrationDoesNotReplayLoadActions() {
        var first = group(41);
        scene.onLoadGroup(List.of(first));
        scene.onLoadGroup(List.of(first, group(42)));
        assertEquals(List.of(41, 42), events);
    }

    @Test
    void duplicatedIdsOnlyInitializeAndDispatchOncePerBatch() {
        var first = group(41);
        scene.onLoadGroup(List.of(first, first, group(41)));
        assertEquals(List.of(41), loads);
        assertEquals(List.of(41), events);
    }

    @Test
    void missingInitialConfigDoesNotPublishASuccessfulLoad() {
        var invalid = group(41);
        invalid.init_config = null;
        scene.onLoadGroup(List.of(invalid, group(42)));
        assertEquals(List.of(42), events);
        assertFalse(scene.getLoadedGroups().contains(invalid));
    }

    @Test
    void aSubsequentActivationStillPublishesAnEvent() {
        var first = group(41);
        scene.onLoadGroup(List.of(first));
        scene.getLoadedGroups().remove(first);
        scene.onLoadGroup(List.of(first));
        assertEquals(List.of(41, 41), events);
    }
}
