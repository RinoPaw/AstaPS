package emu.grasscutter.game.quest;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.data.excels.world.LevelTagData;
import emu.grasscutter.data.excels.world.LevelTagGroupData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.TeamManager;
import emu.grasscutter.game.quest.content.ContentCurrentState;
import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.exec.ExecChangeSceneLevelTag;
import emu.grasscutter.game.quest.exec.ExecGrantTrialAvatarAndLockTeam;
import emu.grasscutter.game.quest.exec.ExecLockAvatarTeam;
import emu.grasscutter.game.quest.exec.ExecLockMirrorAvatarTeam;
import emu.grasscutter.game.quest.exec.ExecUnlockAvatarTeam;
import emu.grasscutter.game.quest.exec.ExecUnlockMirrorAvatarTeam;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.utils.JsonUtils;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for quest team lock/unlock/mirror execs and scene level tag exec/content (#253).
 */
final class QuestTeamAndLevelTagTest {
    private static final int TAG_INITIAL = 999001;
    private static final int TAG_SWITCHED = 999002;
    private static final int TAG_OTHER_GROUP = 999010;
    private static final int GROUP_MAIN = 9991;
    private static final int GROUP_OTHER = 9992;

    @AfterEach
    void cleanup() {
        GameData.getLevelTagDataMap().remove(TAG_INITIAL);
        GameData.getLevelTagDataMap().remove(TAG_SWITCHED);
        GameData.getLevelTagDataMap().remove(TAG_OTHER_GROUP);
        GameData.getLevelTagGroupDataMap().remove(GROUP_MAIN);
        GameData.getLevelTagGroupDataMap().remove(GROUP_OTHER);
    }

    @Test
    @DisplayName("Level tag transitions update active tags, scene tags, and SCENE_LEVEL_TAG_EQ")
    void levelTagTransitionsUpdateActiveStateAndSceneTags() {
        registerLevelTag(
                TAG_INITIAL,
                """
                {"ID":999001,"sceneId":5,"addSceneTagIdList":[1201],"removeSceneTagIdList":[1202]}
                """);
        registerLevelTag(
                TAG_SWITCHED,
                """
                {"ID":999002,"sceneId":5,"addSceneTagIdList":[1202,1203],"removeSceneTagIdList":[1201]}
                """);
        registerLevelTag(
                TAG_OTHER_GROUP,
                """
                {"ID":999010,"sceneId":3,"addSceneTagIdList":[2001],"removeSceneTagIdList":[]}
                """);
        registerLevelTagGroup(
                GROUP_MAIN,
                """
                {"ID":9991,"levelTagGroupList":[{"levelTagIdList":[999001,999002]}],"DDHPDJNLNJC":[999001]}
                """);
        registerLevelTagGroup(
                GROUP_OTHER,
                """
                {"ID":9992,"levelTagGroupList":[{"levelTagIdList":[999010]}],"DDHPDJNLNJC":[]}
                """);

        var player = quietPlayer();
        player.getSceneTags().computeIfAbsent(5, k -> new java.util.HashSet<>()).add(1201);
        var quest = stubQuest(player, 40065, 4006509);
        var exec = new ExecChangeSceneLevelTag();
        var content = new ContentCurrentState();

        // Default initial tag is active before any switch.
        assertTrue(ContentCurrentState.checkOnStart(QuestContent.QUEST_CONTENT_SCENE_LEVEL_TAG_EQ));
        assertTrue(content.execute(quest, levelTagCond(TAG_INITIAL), ""));
        assertFalse(content.execute(quest, levelTagCond(TAG_SWITCHED), ""));
        assertFalse(content.execute(quest, levelTagCond(0), ""));

        // Switching to TAG_SWITCHED deactivates TAG_INITIAL and swaps scene tags.
        assertTrue(exec.execute(quest, null, String.valueOf(TAG_SWITCHED)));
        assertFalse(content.execute(quest, levelTagCond(TAG_INITIAL), ""));
        assertTrue(content.execute(quest, levelTagCond(TAG_SWITCHED), "", TAG_SWITCHED));
        assertFalse(content.execute(quest, levelTagCond(TAG_SWITCHED), "", TAG_INITIAL));
        assertFalse(player.getProgressManager().checkSceneTag(5, 1201));
        assertTrue(player.getProgressManager().checkSceneTag(5, 1202));
        assertTrue(player.getProgressManager().checkSceneTag(5, 1203));

        // Independent group stays active alongside GROUP_MAIN.
        assertTrue(exec.execute(quest, null, String.valueOf(TAG_OTHER_GROUP)));
        assertEquals(
                Set.of(TAG_SWITCHED, TAG_OTHER_GROUP),
                player.getPlayerProgress().getActiveLevelTagIds());
        assertTrue(content.execute(quest, levelTagCond(TAG_SWITCHED), ""));
        assertTrue(content.execute(quest, levelTagCond(TAG_OTHER_GROUP), ""));
        assertTrue(player.getProgressManager().checkSceneTag(3, 2001));

        // Invalid or unknown level tags fail cleanly without mutating state.
        assertFalse(exec.execute(quest, null, "0"));
        assertFalse(exec.execute(quest, null, "bad"));
        assertFalse(exec.execute(quest, null, "9999999"));
        assertEquals(
                Set.of(TAG_SWITCHED, TAG_OTHER_GROUP),
                player.getPlayerProgress().getActiveLevelTagIds());
    }

    @Test
    @DisplayName(
            "Entering or relogging into a scene replays missing level-tag groups using the world host")
    void loadActiveLevelTagGroupsForSceneReplaysOnlyMatchingSceneGroups() {
        registerLevelTag(
                TAG_INITIAL,
                """
                {"ID":999001,"sceneId":5,"addSceneTagIdList":[],"loadDynamicGroupList":[199009999]}
                """);
        registerLevelTag(
                TAG_SWITCHED,
                """
                {"ID":999002,"sceneId":5,"addSceneTagIdList":[1202],"loadDynamicGroupList":[199004046,199004047]}
                """);
        registerLevelTag(
                TAG_OTHER_GROUP,
                """
                {"ID":999010,"sceneId":3,"addSceneTagIdList":[],"loadDynamicGroupList":[133001001]}
                """);

        var player = quietPlayer();
        var quest = stubQuest(player, 40065, 4006509);
        var exec = new ExecChangeSceneLevelTag();
        assertTrue(exec.execute(quest, null, String.valueOf(TAG_SWITCHED)));
        assertTrue(exec.execute(quest, null, String.valueOf(TAG_OTHER_GROUP)));

        var loadedScene5 = new ArrayList<Integer>();
        var scene5 = stubScene(5, loadedScene5);
        int count5 = player.getProgressManager().loadActiveLevelTagGroupsForScene(scene5);
        assertEquals(2, count5);
        assertEquals(List.of(199004046, 199004047), loadedScene5);

        // Same-scene teleport reuses the Scene instance and must not reload already-loaded groups.
        assertEquals(0, player.getProgressManager().loadActiveLevelTagGroupsForScene(scene5));
        assertEquals(List.of(199004046, 199004047), loadedScene5);

        var loadedScene3 = new ArrayList<Integer>();
        var scene3 = stubScene(3, loadedScene3);
        int count3 = player.getProgressManager().loadActiveLevelTagGroupsForScene(scene3);
        assertEquals(1, count3);
        assertEquals(List.of(133001001), loadedScene3);

        // Co-op: guest has TAG_INITIAL on scene 5, host has TAG_SWITCHED on scene 5.
        // Guest's own manager refuses to mutate the host's scene, while scene-entry helper loads
        // only the host's active level-tag groups when the guest arrives first.
        var guest = quietPlayer();
        var guestQuest = stubQuest(guest, 40065, 4006509);
        assertTrue(exec.execute(guestQuest, null, String.valueOf(TAG_INITIAL)));

        var hostWorld =
                new emu.grasscutter.game.world.World(
                        emu.grasscutter.game.systems.TestPlayers.server(), player);
        var hostLoaded = new ArrayList<Integer>();
        var hostScene5 = stubScene(hostWorld, 5, hostLoaded);
        assertEquals(0, guest.getProgressManager().loadActiveLevelTagGroupsForScene(hostScene5));
        assertTrue(hostLoaded.isEmpty());

        assertEquals(
                2,
                emu.grasscutter.game.player.PlayerProgressManager
                        .loadActiveLevelTagGroupsForEnteredScene(guest, hostScene5));
        assertEquals(List.of(199004046, 199004047), hostLoaded);

        // When the host enters that same scene later, the already-loaded groups are skipped.
        assertEquals(
                0,
                emu.grasscutter.game.player.PlayerProgressManager
                        .loadActiveLevelTagGroupsForEnteredScene(player, hostScene5));
        assertEquals(List.of(199004046, 199004047), hostLoaded);
    }

    @Test
    @DisplayName("Quest team lock/unlock handlers guard team switching and allow required avatars")
    void teamLockAndUnlockHandlersGuardAndReleaseTeamOperations() throws Exception {
        var sent = new ArrayList<BasePacket>();
        var player =
                new Player() {
                    @Override
                    public void save() {}

                    @Override
                    public void sendPacket(BasePacket packet) {
                        sent.add(packet);
                    }
                };
        var prevAvatars = registerTestAvatars(10000005, 10000025, 10000080);
        try {
            var avatars = new emu.grasscutter.game.avatar.AvatarStorage(player);
            avatars.getAvatars().put(10000005, quietAvatar(10000005, player));
            avatars.getAvatars().put(10000025, quietAvatar(10000025, player));
            avatars.getAvatars().put(10000080, quietAvatar(10000080, player));
            setField(player, "avatars", avatars);

            var team = new TeamManager(player);
            team.getTeams().get(1).getAvatars().add(10000005);
            team.getTeams().get(2).getAvatars().add(10000025);
            team.getTeams().get(3).getAvatars().addAll(List.of(10000025, 10000080));
            setField(player, "teamManager", team);
            attachWorldAndScene(player, 3);

            var quest = stubQuest(player, 40124, 4012407);
            var lock = new ExecLockAvatarTeam();
            var unlock = new ExecUnlockAvatarTeam();

            // Lock via V2 with mode + required avatar IDs.
            var lockV2Param =
                    JsonUtils.decode(
                            "{\"type\":\"QUEST_EXEC_LOCK_AVATAR_TEAM_V2\",\"param\":[\"1\",\"10000025\",\"10000080\"]}",
                            QuestData.QuestExecParam.class);
            assertTrue(lock.execute(quest, lockV2Param, "1", "10000025", "10000080"));
            assertTrue(team.isTeamLockedByQuest());
            assertEquals(40124, team.getQuestTeamLockParentQuestId());
            assertEquals(List.of(10000025, 10000080), team.getQuestLockedAvatarIds());

            // Switching to team 2 (missing 10000080) is blocked and replies with ChooseCurAvatarTeamRsp.
            team.setCurrentTeam(2);
            assertEquals(1, team.getCurrentTeamId());
            assertTrue(
                    sent.stream()
                            .anyMatch(p -> p.getOpcode() == PacketOpcodes.ChooseCurAvatarTeamRsp));

            // Switching to team 3 (contains all required owned avatars) is allowed so the player is not stuck.
            team.setCurrentTeam(3);
            assertEquals(3, team.getCurrentTeamId());

            // Once on a satisfying team, switching away to team 1 is blocked while locked.
            team.setCurrentTeam(1);
            assertEquals(3, team.getCurrentTeamId());

            // Unlocking via V2 restores normal team operations.
            var unlockV2Param =
                    JsonUtils.decode(
                            "{\"type\":\"QUEST_EXEC_UNLOCK_AVATAR_TEAM_V2\",\"param\":[]}",
                            QuestData.QuestExecParam.class);
            assertTrue(unlock.execute(quest, unlockV2Param));
            assertFalse(team.isTeamLockedByQuest());
            assertTrue(team.getQuestLockedAvatarIds().isEmpty());
        } finally {
            restoreTestAvatars(prevAvatars);
        }
    }

    @Test
    @DisplayName(
            "Mirror and trial-lock handlers defer during pre-login replay and flush cleanly across login and spawn")
    void mirrorAndGrantTrialLockHandlersParseAndToggleState() throws Exception {
        var sent = new ArrayList<BasePacket>();
        var player =
                new Player() {
                    @Override
                    public void save() {}

                    @Override
                    public void sendPacket(BasePacket packet) {
                        sent.add(packet);
                    }
                };
        player.setMainCharacterId(10000007); // Lumine -> branch 1
        var prevAvatars = registerTestAvatars(10000007, 10000057);
        int testTrialId = 99932;
        var prevTrial =
                GameData.getTrialAvatarDataMap()
                        .put(
                                testTrialId,
                                JsonUtils.decode(
                                        "{\"trialAvatarId\":99932,\"trialAvatarParamList\":[10000057,35]}",
                                        emu.grasscutter.data.excels.trial.TrialAvatarData.class));
        try {
            var avatars = new emu.grasscutter.game.avatar.AvatarStorage(player);
            avatars.getAvatars().put(10000007, quietAvatar(10000007, player));
            setField(player, "avatars", avatars);

            var team = new TeamManager(player);
            team.getTeams().get(1).getAvatars().add(10000007);
            setField(player, "teamManager", team);
            attachWorldAndScene(player, 3);

            var questManager = new QuestManager(player);
            setField(player, "questManager", questManager);
            questManager.getMainQuests().put(15036, new GameMainQuest(player, 15036));

            var quest = stubQuest(player, 15036, 1503607);
            var lockMirror = new ExecLockMirrorAvatarTeam();
            var unlockMirror = new ExecUnlockMirrorAvatarTeam();
            var grantLock = new ExecGrantTrialAvatarAndLockTeam();

            assertTrue(lockMirror.execute(quest, null, "10035,10031;10035,10032", "1", "3"));
            assertTrue(team.isTeamLockedByQuest());
            assertTrue(team.isMirrorAvatarTeamActive());

            // An unlock triggered by a different parent quest must not release quest 15036's lock.
            var otherQuest = stubQuest(player, 99999, 9999901);
            assertTrue(unlockMirror.execute(otherQuest, null));
            assertTrue(new ExecUnlockAvatarTeam().execute(otherQuest, null));
            assertTrue(team.isTeamLockedByQuest());
            assertTrue(team.isMirrorAvatarTeamActive());

            // Unlocking from the owning quest clears both lock and mirror state.
            assertTrue(unlockMirror.execute(quest, null));
            assertFalse(team.isTeamLockedByQuest());
            assertFalse(team.isMirrorAvatarTeamActive());

            // Pre-login replay with a registered trial avatar queues a deferred lock without locking yet.
            assertTrue(lockMirror.execute(quest, null, String.valueOf(testTrialId), "1", "3"));
            assertFalse(team.isTeamLockedByQuest());
            assertTrue(team.hasPendingQuestTeamLock(15036));

            // Unlocking before login completes cancels the deferred lock cleanly.
            assertTrue(unlockMirror.execute(quest, null));
            assertFalse(team.hasPendingQuestTeamLock(15036));

            // Re-queue via ExecGrantTrialAvatarAndLockTeam, then simulate login packet completion
            // while the client has not finished EnterSceneDone yet (SceneLoadState.NONE).
            assertTrue(grantLock.execute(quest, null, String.valueOf(testTrialId)));
            assertFalse(team.isTeamLockedByQuest());
            assertTrue(team.hasPendingQuestTeamLock(15036));

            sent.clear();
            player.setSceneLoadState(Player.SceneLoadState.NONE);
            setField(player, "hasSentLoginPackets", true);
            team.flushPendingQuestTeamLocksAfterLogin();
            assertFalse(team.hasPendingQuestTeamLock(15036));
            assertTrue(team.isTeamLockedByQuest());
            assertTrue(team.isUsingTrialTeam());
            assertTrue(team.getTrialAvatars().containsKey(10000057));

            // Trial team is ready for SceneInitFinish, but entity must NOT be prematurely added to
            // the scene before EnterSceneDone; spawnPlayer must emit SceneEntityAppearNotify.
            var trialEntity = team.getCurrentAvatarEntity();
            assertNotNull(trialEntity);
            assertEquals(10000057, trialEntity.getAvatar().getAvatarId());
            assertFalse(player.getScene().isInScene(trialEntity));
            assertFalse(
                    sent.stream()
                            .anyMatch(
                                    p ->
                                            p.getOpcode()
                                                    == PacketOpcodes.SceneEntityAppearNotify));

            player.setSceneLoadState(Player.SceneLoadState.LOADED);
            player.getScene().spawnPlayer(player);
            assertTrue(player.getScene().isInScene(trialEntity));
            assertTrue(
                    sent.stream()
                            .anyMatch(
                                    p ->
                                            p.getOpcode()
                                                    == PacketOpcodes.SceneEntityAppearNotify));

            // Unlock and verify finished quests are skipped on post-login flush.
            team.unlockMirrorAvatarTeam(15036);
            assertFalse(team.isTeamLockedByQuest());
            assertFalse(team.isUsingTrialTeam());

            setField(player, "hasSentLoginPackets", false);
            assertTrue(grantLock.execute(quest, null, String.valueOf(testTrialId)));
            player.getForcedFinishedQuests().add(15036);
            setField(player, "hasSentLoginPackets", true);
            team.flushPendingQuestTeamLocksAfterLogin();
            assertFalse(team.isTeamLockedByQuest());
            assertFalse(team.isUsingTrialTeam());

            var batchV2Param =
                    JsonUtils.decode(
                            "{\"type\":\"QUEST_EXEC_GRANT_TRIAL_AVATAR_BATCH_AND_LOCK_TEAM_V2\",\"param\":[\"1\",\"69,70\",\"0\"]}",
                            QuestData.QuestExecParam.class);
            assertTrue(grantLock.execute(quest, batchV2Param, "1", "69,70", "0"));
            assertTrue(team.isTeamLockedByQuest());

            // Parent-quest scoped unlock clears only matching quest lock.
            team.unlockAvatarTeamForQuest(99999);
            assertTrue(team.isTeamLockedByQuest());
            team.unlockAvatarTeamForQuest(15036);
            assertFalse(team.isTeamLockedByQuest());
        } finally {
            if (prevTrial == null) GameData.getTrialAvatarDataMap().remove(testTrialId);
            else GameData.getTrialAvatarDataMap().put(testTrialId, prevTrial);
            restoreTestAvatars(prevAvatars);
        }
    }

    @Test
    @DisplayName("Name-loaded QuestExec enum entries deserialize cleanly from QuestData JSON")
    void newQuestExecEnumNamesDeserializeFromJson() {
        for (String name :
                List.of(
                        "QUEST_EXEC_LOCK_AVATAR_TEAM",
                        "QUEST_EXEC_UNLOCK_AVATAR_TEAM",
                        "QUEST_EXEC_UNLOCK_AVATAR_TEAM_V2",
                        "QUEST_EXEC_LOCK_AVATAR_TEAM_V2",
                        "QUEST_EXEC_LOCK_MIRROR_AVATAR_TEAM",
                        "QUEST_EXEC_UNLOCK_MIRROR_AVATAR_TEAM",
                        "QUEST_EXEC_LOCK_DUNGEON_MIRROR_AVATAR_TEAM",
                        "QUEST_EXEC_UNLOCK_DUNGEON_MIRROR_AVATAR_TEAM",
                        "QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM",
                        "QUEST_EXEC_GRANT_TRIAL_AVATAR_AND_LOCK_TEAM_V2",
                        "QUEST_EXEC_GRANT_TRIAL_AVATAR_BATCH_AND_LOCK_TEAM_V2",
                        "QUEST_EXEC_CHANGE_SCENE_LEVEL_TAG")) {
            var parsed =
                    JsonUtils.decode(
                            "{\"type\":\"" + name + "\",\"param\":[]}",
                            QuestData.QuestExecParam.class);
            assertNotNull(parsed.getType(), name + " should deserialize");
            assertEquals(name, parsed.getType().name());
            assertNotEquals(0, parsed.getType().getValue());
        }
        assertSame(
                GameData.getLevelTagDataMap(), GameData.getMapByResourceDef(LevelTagData.class));
        assertSame(
                GameData.getLevelTagGroupDataMap(),
                GameData.getMapByResourceDef(LevelTagGroupData.class));
    }

    private static void registerLevelTag(int id, String json) {
        GameData.getLevelTagDataMap().put(id, JsonUtils.decode(json, LevelTagData.class));
    }

    private static void registerLevelTagGroup(int id, String json) {
        GameData.getLevelTagGroupDataMap().put(id, JsonUtils.decode(json, LevelTagGroupData.class));
    }

    private static QuestData.QuestContentCondition levelTagCond(int tagId) {
        return JsonUtils.decode(
                "{\"type\":\"QUEST_CONTENT_SCENE_LEVEL_TAG_EQ\",\"param\":[" + tagId + ",0]}",
                QuestData.QuestContentCondition.class);
    }

    private static Player quietPlayer() {
        return new Player() {
            @Override
            public void save() {}

            @Override
            public void sendPacket(BasePacket packet) {}
        };
    }

    private static GameQuest stubQuest(Player player, int mainId, int subId) {
        return new GameQuest() {
            @Override
            public Player getOwner() {
                return player;
            }

            @Override
            public int getMainQuestId() {
                return mainId;
            }

            @Override
            public int getSubQuestId() {
                return subId;
            }
        };
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = Player.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static final int TEST_SKILL_DEPOT_ID = 99901;
    private static final int TEST_WEAPON_ID = 99911;
    private static final int[] TEST_DEPOT_IDS = {501, 701, TEST_SKILL_DEPOT_ID};

    private record SavedAvatarFixtures(
            java.util.Map<Integer, emu.grasscutter.data.excels.avatar.AvatarData> avatars,
            java.util.Map<Integer, emu.grasscutter.data.excels.avatar.AvatarSkillDepotData> depots,
            emu.grasscutter.data.excels.ItemData prevWeapon) {}

    private static SavedAvatarFixtures registerTestAvatars(int... avatarIds) {
        var weapon =
                JsonUtils.decode(
                        "{\"id\":"
                                + TEST_WEAPON_ID
                                + ",\"itemType\":\"ITEM_WEAPON\""
                                + ",\"weaponType\":\"WEAPON_SWORD_ONE_HAND\""
                                + ",\"weaponProp\":[],\"gadgetId\":50011101}",
                        emu.grasscutter.data.excels.ItemData.class);
        weapon.onLoad();
        var prevWeapon = GameData.getItemDataMap().put(TEST_WEAPON_ID, weapon);

        var prevDepots =
                new java.util.HashMap<
                        Integer, emu.grasscutter.data.excels.avatar.AvatarSkillDepotData>();
        for (int depotId : TEST_DEPOT_IDS) {
            var depot =
                    JsonUtils.decode(
                            "{\"id\":"
                                    + depotId
                                    + ",\"skills\":[],\"subSkills\":[],\"extraAbilities\":[],\"talents\":[0],\"inherentProudSkillOpens\":[]}",
                            emu.grasscutter.data.excels.avatar.AvatarSkillDepotData.class);
            depot.onLoad();
            prevDepots.put(depotId, GameData.getAvatarSkillDepotDataMap().put(depotId, depot));
        }
        var prevAvatars =
                new java.util.HashMap<Integer, emu.grasscutter.data.excels.avatar.AvatarData>();
        for (int id : avatarIds) {
            var data =
                    JsonUtils.decode(
                            "{\"id\":"
                                    + id
                                    + ",\"iconName\":\"UI_AvatarIcon_Test\""
                                    + ",\"skillDepotId\":"
                                    + TEST_SKILL_DEPOT_ID
                                    + ",\"initialWeapon\":"
                                    + TEST_WEAPON_ID
                                    + ",\"propGrowCurves\":[]"
                                    + ",\"hpBase\":1000,\"attackBase\":100,\"defenseBase\":100}",
                            emu.grasscutter.data.excels.avatar.AvatarData.class);
            data.onLoad();
            prevAvatars.put(id, GameData.getAvatarDataMap().put(id, data));
        }
        return new SavedAvatarFixtures(prevAvatars, prevDepots, prevWeapon);
    }

    private static void restoreTestAvatars(SavedAvatarFixtures prev) {
        prev.avatars()
                .forEach(
                        (id, old) -> {
                            if (old == null) GameData.getAvatarDataMap().remove(id.intValue());
                            else GameData.getAvatarDataMap().put(id.intValue(), old);
                        });
        prev.depots()
                .forEach(
                        (id, old) -> {
                            if (old == null)
                                GameData.getAvatarSkillDepotDataMap().remove(id.intValue());
                            else GameData.getAvatarSkillDepotDataMap().put(id.intValue(), old);
                        });
        if (prev.prevWeapon() == null) GameData.getItemDataMap().remove(TEST_WEAPON_ID);
        else GameData.getItemDataMap().put(TEST_WEAPON_ID, prev.prevWeapon());
    }

    private static emu.grasscutter.game.avatar.Avatar quietAvatar(int id, Player owner) {
        var avatar =
                new emu.grasscutter.game.avatar.Avatar(id) {
                    @Override
                    public void save() {}
                };
        avatar.setOwner(owner);
        return avatar;
    }

    private static void attachWorldAndScene(Player player, int sceneId) {
        if (GameData.getConfigGlobalCombat() == null
                || GameData.getConfigGlobalCombat().getDefaultAbilities() == null) {
            GameData.setConfigGlobalCombat(
                    JsonUtils.decode(
                            "{\"defaultAbilities\":{\"levelElementAbilities\":[]}}",
                            emu.grasscutter.data.binout.config.ConfigGlobalCombat.class));
        }
        var server = emu.grasscutter.game.systems.TestPlayers.server();
        var session =
                new emu.grasscutter.server.game.GameSession(server) {
                    @Override
                    public void send(BasePacket packet) {
                        player.sendPacket(packet);
                    }
                };
        session.setPlayer(player);
        player.setSession(session);
        var world = new emu.grasscutter.game.world.World(server, player);
        world.getPlayers().add(player);
        player.setWorld(world);
        player.setScene(stubScene(world, sceneId, new ArrayList<>()));
        if (player.getTeamManager() != null) {
            player.getTeamManager().setEntity(new emu.grasscutter.game.entity.EntityTeam(player));
        }
    }

    private static emu.grasscutter.game.world.Scene stubScene(
            int sceneId, List<Integer> loadedGroups) {
        return stubScene(null, sceneId, loadedGroups);
    }

    private static emu.grasscutter.game.world.Scene stubScene(
            emu.grasscutter.game.world.World world, int sceneId, List<Integer> loadedGroups) {
        if (GameData.getConfigGlobalCombat() == null
                || GameData.getConfigGlobalCombat().getDefaultAbilities() == null) {
            GameData.setConfigGlobalCombat(
                    JsonUtils.decode(
                            "{\"defaultAbilities\":{\"levelElementAbilities\":[]}}",
                            emu.grasscutter.data.binout.config.ConfigGlobalCombat.class));
        }
        var sceneData =
                JsonUtils.decode(
                        "{\"id\":" + sceneId + "}",
                        emu.grasscutter.data.excels.scene.SceneData.class);
        return new emu.grasscutter.game.world.Scene(world, sceneData) {
            @Override
            public int loadDynamicGroup(int groupId) {
                loadedGroups.add(groupId);
                var group = new emu.grasscutter.scripts.data.SceneGroup();
                group.id = groupId;
                this.getLoadedGroups().add(group);
                return 1;
            }

            @Override
            public void broadcastPacket(BasePacket packet) {
                if (world != null) {
                    world.broadcastPacket(packet);
                }
            }
        };
    }
}
