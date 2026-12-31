package emu.grasscutter.game.ability.actions;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.google.protobuf.ByteString;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.binout.AbilityData;
import emu.grasscutter.data.binout.AbilityModifier.AbilityModifierAction;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.entity.EntityClientGadget;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.TeamManager;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.game.world.World;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.CombatInvocationsNotifyOuterClass.CombatInvocationsNotify;
import emu.grasscutter.net.proto.EvtAnimatorParameterInfoOuterClass.EvtAnimatorParameterInfo;
import emu.grasscutter.net.proto.EvtCreateGadgetNotifyOuterClass.EvtCreateGadgetNotify;
import emu.grasscutter.utils.JsonUtils;
import emu.grasscutter.utils.Utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import sun.misc.Unsafe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Exercise the actual action handlers with a small synthetic set of branches. */
@ExtendWith(ServerResourceFixture.class)
final class OdettePartnerTest {
    private static final String PARTNER = "Avatar_Odette_ElementalArt_Partner";
    private static final String TOGGLE = "_ABILITY_Odette_Partner_AutoAttack_Toggle";
    private RecordingScene scene;
    private EntityClientGadget controller;
    private EntityClientGadget dancer;
    private Ability source;

    @BeforeEach
    void setUp() throws Exception {
        var player =
                new Player() {
                    private final TeamManager team = new TeamManager(this);

                    @Override
                    public TeamManager getTeamManager() {
                        return team;
                    }
                };
        // World and Scene constructors register with a live server.
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var allocator = (Unsafe) field.get(null);
        var world = (World) allocator.allocateInstance(World.class);
        var host = World.class.getDeclaredField("host");
        host.setAccessible(true);
        host.set(world, player);
        player.setWorld(world);
        scene = (RecordingScene) allocator.allocateInstance(RecordingScene.class);
        scene.entities = new HashMap<>();
        scene.packets = new ArrayList<>();
        scene.world = world;
        player.setScene(scene);

        controller = gadget(player, 11, 41150002, 10);
        dancer = gadget(player, 12, 41150001, 11);
        var controllerData = new AbilityData();
        controllerData.abilityName = PARTNER + "_MoveAsist";
        source = new Ability(controllerData, controller, player);
        controller.getInstancedAbilities().add(source);
        addDancerAbility(dancer);
    }

    private void addDancerAbility(EntityClientGadget child) {
        var dancerData = new AbilityData();
        dancerData.abilityName = PARTNER;
        dancerData.onAbilityStart =
                new AbilityModifierAction[] {
                    branch(1, "Born"),
                    branch(3, "DoAttack01"),
                    branch(5, "DoAttack02"),
                    branch(4, "DoBurst")
                };
        child.getInstancedAbilities().add(new Ability(dancerData, child, controller.getOwner()));
    }

    @Test
    void eachTriggerSelectsOneAnimationOnTheChild() throws Exception {
        trigger(1);
        trigger(3);
        controller.getGlobalAbilityValues().put(TOGGLE, 1f);
        trigger(5);
        assertEquals(3, scene.packets.size());
        List<String> expected = List.of("Born", "DoAttack01", "DoAttack02");
        for (int i = 0; i < expected.size(); ++i) {
            var packet = CombatInvocationsNotify.parseFrom(scene.packets.get(i).getData());
            var event = EvtAnimatorParameterInfo.parseFrom(packet.getInvokeList(0).getCombatData());
            assertEquals(dancer.getId(), event.getEntityId());
            assertEquals(Utils.animatorHash(expected.get(i)), event.getNameId());
        }
        assertEquals(List.of(source), controller.getInstancedAbilities());
    }

    @Test
    void absentChildDoesNotAttachDancerAbilitiesToController() {
        scene.entities.remove(dancer.getId());
        trigger(1);
        assertEquals(List.of(source), controller.getInstancedAbilities());
        assertTrue(scene.packets.isEmpty());
    }

    @Test
    void attackGuardUsesTheControllerEvenWhenNoAvatarIsOnField() {
        controller.getGlobalAbilityValues().put(TOGGLE, 1f);
        trigger(3);
        assertTrue(scene.packets.isEmpty());
        trigger(5);
        assertEquals(1, scene.packets.size());
    }

