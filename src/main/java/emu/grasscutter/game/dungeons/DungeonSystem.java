package emu.grasscutter.game.dungeons;

import emu.grasscutter.*;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.ScenePointEntry;
import emu.grasscutter.data.excels.dungeon.*;
import emu.grasscutter.game.dungeons.fallback.MissingDomainFallbackManager;
import emu.grasscutter.game.dungeons.handlers.DungeonBaseHandler;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.game.tower.TowerAbyssFix;
import emu.grasscutter.game.world.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.Uint32PairOuterClass.Uint32Pair;
import emu.grasscutter.server.game.*;
import emu.grasscutter.server.packet.send.PacketDungeonEntryInfoRsp;
import it.unimi.dsi.fastutil.ints.*;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;

public final class DungeonSystem extends BaseGameSystem {
    private static final BasicDungeonSettleListener basicDungeonSettleObserver =
            new BasicDungeonSettleListener();
    private final Int2ObjectMap<DungeonBaseHandler> passCondHandlers;

    public DungeonSystem(GameServer server) {
        super(server);

        this.passCondHandlers = new Int2ObjectOpenHashMap<>();
        this.registerHandlers();
    }

    public void registerHandlers() {
        this.registerHandlers(this.passCondHandlers, DungeonBaseHandler.class);
    }

    public <T> void registerHandlers(Int2ObjectMap<T> map, Class<T> clazz) {
        var handlerClasses = Grasscutter.reflector.getSubTypesOf(clazz);
        for (var obj : handlerClasses) {
            this.registerHandler(map, obj);
        }
    }

