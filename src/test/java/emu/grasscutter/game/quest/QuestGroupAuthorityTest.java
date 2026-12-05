package emu.grasscutter.game.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.data.excels.scene.SceneData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.exec.ExecRefreshGroupSuite;
import emu.grasscutter.game.quest.exec.ExecRefreshGroupSuiteRandom;
import emu.grasscutter.game.quest.exec.ExecRegisterDynamicGroup;
import emu.grasscutter.game.systems.TestPlayers;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.game.world.World;
import emu.grasscutter.server.game.GameSession;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;

@ExtendWith(ServerResourceFixture.class)
@ResourceLock("GameData")
final class QuestGroupAuthorityTest {
    @Test
    void visitorReceivesHostQuestSuitesOnSceneEntry() {
        var server = TestPlayers.server();
        var host = new TestPlayers.TestPlayer(server, 10001);
        var visitor = new TestPlayers.TestPlayer(server, 10002);
        var world = new World(server, host);
        host.setWorld(world);
        visitor.setWorld(world);
        var data = new Gson().fromJson("{\"id\":3,\"type\":\"SCENE_WORLD\"}", SceneData.class);
        var scene = new Scene(world, data);
        var hostSuite = rememberSuite(host, 2);
        rememberSuite(visitor, 4);

        assertEquals(List.of(hostSuite), scene.loadGroupForQuest(visitor));
    }

    @Test
    void visitorQuestCannotResolveASharedSceneForGroupSuiteWrites() {
        var server = TestPlayers.server();
        var host = new TestPlayers.TestPlayer(server, 10001);
        var visitor = new TestPlayers.TestPlayer(server, 10002);
        var world = new World(server, host) {
            @Override
            public Scene getSceneById(int sceneId) {
                return fail("Guest group actions must stop before resolving a scene");
            }
        };
        visitor.setWorld(world);

        var data = new Gson().fromJson(
                "{\"subId\":999001,\"mainId\":999,\"finishCond\":[],\"failCond\":[]}", QuestData.class);
        var quest = new GameQuest(new GameMainQuest(visitor, 999), data);
        assertFalse(new ExecRefreshGroupSuite().execute(quest, null, "3", "133001,2"));
        assertFalse(new ExecRefreshGroupSuiteRandom().execute(quest, null, "3", "133001,2,3"));
        assertFalse(new ExecRegisterDynamicGroup().execute(quest, null, "3", "133001"));
    }

    @Test
    void contextCannotBeReusedAfterReturningToTheSameWorldOrSession() {
        var server = TestPlayers.server();
        var player = new TestPlayers.TestPlayer(server, 10001);
        var original = new World(server, player);
        var other = new World(server, player);
        player.getSession().setState(GameSession.SessionState.ACTIVE);
        player.setWorld(original);

        var context = player.worldContext();
        assertTrue(player.isCurrent(context));
        player.setWorld(other);
        player.setWorld(original);
        assertFalse(player.isCurrent(context));
        assertFalse(player.withCurrentWorldContext(context,
                () -> fail("A stale world receipt must not write player state")));

        var restored = player.worldContext();
        var session = player.getSession();
        player.setSession(new GameSession(server));
        player.setSession(session);
        assertFalse(player.isCurrent(restored));
    }

    private static QuestGroupSuite rememberSuite(Player player, int suite) {
        var record = QuestGroupSuite.of().scene(3).group(133001).suite(suite).build();
        var quest = new GameMainQuest(player, 999);
        quest.getQuestGroupSuites().add(record);
        player.getQuestManager().getMainQuests().put(999, quest);
        return record;
    }
}
