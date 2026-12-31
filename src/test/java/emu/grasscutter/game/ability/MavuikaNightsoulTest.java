package emu.grasscutter.game.ability;

import static emu.grasscutter.game.props.FightProperty.*;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.data.excels.avatar.AvatarData;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.game.player.TeamManager;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.net.proto.AbilityInvokeArgumentOuterClass.AbilityInvokeArgument;
import emu.grasscutter.net.proto.AbilityInvokeEntryOuterClass.AbilityInvokeEntry;
import emu.grasscutter.net.proto.AbilityMetaChangeNyxValueOuterClass.AbilityMetaChangeNyxValue;
import emu.grasscutter.net.proto.AbilityScalarValueEntryOuterClass.AbilityScalarValueEntry;
import emu.grasscutter.net.proto.AbilityStringOuterClass.AbilityString;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class MavuikaNightsoulTest {
    private ConfigGlobalCombat previousCombat;
    private AbilityManager manager;
    private EntityAvatar entity;

    @BeforeEach
    void setUp() {
        previousCombat = GameData.getConfigGlobalCombat();
        var player = new TestWorld.TestPlayer() {
            private final TeamManager team = new TeamManager(this);

            @Override
            public TeamManager getTeamManager() {
                return team;
            }
        };
        var scene = new TestWorld.TestScene(TestWorld.create(player), 3, SceneType.SCENE_WORLD);
        player.setScene(scene);
        var avatar = new Avatar() {
            @Override
            public AvatarData getAvatarData() {
                return new AvatarData();
            }

            @Override
            public int getAvatarId() {
                return MavuikaSpiritHelper.MAVUIKA_ID;
            }
        };
        avatar.setOwner(player);
        entity = new EntityAvatar(scene, avatar);
        scene.getEntities().put(entity.getId(), entity);
        player.getTeamManager().getActiveTeam().add(entity);
        entity.setFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY, 0f);
        entity.setFightProperty(FIGHT_PROP_MAX_SPECIAL_ENERGY, 200f);
        entity.getGlobalAbilityValues().put(NyxHelper.NYX_MAX_KEY, 80f);
        manager = new AbilityManager(player);
    }

    @AfterEach
    void restoreCombat() {
        GameData.setConfigGlobalCombat(previousCombat);
    }

    private void change(float delta) throws Exception {
        var data = AbilityMetaChangeNyxValue.newBuilder().setEffectiveDelta(delta).build();
        manager.onAbilityInvoke(
                AbilityInvokeEntry.newBuilder()
                        .setArgumentType(AbilityInvokeArgument.AbilityInvokeArgument_ABILITY_META_CHANGE_NYX_VALUE)
                        .setEntityId(entity.getId())
                        .setAbilityData(data.toByteString())
                        .build());
    }

    @Test
    void skillDrainsToZeroWithoutHitsOrBurst() throws Exception {
        entity.getGlobalAbilityValues().put(NyxHelper.NYX_KEY, 80f);
        for (int i = 0; i < 90; i++) change(-0.9f);
        assertEquals(0f, NyxHelper.getNyx(entity), 0.001f);
        assertEquals(80f, entity.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY), 0.001f);
    }

    @Test
    void deltaUsesTheLastSyncedNightsoulValue() throws Exception {
        entity.getGlobalAbilityValues().put(NyxHelper.NYX_KEY, 80f);
        var update = AbilityScalarValueEntry.newBuilder()
                .setKey(AbilityString.newBuilder().setStr(NyxHelper.NYX_KEY))
                .setFloatValue(25f)
                .build();
        manager.onAbilityInvoke(
                AbilityInvokeEntry.newBuilder()
                        .setArgumentType(AbilityInvokeArgument.AbilityInvokeArgument_ABILITY_META_GLOBAL_FLOAT_VALUE)
                        .setEntityId(entity.getId())
                        .setAbilityData(update.toByteString())
                        .build());
        assertEquals(25f, NyxHelper.getNyx(entity));
        assertEquals(55f, entity.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY));
        change(-1f);
        assertEquals(24f, NyxHelper.getNyx(entity));
        assertEquals(56f, entity.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY));
    }

    @Test
    void highFightingSpiritCannotRefillNightsoul() throws Exception {
        entity.getGlobalAbilityValues().put(NyxHelper.NYX_KEY, 20f);
        entity.setFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY, 150f);
        change(-1f);
        assertEquals(19f, NyxHelper.getNyx(entity));
        assertEquals(151f, entity.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY));
        change(5f);
        assertEquals(24f, NyxHelper.getNyx(entity));
        assertEquals(151f, entity.getFightProperty(FIGHT_PROP_CUR_SPECIAL_ENERGY));
    }
}
