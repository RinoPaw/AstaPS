package emu.grasscutter.server.packet.recv;

import static emu.grasscutter.game.props.FightProperty.*;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.AbilityData;
import emu.grasscutter.data.binout.config.ConfigEntityAvatar;
import emu.grasscutter.data.excels.avatar.AvatarData;
import emu.grasscutter.data.excels.avatar.AvatarSkillDepotData;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.ability.MavuikaSpiritHelper;
import emu.grasscutter.game.ability.XilonenC6HealHelper;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.dps.DPSAttackContext;
import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.game.entity.EntityMonster;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.TeamManager;
import emu.grasscutter.game.props.ElementType;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.AbilityIdentifierOuterClass.AbilityIdentifier;
import emu.grasscutter.net.proto.AttackResultOuterClass.AttackResult;
import emu.grasscutter.plugin.PluginManager;
import emu.grasscutter.server.event.EventHandler;
import emu.grasscutter.server.event.entity.EntityDamageEvent;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sun.misc.Unsafe;

@Isolated("Temporarily installs a damage cancellation listener")
@ExtendWith(ServerResourceFixture.class)
class MavuikaSpiritTest {
    private static final String CONFIG = "ConfigAvatar_SpiritTest";
    private StubScene scene;
    private EntityAvatar mavuika;
    private Monster monster;
    private Player player;

    @BeforeEach
    void setup() throws Exception {
        player = allocate(StubPlayer.class);
        player.setUid(810344);
        set(player, Player.class, "teamManager", new TeamManager());
        scene = allocate(StubScene.class);
        set(player, Player.class, "scene", scene);
        set(player, Player.class, "attackResults", new ArrayDeque<AttackResult>());
        mavuika = avatar(10000106);
        mavuika.setFightProperty(FIGHT_PROP_MAX_SPECIAL_ENERGY, 200f);
        scene.source = mavuika;
        monster = allocate(Monster.class);
        set(monster, GameEntity.class, "scene", scene);
        set(monster, GameEntity.class, "globalAbilityValues", new HashMap<>());
        set(monster, EntityMonster.class, "fightProperties", new Int2FloatOpenHashMap());
        scene.target = monster;
        monster.setId(900);
        monster.setFightProperty(FIGHT_PROP_CUR_HP, 1000f);
        GameData.getAvatarConfigData().put(CONFIG, JsonUtils.decode("""
                {"combat":{"animEvents":{
                  "ATK01":{"attackInfo":{"attackTag":"NormalAttack_01"}},
                  "Motor_ATK05_Ultra":{"attackInfo":{"attackTag":"NormalAttack_05"}},
                  "ExtraAttack":{"attackInfo":{"attackTag":"ExtraAttack"}},
                  "ATK02":{"attackInfo":{"attackTag":"Elemental_Art"}}
                }}}
                """, ConfigEntityAvatar.class));
    }

