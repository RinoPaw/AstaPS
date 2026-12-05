package emu.grasscutter.server.threading;

import emu.grasscutter.game.world.World;
import java.util.concurrent.Executors;

public final class GameTaskQueues {
    private static final int WORKERS = Math.clamp(Runtime.getRuntime().availableProcessors(), 2, 8);

    public static final KeyedTaskQueue<Integer> PLAYER = create("player");
    public static final KeyedTaskQueue<World> WORLD = create("world");

    private GameTaskQueues() {}

    private static <K> KeyedTaskQueue<K> create(String name) {
        return new KeyedTaskQueue<>(
                Executors.newFixedThreadPool(WORKERS, Thread.ofPlatform().daemon().name(name + "-", 1).factory()));
    }
}
