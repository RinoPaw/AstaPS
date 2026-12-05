package emu.grasscutter.database;

import emu.grasscutter.game.inventory.GameItem;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Orders item writes by their durable ID, including the first save and terminal deletion. */
final class ItemPersistenceService {
    private final DatabaseWriterManager writers;
    private final ExecutorService executor;
    private final Consumer<GameItem> save;
    private final Consumer<GameItem> delete;

    ItemPersistenceService(
            DatabaseWriterManager writers,
            ExecutorService executor,
            Consumer<GameItem> save,
            Consumer<GameItem> delete) {
        this.writers = writers;
        this.executor = executor;
        this.save = save;
        this.delete = delete;
    }

    void save(GameItem item) {
        writers.submitOrdered(executor, item.ensurePersistenceId(), prepareSave(item));
    }

    Runnable prepareSave(GameItem item) {
        var snapshot = item.snapshotForPersistence();
        return snapshot.getCount() > 0 && snapshot.getOwnerId() > 0
                ? () -> save.accept(snapshot)
                : () -> delete.accept(snapshot);
    }

    void delete(GameItem item) {
        writers.submitOrdered(executor, item.ensurePersistenceId(), prepareDelete(item));
    }

    Runnable prepareDelete(GameItem item) {
        item.ensurePersistenceId();
        return () -> delete.accept(item);
    }
}