    public <T> void registerHandler(Int2ObjectMap<T> map, Class<? extends T> handlerClass) {
        try {
            DungeonValue opcode = handlerClass.getAnnotation(DungeonValue.class);

            if (opcode == null || opcode.value() == null) {
                return;
            }

            map.put(opcode.value().ordinal(), handlerClass.getDeclaredConstructor().newInstance());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Sends the entry info for the given dungeon point to the player.
     *
     * @param player The player to send the entry info to.
     * @param pointId The dungeon point ID.
     */
    public void sendEntryInfoFor(Player player, int pointId, int sceneId) {
        sendEntryInfoFor(
                player,
                List.of(Uint32Pair.newBuilder().setKey(sceneId).setValue(pointId).build()),
                false);
    }

    public void sendEntryInfoFor(
            Player player, Collection<Uint32Pair> scenePoints, boolean entryList) {
        var entries = new LinkedHashMap<ScenePointEntry, List<Integer>>();
        for (var scenePoint : new java.util.LinkedHashSet<>(scenePoints)) {
            int sceneId = scenePoint.getKey() > 0 ? scenePoint.getKey() : player.getSceneId();
            var entry = GameData.getScenePointEntryById(sceneId, scenePoint.getValue());
            if (entry == null || !"DungeonEntry".equals(entry.getPointData().getType())) continue;
            entries.put(entry, player.getQuestManager().questsForDungeon(entry));
        }
        player.sendPacket(new PacketDungeonEntryInfoRsp(entries, player.getLevel(), entryList));
    }

    public boolean triggerCondition(
            DungeonPassConfigData.DungeonPassCondition condition, int... params) {
        var handler = passCondHandlers.get(condition.getCondType().ordinal());

        if (handler == null) {
            Grasscutter.getLogger()
                    .debug("Could not trigger condition {} at {}", condition.getCondType(), params);
            return false;
        }

        return handler.execute(condition, params);
    }

    public boolean enterDungeon(Player player, int pointId, int dungeonId, boolean savePrevious) {
        DungeonData data = GameData.getDungeonDataMap().get(dungeonId);

        if (data == null) {
            return false;
        }
        Grasscutter.getLogger()
                .debug(
                        "{} ({}) is trying to enter dungeon {}.",
                        player.getNickname(),
                        player.getUid(),
                        dungeonId);

        var sceneId = data.getSceneId();
        var origin = player.getScene();
        var originPos = new Position(player.getPosition());
        if (!player.getWorld().transferPlayerToScene(player, sceneId, data)) {
            return false;
        }
        var scene = player.getScene();
        // The scene's own origin dies with it, and a dungeon scene is deregistered as soon as the
        // last player leaves - so keep the origin on the player, who does survive the logout.
        // Player.onLogin() reads this pair instead of restoring a login into an empty dungeon
        // shell. Only world scenes qualify, so a home or activity handoff cannot record one.
        if (origin != null && origin.getSceneType() == SceneType.SCENE_WORLD) {
            player.setPrevSceneForDungeon(origin.getId());
            player.setPrevPosForDungeon(originPos);
        }
        synchronized (scene) {
            var currentRun = scene.getDungeonManager();
            boolean joinsExistingRun =
                    currentRun != null
                            && currentRun.getDungeonData().getId() == dungeonId
                            && scene.getPlayerCount() > 1;
            if (savePrevious && !joinsExistingRun) {
                if (origin != null) {
                    scene.setPrevScene(
                            origin.getSceneType() == SceneType.SCENE_WORLD
                                    ? origin.getId()
                                    : origin.getPrevScene());
                }
                scene.setPrevScenePoint(pointId);
            }
            if (!joinsExistingRun) {
                scene.setDungeonManager(new DungeonManager(scene, data));
                MissingDomainFallbackManager.install(scene, data);
                scene.addDungeonSettleObserver(basicDungeonSettleObserver);
            }
        }
        if (DomainDungeonHelper.isDomainScene(scene)) {
            DomainDungeonHelper.onPlayerEnterDomain(player);
        }

        return true;
    }

    /** Normal scene settlement, never a direct first-pass or statue-reward grant.
     * Only ordinary plot instances can be opened outside an activity context. */
    public boolean finishForQuestSkip(Player player, int id, java.util.function.BooleanSupplier stillRequired) {
        var progress = player.getPlayerProgress();
        if (progress.hasCompletedDungeon(id)) return true;
        var world = player.getWorld();
        var origin = player.getScene();
        var data = GameData.getDungeonDataMap().get(id);
        if (world == null || world.isMultiplayer() || world.getHost() != player
                || world.getPlayers().size() != 1 || origin == null || data == null || !stillRequired.getAsBoolean())
            return false;
        var originalRun = origin.getDungeonManager();
        boolean matching = originalRun != null && originalRun.getDungeonData().getId() == id && !originalRun.isEnded();
        var returnPos = new Position(player.getPosition());
        if (!matching) {
            if (origin.getSceneType() != SceneType.SCENE_WORLD || data.getType() !=
                    emu.grasscutter.game.dungeons.enums.DungeonType.DUNGEON_PLOT) return false;
            if (!enterDungeon(player, 0, id, true)) return false; // respects PlayerTeleportEvent veto
        }
        var scene = player.getScene();
        var run = scene == null ? null : scene.getDungeonManager();
        int token = player.getEnterSceneToken();
        if (run == null || run.getDungeonData().getId() != id || scene.getWorld() != world
                || scene.getPlayerCount() != 1 || !scene.getPlayers().contains(player)) return false;
        boolean succeeded = false;
        boolean returned = true;
        try {
            boolean ready = run.awaitQuestSkipEntry(player, token);
            if (!progress.hasCompletedDungeon(id) && ready && stillRequired.getAsBoolean()
                    && player.getWorld() == world && player.getScene() == scene && scene.getDungeonManager() == run
                    && player.getEnterSceneToken() == token && scene.getPlayerCount() == 1
                    && scene.getPlayers().contains(player) && !run.isEnded()) run.finishDungeon();
            succeeded = progress.hasCompletedDungeon(id);
            if (succeeded) player.save();
        } finally {
            if (!matching && player.isOnline() && player.getWorld() == world && player.getScene() == scene
                    && scene.getDungeonManager() == run && player.getEnterSceneToken() == token
                    && scene.getPlayerCount() == 1 && scene.getPlayers().contains(player)) {
                returned = exitAndAwaitWorld(player, scene, origin.getId(), returnPos);
            }
        }
        return succeeded && returned;
    }

    /** A required run already settled in-place may be left before entering the next required run. */
    public boolean leaveSettledQuestRun(Player p, java.util.Set<Integer> required) {
        var scene = p.getScene();
        var run = scene == null ? null : scene.getDungeonManager();
        if (run == null || !run.isEnded() || !required.contains(run.getDungeonData().getId())) return true;
        if (scene.getPlayerCount() != 1 || !scene.getPlayers().contains(p) || scene.getWorld().isMultiplayer())
            return false;
        return exitAndAwaitWorld(p, scene, null, null);
    }

    private boolean exitAndAwaitWorld(Player player, Scene scene, Integer fallbackId, Position fallbackPos) {
        var world = scene.getWorld();
        var exit = exitDungeon(player, fallbackId, fallbackPos);
        if (exit == null) return false;
        try {
            exit.get(10, java.util.concurrent.TimeUnit.SECONDS);
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(45);
            while (player.isOnline() && player.getWorld() == world && player.getScene() != scene
                    && System.nanoTime() < deadline) {
                if (player.getScene() == null || player.getScene().getSceneType() != SceneType.SCENE_WORLD) return false;
                if (player.hasAcknowledgedPostEntry(player.getScene(), player.getEnterSceneToken())) return true;
                Thread.sleep(100);
            }
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); return false;
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException
                | java.util.concurrent.CancellationException failed) { return false; }
    }

    /** used in tower dungeons handoff */
    public boolean handoffDungeon(
            Player player, int dungeonId, List<DungeonSettleListener> dungeonSettleListeners) {
        DungeonData data = GameData.getDungeonDataMap().get(dungeonId);

        if (data == null) {
            return false;
        }
        Grasscutter.getLogger()
                .info(
                        "{}({}) is trying to enter tower dungeon {}",
                        player.getNickname(),
                        player.getUid(),
                        dungeonId);

        Scene current = player.getScene();
        if (current != null
                && current.getSceneType() == SceneType.SCENE_DUNGEON
                && (TowerAbyssFix.isInTowerDungeon(player)
                        || (current.getDungeonManager() != null
                                && current.getDungeonManager().isTowerDungeon()))) {
            TowerAbyssFix.endChallengeUi(player);
        }

        if (!player.getWorld().transferPlayerToScene(player, data.getSceneId(), data)) {
            return false;
        }
        var scene = player.getScene();
        var dungeonManager = new DungeonManager(scene, data);
        dungeonManager.setTowerDungeon(true);
        scene.setDungeonManager(dungeonManager);
        dungeonSettleListeners.forEach(scene::addDungeonSettleObserver);
        return true;
    }

    public static boolean setQuestDungeonExit(
            Player player, int dungeonId, int sceneId, int pointId) {
        if (dungeonId <= 0
                || !GameData.getDungeonDataMap().containsKey(dungeonId)
                || resolveQuestDungeonExit(sceneId, pointId) == null) {
            return false;
        }
        if (player.getPlayerProgress().setQuestDungeonExit(dungeonId, sceneId, pointId)) {
            player.save();
        }
        return true;
    }

    private static ScenePointEntry resolveQuestDungeonExit(int sceneId, int pointId) {
        // Scene point keys use 16 bits for the point ID.
        if (sceneId <= 0 || pointId <= 0 || pointId > 0xffff) return null;
        var scene = GameData.getSceneDataMap().get(sceneId);
        if (scene == null || scene.getSceneType() != SceneType.SCENE_WORLD) return null;

        var entry = GameData.getScenePointEntryById(sceneId, pointId);
        if (entry == null || entry.getSceneId() != sceneId) return null;
        var point = entry.getPointData();
        if (!"DungeonExit".equals(point.getType())) return null;

        var position = point.getTranPos();
        if (position == null
                || !Float.isFinite(position.getX())
                || !Float.isFinite(position.getY())
                || !Float.isFinite(position.getZ())) {
            return null;
        }
        return entry;
    }

    public void exitDungeon(Player player) {
        exitDungeon(player, null, null);
    }

    private java.util.concurrent.Future<?> exitDungeon(
            Player player, Integer entryScene, Position entryPos) {
        Scene scene = player.getScene();

        if (scene == null || scene.getSceneType() != SceneType.SCENE_DUNGEON) {
            return null;
        }

        // Get previous scene
        int prevScene = entryScene != null ? entryScene : (scene.getPrevScene() > 0 ? scene.getPrevScene() : 3);

        // Get previous position
        DungeonManager dungeonManager = scene.getDungeonManager();
        DungeonData dungeonData = dungeonManager != null ? dungeonManager.getDungeonData() : null;
        boolean guestLeavingSharedRun = scene.getHost() != player && scene.getPlayerCount() > 1;
        Position prevPos = new Position(entryPos != null ? entryPos : GameConstants.START_POSITION);
        boolean towerDungeon =
                (dungeonManager != null && dungeonManager.isTowerDungeon())
                        || TowerAbyssFix.isInTowerDungeon(player);

        if (towerDungeon) {
            prevScene = TowerAbyssFix.resolveExitScene(player, prevScene);
            prevPos =
                    TowerAbyssFix.resolveExitPosition(player, prevScene, scene.getPrevScenePoint());
            player.getRotation().set(TowerAbyssFix.resolveExitRotation(player));
        }

        if (dungeonData != null) {
            if (!towerDungeon) {
                var target =
                        scene.getHost() == player
                                ? player.getPlayerProgress()
                                        .getQuestDungeonExit(dungeonData.getId())
                                : null;
                var entry =
                        target == null
                                ? null
                                : resolveQuestDungeonExit(target.getSceneId(), target.getPointId());
                if (entry != null) {
                    prevScene = entry.getSceneId();
                } else {
                    entry = GameData.getScenePointEntryById(prevScene, scene.getPrevScenePoint());
                }
                if (entry != null && entry.getPointData().getTranPos() != null) {
                    prevPos.set(entry.getPointData().getTranPos());
                }
            }
            if (!dungeonManager.isEnded() && !dungeonManager.isFinishedSuccessfully()) {
                if (guestLeavingSharedRun) {
                    player.getQuestManager()
                            .queueEvent(
                                    QuestContent.QUEST_CONTENT_FAIL_DUNGEON, dungeonData.getId());
                } else {
                    dungeonManager.quitDungeon();
                }
            }

            if (guestLeavingSharedRun) {
                // Only clear this player's activity trials while the shared run continues.
                if (dungeonManager.trialTeam != null) {
                    player.getTeamManager().removeTrialAvatar();
                }
            } else {
                dungeonManager.unsetTrialTeam(player);
            }
        }
        // clean temp team if it has
        if (!player.getTeamManager().cleanTemporaryTeam()) {
            // no temp team. Will use real current team, but check
            // for any dead avatar to prevent switching into them.
            player.getTeamManager().checkCurrentAvatarIsAlive(null);
        }
        if (towerDungeon) {
            TowerAbyssFix.endChallengeUi(player);
            TowerAbyssFix.clearEntry(player);
            player.getTowerManager().clearAbyssResume();
            player.getTowerManager().clearLevelEntityConfigs();
            // Finishing a floor advances CurLevelRecord to the next floor; without clearing it the
            // abyss UI thinks a run is still active and blocks reward claiming with the "continue
            // challenge?" prompt.
            player.sendPacket(
                    emu.grasscutter.server.packet.send.PacketTowerCurLevelRecordChangeNotify
                            .empty());
        }
        player.getTowerManager().clearEntry();
        if (dungeonManager != null && !guestLeavingSharedRun) {
            dungeonManager.setTowerDungeon(false);
        }

        // Transfer player back to world after a small delay.
        // This wait is important for avoiding double teleports,
        // which specifically happen when player quits a dungeon
        // by teleporting to map waypoints.
        // From testing, 200ms seem reasonable.
        return player.getWorld().queueTransferPlayerToScene(player, prevScene, prevPos, 200);
    }

    public boolean restartDungeon(Player player) {
        var scene = player == null ? null : player.getScene();
        if (scene == null) return false;
        var dungeonManager = scene.getDungeonManager();
        if (dungeonManager == null
                || dungeonManager.getDungeonData() == null
                || !scene.getPlayers().contains(player)) return false;

        // 与领奖使用同一把锁，旧实例退出前不能再结算一次。
        synchronized (dungeonManager) {
            if (player.getScene() != scene || scene.getDungeonManager() != dungeonManager)
                return false;
            var dungeonData = dungeonManager.getDungeonData();
            var sceneId = dungeonData.getSceneId();
            var isTower = dungeonManager.isTowerDungeon();
            var participants = List.copyOf(scene.getPlayers());
            var prevScene = scene.getPrevScene();
            var pointId = scene.getPrevScenePoint();

            if (isTower || TowerAbyssFix.isInTowerDungeon(player)) {
                TowerAbyssFix.endChallengeUi(player);
                var tower = player.getTowerManager();
                tower.onEnd();
                tower.restartCurrentChamber();
            }

            if (participants.size() > 1) {
                // 多人重开保留原有整队迁移流程。
                dungeonManager.restartDungeon();
                scene.setDontDestroyWhenEmpty(false);
                DungeonRestartParticipants.detachAll(scene.getPlayers(), scene::removePlayer);
            }
            // 单人由 World 在传送通过检查后销毁旧场景，失败时保留原进度。
            Scene restartedScene = null;
            int restored = 0;
            boolean requesterRestored = false;
            for (var participant : participants) {
                if (participant.getWorld() == null
                        || !participant
                                .getWorld()
                                .transferPlayerToScene(participant, sceneId, dungeonData)) {
                    Grasscutter.getLogger()
                            .warn(
                                    "Dungeon restart transfer failed uid={} dungeon={} scene={}",
                                    participant.getUid(),
                                    dungeonData.getId(),
                                    sceneId);
                    continue;
                }
                var joinedScene = participant.getScene();
                if (joinedScene == null
                        || joinedScene == scene
                        || joinedScene.getId() != sceneId
                        || (restartedScene != null && joinedScene != restartedScene)) continue;
                if (restartedScene == null) {
                    restartedScene = joinedScene;
                    restartedScene.setPrevScene(prevScene);
                    restartedScene.setPrevScenePoint(pointId);
                    var newManager = new DungeonManager(restartedScene, dungeonData);
                    newManager.setTowerDungeon(isTower);
                    restartedScene.setDungeonManager(newManager);
                    if (isTower) {
                        restartedScene.addDungeonSettleObserver(new TowerDungeonSettleListener());
                    } else {
                        MissingDomainFallbackManager.install(restartedScene, dungeonData);
                        restartedScene.addDungeonSettleObserver(basicDungeonSettleObserver);
                    }
                }
                if (isTower) {
                    TowerAbyssFix.prepareFirstChamber(participant);
                    participant.getTowerManager().notifyCurLevelRecordChange();
                } else if (DomainDungeonHelper.isDomainScene(joinedScene)) {
                    DomainDungeonHelper.onPlayerEnterDomain(participant);
                }
                restored++;
                if (participant == player) requesterRestored = true;
            }
            Grasscutter.getLogger()
                    .info(
                            "Dungeon restart uid={} dungeon={} scene={} restored={}/{}",
                            player.getUid(),
                            dungeonData.getId(),
                            sceneId,
                            restored,
                            participants.size());
            return requesterRestored && restored == participants.size();
        }
    }
}
