package emu.grasscutter.game.ability.actions;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.ByteString;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.AbilityData;
import emu.grasscutter.data.binout.AbilityModifier.AbilityModifierAction;
import emu.grasscutter.data.excels.GadgetData;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.ability.AbilityManager;
import emu.grasscutter.game.entity.EntityGadget;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.net.proto.AbilityInvokeEntryOuterClass.AbilityInvokeEntry;
import emu.grasscutter.net.proto.VisionTypeOuterClass.VisionType;
import emu.grasscutter.utils.JsonUtils;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class KillSelfTargetTest {
    private static final int ID = 7099001;
    private final CountDownLatch death = new CountDownLatch(1);
    private final List<GameEntity> killed = new ArrayList<>();
    private final List<GameEntity> removed = new ArrayList<>();
    private final AbilityModifierAction action = new AbilityModifierAction();
    private TestWorld.TestScene scene;
    private EntityGadget caster;
    private GadgetData previous;

    @BeforeEach
    void setup() {
        var world = TestWorld.create(new TestWorld.TestPlayer());
        scene = new TestWorld.TestScene(world, 3, SceneType.SCENE_WORLD) {
            @Override public void killEntity(GameEntity target, int attackerId) {
                killed.add(target);
                getEntities().remove(target.getId());
                death.countDown();
            }
            @Override public void removeEntity(GameEntity target, VisionType vision) {
                removed.add(target);
                getEntities().remove(target.getId());
            }
        };
        previous = GameData.getGadgetDataMap().put(ID,
                JsonUtils.decode("{id:" + ID + "}", GadgetData.class));
        caster = spawn(null);
        action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", (double) ID);
    }

    @AfterEach
    void restore() {
        if (previous == null) GameData.getGadgetDataMap().remove(ID);
        else GameData.getGadgetDataMap().put(ID, previous);
    }

    private EntityGadget spawn(EntityGadget owner) {
        var entity = new EntityGadget(scene, ID, new Position());
        if (owner != null) entity.setOwner(owner);
        scene.getEntities().put(entity.getId(), entity);
        return entity;
    }

    private void runAction() {
        new ActionKillSelf().execute(null, action, ByteString.EMPTY, caster);
    }

    @Test
    void childCleanupNeverKillsCasterOrAnotherOwnersGadgets() {
        var child = spawn(caster);
        spawn(spawn(null));
        runAction();
        runAction();
        assertEquals(List.of(child), killed);
        assertTrue(removed.isEmpty());
    }

    @Test
    void disappearAndConfigFilterApplyToTheSelectedEntity() {
        var child = spawn(caster);
        action.killSelfType = "Disappear";
        action.configIdArray = new int[] {ID + 1};
        runAction();
        assertTrue(removed.isEmpty());
        action.configIdArray = new int[] {ID};
        runAction();
        assertEquals(List.of(child), removed);
        assertTrue(killed.isEmpty());
    }

    @Test
    void invalidOrEmptySelectionIsNeverASelfKill() {
        spawn(caster);
        for (int config : new int[] {0, -1, ID + 1}) {
            action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", config);
            runAction();
        }
        action.otherTargets = Map.of("$type", "Unknown");
        runAction();
        assertTrue(killed.isEmpty());
        assertTrue(removed.isEmpty());
    }

    @Test
    void staleAndReassignedChildrenInTheOwnerListAreIgnored() {
        var stale = spawn(caster);
        scene.getEntities().remove(stale.getId());
        caster.getChildren().add(stale);
        caster.getChildren().add(spawn(spawn(null)));
        runAction();
        assertTrue(killed.isEmpty());
    }

    @Test
    void selectionLimitIsRespected() {
        spawn(caster);
        spawn(caster);
        action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", ID, "topLimit", 1);
        runAction();
        assertEquals(1, killed.size());
        assertNotSame(caster, killed.get(0));
    }

    private void invoke(GameEntity resolvedTarget) {
        var data = new AbilityData();
        data.abilityName = "ChildCleanupTest";
        var ability = new Ability(data, caster, null);
        new ActionKillSelf().execute(ability, action, ByteString.EMPTY, resolvedTarget);
    }

    @Test
    void clientSelectedChildDoesNotExpandToSiblingsOrDescendants() {
        var child = spawn(caster);
        spawn(caster);
        spawn(child);
        invoke(child);
        invoke(child);
        assertEquals(List.of(child), killed);
    }

    @Test
    void aForeignTargetCannotBecomeTheRootOfASecondSelection() {
        var foreign = spawn(null);
        spawn(foreign);
        invoke(foreign);
        assertTrue(killed.isEmpty());
    }

    @Test
    void resolvedDisappearanceRequiresMatchingConfigAndLiveOwnerLink() {
        var child = spawn(caster);
        action.killSelfType = "Disappear";
        action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", ID + 1);
        invoke(child);
        assertTrue(removed.isEmpty());
        action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", ID);
        invoke(child);
        invoke(child);
        assertEquals(List.of(child), removed);
        assertTrue(killed.isEmpty());
    }

    @Test
    void limitSkipsRemovedAndReassignedEntriesBeforeCounting() {
        var stale = spawn(caster);
        scene.getEntities().remove(stale.getId());
        caster.getChildren().add(stale);
        caster.getChildren().add(spawn(spawn(null)));
        var live = spawn(caster);
        caster.getChildren().add(live);
        action.otherTargets = Map.of("$type", "SelectTargetsByChildren", "configID", ID, "topLimit", 1);
        invoke(caster);
        assertEquals(List.of(live), killed);
    }

    private void dispatch(int targetId) {
        var player = scene.getWorld().getHost();
        player.setScene(scene);
        action.type = AbilityModifierAction.Type.KillSelf;
        var data = new AbilityData();
        data.abilityName = "CleanupDispatchTest";
        var ability = new Ability(data, caster, null);
        data.localIdToAction.put(7, action);
        caster.getInstancedAbilities().add(ability);
        var request = AbilityInvokeEntry.newBuilder().setEntityId(caster.getId());
        request.getHeadBuilder().setInstancedAbilityId(caster.getInstancedAbilities().size())
                .setLocalId(7).setTargetId(targetId);
        new AbilityManager(player).handleServerInvoke(request.build());
    }

    @Test
    void replayOfMissingTargetDoesNotBecomeOwnerCleanup() throws Exception {
        var child = spawn(caster);
        var sibling = spawn(caster);
        dispatch(child.getId());
        assertTrue(death.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(child), killed);
        dispatch(child.getId());
        // Dispatch writes this synchronously before queuing an action on a resolved target.
        assertNull(caster.getDetailAbilityInfo());
        assertSame(sibling, scene.getEntityById(sibling.getId()));
    }

    @Test
    void zeroTargetStillSelectsFromOwner() throws Exception {
        var child = spawn(caster);
        dispatch(0);
        assertTrue(death.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(child), killed);
    }

    @Test
    void noSelectorPreservesNormalSelfKill() {
        action.otherTargets = null;
        runAction();
        assertEquals(List.of(caster), killed);
    }
}