    @Test
    void skipsAnotherPlayersChildAndUnrelatedController() {
        scene.entities.remove(dancer.getId());
        addDancerAbility(gadget(new Player(), 13, 41150001, controller.getId()));
        addDancerAbility(gadget(controller.getOwner(), 14, 41150001, 15));
        trigger(3);
        assertTrue(scene.packets.isEmpty());
        assertEquals(List.of(source), controller.getInstancedAbilities());
    }

    @Test
    void burstRemainsAvailableWhenExplicitlyRequested() throws Exception {
        trigger(4);
        assertEquals(1, scene.packets.size());
        var packet = CombatInvocationsNotify.parseFrom(scene.packets.get(0).getData());
        var event = EvtAnimatorParameterInfo.parseFrom(packet.getInvokeList(0).getCombatData());
        assertEquals(dancer.getId(), event.getEntityId());
        assertEquals(Utils.animatorHash("DoBurst"), event.getNameId());
    }

    @Test
    void missingTriggerTypeDoesNotRunAllBranches() {
        var invalid =
                decode(
                        """
                        {"$type":"TriggerAbility","abilityName":"%s","target":"Other",
                          "abilitySpecials":{"AbilityTriggerType":"unresolved"},
                          "otherTargets":{"$type":"SelectTargetsByChildren","configID":41150001}}
                        """
                                .formatted(PARTNER));
        assertFalse(
                new ActionTriggerAbility().execute(source, invalid, ByteString.EMPTY, controller));
        assertTrue(scene.packets.isEmpty());
    }

    private void trigger(int type) {
        var action =
                decode(
                        """
                        {"$type":"TriggerAbility","abilityName":"%s","target":"Other",
                         "abilitySpecials":{"AbilityTriggerType":%d},
                         "otherTargets":{"$type":"SelectTargetsByChildren","configID":41150001}}
                        """
                                .formatted(PARTNER, type));
        if (type == 3 || type == 5) {
            action.predicates =
                    List.of(
                            Map.of(
                                    "$type",
                                    "ByTargetGlobalValue",
                                    "key",
                                    TOGGLE,
                                    "target",
                                    "OriginOwner",
                                    "value",
                                    type == 3 ? 0 : 1));
        }
        assertTrue(
                new ActionTriggerAbility().execute(source, action, ByteString.EMPTY, controller));
    }

    private static AbilityModifierAction branch(int type, String event) {
        return decode(
                """
                {"$type":"Predicated","target":"Caster","targetPredicates":[
                 {"$type":"ByTargetOverrideMapValue","logic":"Equal","targetKey":"AbilityTriggerType",
                  "targetAbilityName":"%s","targetValue":%d,"target":"Target"}],
                 "successActions":[{"$type":"SetAnimatorTrigger","triggerID":"%s"}]}
                """
                        .formatted(PARTNER, type, event));
    }

    private static AbilityModifierAction decode(String json) {
        return JsonUtils.decode(JsonParser.parseString(json), AbilityModifierAction.class);
    }

    private EntityClientGadget gadget(Player player, int id, int configId, int owner) {
        var notify =
                EvtCreateGadgetNotify.newBuilder()
                        .setEntityId(id)
                        .setConfigId(configId)
                        .setOwnerEntityId(owner)
                        .build();
        var gadget =
                new EntityClientGadget(scene, player, notify) {
                    @Override
                    public void initAbilities() {}
                };
        scene.entities.put(id, gadget);
        return gadget;
    }

    private static final class RecordingScene extends Scene {
        World world;
        Map<Integer, GameEntity> entities;
        List<BasePacket> packets;

        RecordingScene() {
            super(null, null);
        }

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public GameEntity getEntityById(int id) {
            return entities.get(id);
        }

        @Override
        public Map<Integer, GameEntity> getEntities() {
            return entities;
        }

        @Override
        public void broadcastPacket(BasePacket packet) {
            packets.add(packet);
        }
    }
}
