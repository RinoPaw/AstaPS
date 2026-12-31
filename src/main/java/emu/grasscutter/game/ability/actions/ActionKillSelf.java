package emu.grasscutter.game.ability.actions;

import com.google.protobuf.ByteString;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.binout.AbilityModifier.AbilityModifierAction;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.ability.AbilityTargetSelector;
import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.game.entity.EntityClientGadget;
import emu.grasscutter.game.entity.EntityGadget;
import emu.grasscutter.game.entity.EntityBaseGadget;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.net.proto.VisionTypeOuterClass.VisionType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;

@AbilityAction(AbilityModifierAction.Type.KillSelf)
public final class ActionKillSelf extends AbilityActionHandler {
    @Override
    public boolean execute(
            Ability ability,
            AbilityModifierAction action,
            ByteString abilityData,
            GameEntity target) {
        if (target == null) {
            Grasscutter.getLogger().warn("Tried killing null target");
            return false;
        }

        if (action.otherTargets == null) return apply(action, target);

        // Explicit selection must never fall back to killing the caster. Limit destructive
        // actions to directly owned children, even if the general selector finds player peers.
        var selector = action.otherTargets;
        if (!"SelectTargetsByChildren".equals(selector.get("$type"))
                || !(selector.get("configID") instanceof Number id)
                || id.intValue() <= 0 || id.doubleValue() != id.intValue()) return false;
        var owner = ability != null ? ability.getOwner() : target;
        if (owner == null || owner.getScene() == null) return false;
        // Client invokes may already name the resolved child. Never use an unrelated
        // target as an alternative root or expand a single child to all its siblings.
        if (target != owner) {
            return isLiveChild(owner, target, id.intValue()) && apply(action, target);
        }

        // The general selector can include stale children or other gadgets of the same
        // player. Apply the limit only after validating the actual destructive targets.
        var query = new HashMap<>(selector);
        int limit = query.remove("topLimit") instanceof Number n ? n.intValue() : 0;
        var children = AbilityTargetSelector.select(query, ability, owner);
        if (children == null) return false;
        var selected = new HashSet<Integer>();
        for (var child : children) {
            if (!isLiveChild(owner, child, id.intValue()) || !selected.add(child.getId())) continue;
            apply(action, child);
            if (limit > 0 && selected.size() >= limit) break;
        }
        return true;
    }

    private boolean isLiveChild(GameEntity owner, GameEntity child, int configId) {
        if (child == owner || !child.isAlive() || child.getEntityTypeId() != configId
                || child.getScene() != owner.getScene()
                || owner.getScene().getEntities().get(child.getId()) != child) return false;
        return (child instanceof EntityGadget gadget && gadget.getOwner() == owner)
                || (child instanceof EntityClientGadget client
                        && (client.getOwnerEntityId() == owner.getId()
                                || client.getOriginalOwnerEntityId() == owner.getId()));
    }

    private boolean apply(AbilityModifierAction action, GameEntity target) {
        if (target instanceof EntityAvatar) {
            return true;
        }

        if (action.configIdArray != null && action.configIdArray.length > 0) {
            if (!(target instanceof EntityBaseGadget gadget)
                    || Arrays.stream(action.configIdArray)
                            .noneMatch(id -> id == gadget.getGadgetId())) {
                return true;
            }
        }

        // killSelfType "Disappear" is the entity fading out or flying away - a bird leaving when
        // the
        // player walks up to it, a gadget whose disappear timer ran out. Going through killEntity
        // here
        // reported a death the player never caused: LifeStateChangeNotify(LIFE_DEAD), the
        // creature's
        // killDrop on the ground (crane meat and raw meat raining down from birds in flight), and
        // the
        // spawn recorded as consumed, so the wildlife stayed gone for the whole respawn interval.
        // The client already played the disappear itself, so all that is left is taking the entity
        // out.
        if (isDisappearKillSelf(action)) {
            Grasscutter.getLogger()
                    .debug(
                            "ActionKillSelf: removing entity {} ({}) for killSelfType=Disappear without death",
                            target.getId(),
                            target.getEntityTypeId());
            target.getScene().removeEntity(target, VisionType.VisionType_VISION_REMOVE);
            return true;
        }

        target.getScene().killEntity(target);
        return true;
    }

    private static boolean isDisappearKillSelf(AbilityModifierAction action) {
        return action.killSelfType != null
                && "Disappear".equalsIgnoreCase(action.killSelfType.trim());
    }
}