    @AfterEach
    void cleanup() {
        DPSAttackContext.clear();
        GameData.getAvatarConfigData().remove(CONFIG);
        MavuikaSpiritHelper.clearPlayerState(player.getUid());
        XilonenC6HealHelper.clearPlayerState(player.getUid());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ATK01", "Motor_ATK05_Ultra"})
    void normalHitGrantsSpirit(String anim) {
        hit(anim);
        assertEquals(1.5f, spirit());
        assertEquals(990f, monster.getFightProperty(FIGHT_PROP_CUR_HP));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ExtraAttack", "ATK02", "Plunge", "Burst", ""})
    void nonNormalOrUnknownDoesNotGrantOrUseCooldown(String anim) {
        hit(anim);
        assertEquals(0f, spirit());
        hit("ATK01");
        assertEquals(1.5f, spirit());
    }

    @Test
    void canceledHitDoesNotGrantSpirit() throws Exception {
        var previous = Grasscutter.getPluginManager();
        var manager = allocate(PluginManager.class);
        var cancel = new EventHandler<>(EntityDamageEvent.class).listener(EntityDamageEvent::cancel);
        set(manager, PluginManager.class, "handlers", Map.of(EntityDamageEvent.class, List.of(cancel)));
        try {
            set(null, Grasscutter.class, "pluginManager", manager);
            hit("ATK01");
        } finally {
            set(null, Grasscutter.class, "pluginManager", previous);
        }
        assertEquals(1000f, monster.getFightProperty(FIGHT_PROP_CUR_HP));
        assertEquals(0f, spirit());
    }

    @Test
    void nonNormalHitStillHealsWithXilonenC6() throws Exception {
        var xilonen = avatar(10000103);
        scene.source = xilonen;
        xilonen.getGlobalAbilityValues().put("NyxValue", 20f);
        xilonen.setFightProperty(FIGHT_PROP_CUR_DEFENSE, 100f);
        var talents = List.of(1031, 1032, 1033, 1034, 1035, 1036);
        var depot = new AvatarSkillDepotData();
        set(depot, AvatarSkillDepotData.class, "talents", talents);
        set(xilonen.getAvatar(), Avatar.class, "skillDepot", depot);
        set(xilonen.getAvatar(), Avatar.class, "talentIdList", Set.copyOf(talents));
        assertEquals(6, xilonen.getAvatar().getCoreProudSkillLevel());
        mavuika.setFightProperty(FIGHT_PROP_CUR_HP, 100f);
        mavuika.setFightProperty(FIGHT_PROP_MAX_HP, 1000f);
        hit("ExtraAttack");
        assertEquals(220f, mavuika.getFightProperty(FIGHT_PROP_CUR_HP), 0.001f);
        assertEquals(0f, spirit());
    }

    @Test
    void nonCombatDamageDoesNotGrantSpirit() {
        monster.damage(10f, mavuika.getId(), ElementType.None);
        assertEquals(0f, spirit());
    }

    @Test
    void teammateNormalAttackGrantsSpirit() throws Exception {
        scene.source = avatar(10000103);
        hit("ATK01");
        assertEquals(1.5f, spirit());
    }

    @Test
    void projectileNeedsTheMatchingNormalAttackAction() throws Exception {
        scene.source = avatar(10000048);
        GameData.getAvatarConfigData().remove(CONFIG);
        var data = JsonUtils.decode("""
                {"modifiers":{},"onAbilityStart":[
                    {"$type":"TriggerAttackEvent","attackEvent":{"attackInfo":{"attackTag":"NormalAttack_01"}}},
                    {"$type":"TriggerAttackEvent","attackEvent":{"attackInfo":{"attackTag":"Elemental_Art"}}}
                ]}
                """, AbilityData.class);
        data.initialize();
        var ids = data.localIdToAction.keySet().stream().sorted().toList();
        assertEquals(2, ids.size());
        var ability = allocate(Ability.class);
        set(ability, Ability.class, "data", data);
        set(scene.source, GameEntity.class, "instancedAbilities", List.of(ability));
        projectile(2, ids.get(0));
        projectile(1, ids.get(1));
        assertEquals(0f, spirit());
        projectile(1, ids.get(0));
        assertEquals(1.5f, spirit());
    }

    @Test
    void missingAbilityStillUsesTheAnimationTag() throws Exception {
        set(mavuika, GameEntity.class, "instancedAbilities", Collections.singletonList(null));
        projectile(1, 42, "ATK01");
        assertEquals(1.5f, spirit());
    }

    @Test
    void explicitSkillTagTakesPrecedenceOverAnimation() throws Exception {
        var data = JsonUtils.decode("""
                {"modifiers":{},"onAbilityStart":[
                    {"$type":"TriggerAttackEvent","attackEvent":{"attackInfo":{"attackTag":"Elemental_Art"}}}
                ]}
                """, AbilityData.class);
        data.initialize();
        var ability = allocate(Ability.class);
        set(ability, Ability.class, "data", data);
        set(mavuika, GameEntity.class, "instancedAbilities", List.of(ability));
        projectile(1, data.localIdToAction.keySet().iterator().next(), "ATK01");
        assertEquals(0f, spirit());
    }

    private void projectile(int instanceId, int localId) {
        projectile(instanceId, localId, "");
    }

    private void projectile(int instanceId, int localId, String animation) {
        var id = AbilityIdentifier.newBuilder()
                .setInstancedAbilityId(instanceId)
                .setAbilityCasterId(scene.source.getId())
                .setLocalId(localId);
        player.getAttackResults().add(
                AttackResult.newBuilder()
                        .setAbilityIdentifier(id)
                        .setAnimEventId(animation)
                        .setDamage(10f)
                        .setAttackerId(scene.source.getId())
                        .setDefenseId(monster.getId())
                        .build());
        HandlerCombatInvocationsNotify.applyQueuedAttacks(player);
    }

    @Test
    void noSpiritForLockedHpOrMissingConfig() {
        monster.setLockHP(true);
        hit("ATK01");
        assertEquals(0f, spirit());
        monster.setLockHP(false);
        GameData.getAvatarConfigData().remove(CONFIG);
        hit("ATK01");
        assertEquals(0f, spirit());
        assertEquals(990f, monster.getFightProperty(FIGHT_PROP_CUR_HP));
    }

    @Test
    void animalHitDoesNotGrantSpirit() {
        monster.getGlobalAbilityValues().put("_ANIMAL_ENTITY_TYPE", 1f);
        hit("ATK01");
        assertEquals(0f, spirit());
    }

    private float spirit() {
        return mavuika.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY);
    }

    private void hit(String anim) {
        player.getAttackResults().add(
                AttackResult.newBuilder()
                        .setAnimEventId(anim)
                        .setDamage(10f)
                        .setAttackerId(scene.source.getId())
                        .setDefenseId(monster.getId())
                        .build());
        HandlerCombatInvocationsNotify.applyQueuedAttacks(player);
        assertNull(DPSAttackContext.get());
    }

    private EntityAvatar avatar(int id) throws Exception {
        var entity = allocate(EntityAvatar.class);
        var avatar = allocate(Avatar.class);
        var data = new AvatarData();
        set(data, AvatarData.class, "name", "SpiritTest");
        set(avatar, Avatar.class, "avatarData", data);
        set(avatar, Avatar.class, "avatarId", id);
        set(avatar, Avatar.class, "fightProperties", new Int2FloatOpenHashMap());
        avatar.setOwner(player);
        entity.setId(id);
        set(entity, EntityAvatar.class, "avatar", avatar);
        set(entity, GameEntity.class, "scene", scene);
        set(entity, GameEntity.class, "globalAbilityValues", new HashMap<>());
        player.getTeamManager().getActiveTeam().add(entity);
        return entity;
    }

    private static class StubScene extends Scene {
        EntityAvatar source;
        Monster target;

        StubScene() {
            super(null, null);
        }

        @Override
        public GameEntity getEntityById(int id) {
            if (source.getId() == id) return source;
            return target.getId() == id ? target : null;
        }

        @Override
        public List<Player> getPlayers() {
            return List.of();
        }

        @Override
        public void broadcastPacket(BasePacket packet) {}
    }

    private static class StubPlayer extends Player {
        @Override
        public void sendPacket(BasePacket packet) {}
    }

    private static class Monster extends EntityMonster {
        Monster() {
            super(null, null, null, null, 1);
        }

        @Override
        public void runLuaCallbacks(EntityDamageEvent event) {}
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }

    private static void set(Object target, Class<?> type, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
