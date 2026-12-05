package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.database.DatabaseHelper;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.server.threading.GameTaskQueues;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

public abstract class QuestSceneExec extends QuestExecHandler {
    @Override
    public final boolean execute(GameQuest quest, QuestData.QuestExecParam condition, String... params) {
        return executeAsync(quest, quest.getOwner().worldContext(), quest.getState(), params)
                .getNow(false);
    }

    public abstract CompletableFuture<Boolean> executeAsync(
            GameQuest quest, Player.WorldContext context, QuestState phase, String... params);

    /** The world effect returns the player update to apply after validating its receipt. */
    protected static CompletableFuture<Boolean> applyToScene(
            GameQuest quest, Player.WorldContext context, QuestState phase, int sceneId,
            Function<Scene, BooleanSupplier> effect) {
        var owner = quest.getOwner();
        var world = context.world();
        if (sceneId <= 0 || world == null || world.getHost() != owner) {
            return CompletableFuture.completedFuture(false);
        }
        return GameTaskQueues.WORLD.submit(world, () -> {
            if (!owner.isCurrent(context) || quest.getState() != phase || world.getHost() != owner) {
                return CompletableFuture.completedFuture(false);
            }
            var scene = world.getSceneById(sceneId);
            if (scene == null) return CompletableFuture.completedFuture(false);
            var scripts = scene.getScriptManager();
            var ready = new CompletableFuture<Boolean>();
            scripts.whenInitialized(ready::complete);
            return ready.thenCompose(initialized -> {
                if (!initialized) return CompletableFuture.completedFuture(false);
                return GameTaskQueues.WORLD.submit(world, () -> {
                    if (!owner.isCurrent(context) || quest.getState() != phase
                            || world.getHost() != owner || world.getScenes().get(sceneId) != scene
                            || scripts.isDestroyed()) return null;
                    return effect.apply(scene);
                }).thenCompose(receipt -> {
                    if (receipt == null) return CompletableFuture.completedFuture(false);
                    return GameTaskQueues.PLAYER.submit(owner.getUid(), () ->
                            owner.withCurrentWorldContext(context, () -> {
                                if (quest.getState() != phase || world.getHost() != owner
                                        || world.getScenes().get(sceneId) != scene
                                        || scripts.isDestroyed()) return false;
                                return DatabaseHelper.withPlayerWrites(owner.getUid(), receipt::getAsBoolean);
                            }));
                });
            });
        }).thenCompose(result -> result);
    }
}
