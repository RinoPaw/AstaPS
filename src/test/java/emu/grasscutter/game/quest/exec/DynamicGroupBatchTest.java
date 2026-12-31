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
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class DynamicGroupBatchTest {
    private final List<Integer> loaded = new ArrayList<>();
    private final List<Integer> removed = new ArrayList<>();
    private int saves;
    private GameMainQuest parent;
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
            scene = new TestWorld.TestScene(world, 3, SceneType.SCENE_WORLD) {
                @Override public int loadDynamicGroup(int id) {
                    loaded.add(id);
                    return id == 99 ? -1 : 1;
                }
                @Override public boolean unregisterDynamicGroup(int id) {
                    removed.add(id);
                    return id != 99;
                }
            };
        } finally {
            config.enableScriptInBigWorld = previous;
        }
        player.setScene(scene);
        world.getScenes().put(3, scene);
        parent = new GameMainQuest(player, 990501) {
            @Override public void save() { saves++; }
        };
        quest = new GameQuest(parent, JsonUtils.decode(
                "{mainId:990501,subId:99050101,finishCond:[],failCond:[]}", QuestData.class));
    }

    @Test
    void repeatedSceneIdsPairByPositionAndKeepAnExistingOverride() {
        var handler = new ExecRegisterDynamicGroup();
        assertTrue(handler.execute(quest, null, "3,3,3", "10, 11,10"));
        assertEquals(List.of(10, 11), loaded);
        var saved = parent.getQuestGroupSuites();
        assertEquals(2, saved.size());
        assertEquals(1, saves);
        saved.getFirst().setSuite(4);
        assertTrue(handler.execute(quest, null, "3", "10"));
        assertEquals(2, saved.size());
        assertEquals(4, saved.getFirst().getSuite());
        assertEquals(1, saves);
    }

    @Test
    void singleRegistrationAndCleanupPersistBeforeReturning() {
        assertTrue(new ExecRegisterDynamicGroup().execute(quest, null, "3", "10"));
        assertEquals(1, saves);
        assertTrue(new ExecUnregisterDynamicGroup().execute(quest, null, "10"));
        assertTrue(parent.getQuestGroupSuites().isEmpty());
        assertEquals(2, saves);
    }

    @Test
    void cleanupDeduplicatesWithoutTreatingFlagsAsIdsOrRemovingOtherScenes() {
        var saved = parent.getQuestGroupSuites();
        for (int id : List.of(10, 99, 11))
            saved.add(QuestGroupSuite.of().scene(3).group(id).suite(1).build());
        saved.add(QuestGroupSuite.of().scene(4).group(10).suite(1).build());
        assertFalse(new ExecUnregisterDynamicGroup().execute(quest, null, "10,99,11,10", "1", "123"));
        assertEquals(List.of(10, 99, 11), removed);
        assertEquals(List.of(99, 10), saved.stream().map(QuestGroupSuite::getGroup).toList());
        assertEquals(4, saved.getLast().getScene());
        assertEquals(1, saves);
    }

    @Test
    void failedGroupDoesNotDiscardLaterSuccessfulChanges() {
        assertFalse(new ExecRegisterDynamicGroup().execute(quest, null, "3,3", "99,11"));
        assertEquals(List.of(99, 11), loaded);
        assertEquals(11, parent.getQuestGroupSuites().getFirst().getGroup());
        assertEquals(1, saves);
    }

    @Test
    void malformedListsDoNotStartSceneMutations() {
        var register = new ExecRegisterDynamicGroup();
        assertFalse(register.execute(quest, null, "3", "10,11"));
        assertFalse(register.execute(quest, null, "3,0", "10,11"));
        for (var input : List.of("10,", "10,bad", "10,0", "10,-1")) {
            assertFalse(register.execute(quest, null, "3,3", input));
            assertFalse(new ExecUnregisterDynamicGroup().execute(quest, null, input));
        }
        assertTrue(loaded.isEmpty());
        assertTrue(removed.isEmpty());
        assertEquals(0, saves);
    }
}
