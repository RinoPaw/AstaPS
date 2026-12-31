package emu.grasscutter.game.world;

import static org.junit.jupiter.api.Assertions.*;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.net.packet.BasePacket;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class QuestSkipWorldClockTest {
    static final class ClockPlayer extends Player {
        final QuestEventRecorder events = new QuestEventRecorder(this);
        final List<String> packets = new CopyOnWriteArrayList<>();
        final AtomicInteger saves = new AtomicInteger();
        public void save() { saves.incrementAndGet(); }
        public void sendPacket(BasePacket p) { packets.add(p.getClass().getSimpleName()); }
        public QuestManager getQuestManager() { return events.manager(); }
    }

    @Test void concurrentSkipsAdvanceOneLockedWorldAndNotifyBothPlayers() throws Exception {
        var host = new ClockPlayer();
        var guest = new ClockPlayer();
        var world = TestWorld.create(host);
        world.getPlayers().add(guest); guest.setWorld(world);
        var scene = new TestWorld.TestScene(world, 399194, SceneType.SCENE_WORLD);
        host.setScene(scene); guest.setScene(scene);
        var lock = World.class.getDeclaredField("timeLocked");
        lock.setAccessible(true); lock.setBoolean(world, true);
        world.changeTime(600000L);
        var barrier = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var work = (Callable<Void>) () -> {
                barrier.await();
                world.advanceQuestClock(now -> now + 60);
                return null;
            };
            var a = pool.submit(work); var b = pool.submit(work);
            barrier.countDown();
            a.get(5,TimeUnit.SECONDS); b.get(5,TimeUnit.SECONDS);
        }
        world.advanceQuestClock(now -> now);
        world.changeTime(0, 0);  // must remain locked
        assertEquals(720L, world.getTotalGameTimeMinutes());
        assertEquals(720000L, host.getPlayerGameTime());
        assertTrue(world.isTimeLocked());
        for (var p : List.of(host, guest)) {
            assertEquals(2, Collections.frequency(p.packets, "PacketPlayerGameTimeNotify"));
            assertEquals(2, Collections.frequency(p.packets, "PacketSceneTimeNotify"));
            assertEquals(List.of(QuestContent.QUEST_CONTENT_GAME_TIME_TICK,
                    QuestContent.QUEST_CONTENT_GAME_TIME_TICK), p.events.types());
        }
    }
}
