package emu.grasscutter.game.activity.leylinechallenge;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.data.GameData;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.systems.TestPlayers;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.PlayerQuitDungeonRspOuterClass.PlayerQuitDungeonRsp;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameServer;
import emu.grasscutter.server.packet.recv.HandlerPlayerQuitDungeonReq;
import emu.grasscutter.server.scheduler.ServerTaskScheduler;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StygianExitTest {
    @Test
    void completedSoloRunCanRetryAfterRejectedReturn() throws Exception {
        var server = TestPlayers.server();
        var scheduler = GameServer.class.getDeclaredField("scheduler");
        scheduler.setAccessible(true);
        scheduler.set(server, new ServerTaskScheduler());
        var player = new TestPlayers.TestPlayer(server, 42);
        player.getSession().setPlayer(player);
        var world = TestWorld.create(player);
        var room = new TestWorld.TestScene(world, 30002, SceneType.SCENE_DUNGEON);
        player.setScene(room);
        room.getPlayers().add(player);
        int destination = 912345;
        player.setPrevSceneForDungeon(destination);
        var scenes = GameData.getSceneDataMap();
        var previous = scenes.put(destination, TestWorld.sceneData(destination, SceneType.SCENE_WORLD));
        var runsField = LeyLineChallengeCombat.class.getDeclaredField("RUNS");
        runsField.setAccessible(true);
        var runs = (Map<?, ?>) runsField.get(null);
        try {
            // Drive just the three completed rounds without loading a live boss roster.
            LeyLineChallengeCombat.scheduleStart(player, 1, 1);
            var run = runs.get(room);
            var field = run.getClass().getDeclaredField("rounds");
            field.setAccessible(true);
            var rounds = (StygianRounds) field.get(run);
            for (int boss = 1; boss <= 3; boss++) {
                assertTrue(rounds.start(boss));
                assertTrue(rounds.defeated(boss));
            }

            var handler = new HandlerPlayerQuitDungeonReq();
            world.transferResult = false;
            handler.handle(player.getSession(), new byte[0], new byte[0]);
            assertEquals(1, world.transfers.size());
            assertSame(run, runs.get(room));
            assertEquals(StygianRounds.Phase.COMPLETE, rounds.phase());
            var failure = player.sent.getLast();
            assertEquals(PacketOpcodes.PlayerQuitDungeonRsp, failure.getOpcode());
            assertEquals(Retcode.RET_DUNGEON_QUIT_FAIL_VALUE,
                    PlayerQuitDungeonRsp.parseFrom(failure.getData()).getRetcode());

            world.transferResult = true;
            handler.handle(player.getSession(), new byte[0], new byte[0]);
            assertEquals(2, world.transfers.size());
            assertEquals(destination, world.transfers.getLast().getSceneId());
            assertFalse(runs.containsKey(room));
            assertEquals(StygianRounds.Phase.EXITED, rounds.phase());
            assertEquals(PacketOpcodes.PlayerQuitDungeonRsp, player.sent.getLast().getOpcode());
            assertNull(player.sent.getLast().getData());
        } finally {
            runs.remove(room);
            if (previous == null) scenes.remove(destination);
            else scenes.put(destination, previous);
        }
    }
}
