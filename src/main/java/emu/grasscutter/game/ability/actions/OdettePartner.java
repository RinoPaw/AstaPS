package emu.grasscutter.game.ability.actions;

import com.google.protobuf.ByteString;

import emu.grasscutter.data.binout.AbilityModifier.AbilityModifierAction;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.ability.AbilityTargetSelector;
import emu.grasscutter.game.ability.PredicateEvaluator;
import emu.grasscutter.game.entity.EntityClientGadget;
import emu.grasscutter.game.entity.EntityMonster;
import emu.grasscutter.game.entity.GameEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Route Odette's client-owned summons without attaching the dancer to the movement controller. */
final class OdettePartner {
    private static final String DANCER = "Avatar_Odette_ElementalArt_Partner";
    private static final String AUTO = DANCER + "_MoveAsist";
    private static final String MOVEMENT = DANCER + "_MoveController";
    private static final String TYPE = "AbilityTriggerType";
    private static final int DANCER_ID = 41150001;
    private static final int CONTROLLER_ID = 41150002;

    private OdettePartner() {}

    static boolean handles(String name) {
        return DANCER.equals(name) || AUTO.equals(name) || MOVEMENT.equals(name);
    }

    static boolean trigger(Ability source, AbilityModifierAction action, GameEntity target) {
        var type = action.abilitySpecials == null ? null : action.abilitySpecials.get(TYPE);
        if (type == null || !Float.isFinite(type) || type != Math.rint(type)) return false;

        // A child may arrive after its controller, or already have despawned. Never create
        // another entity or install its abilities on the parent in either case.
        var owner = source.getOwner();
        var selected = AbilityTargetSelector.select(action.otherTargets, source, owner);
        if (selected == null) {
            if (action.otherTargets != null) return false;
            selected = List.of(target);
        }
        int expected = DANCER.equals(action.abilityName) ? DANCER_ID : CONTROLLER_ID;
        for (var entity : selected) {
            if (!(entity instanceof EntityClientGadget gadget)
                    || gadget.getGadgetId() != expected
                    || gadget.getOwner() != source.getPlayerOwner()
                    || !gadget.isAlive()
                    || gadget.getScene() != source.getPlayerOwner().getScene()) continue;
            if (!passesGuards(source, action, gadget)) continue;
            for (var ability : gadget.getInstancedAbilities()) {
                if (ability == null
                        || ability.getData() == null
                        || !action.abilityName.equals(ability.getData().abilityName)) continue;
                start(ability, gadget, type.intValue());
                break;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static boolean passesGuards(
            Ability source, AbilityModifierAction action, GameEntity destination) {
        // The two attacks are guarded by opposite values of the origin owner's toggle.
        var conditions = (List<Map<String, Object>>) (List<?>) action.predicates;
        return PredicateEvaluator.all(conditions, source, source.getOwner(), destination, action);
    }

    private static void start(Ability ability, EntityClientGadget owner, int type) {
        var branches = ability.getData().onAbilityStart;
        if (branches == null) return;
        if (type == 0
                && AUTO.equals(ability.getData().abilityName)
                && !hasNearbyEnemy(ability, owner)) return;
        // Keep overrides local to this invocation. AbilityData is shared across all players.
        // Resolve the target, branch and toggle in file order, inside the existing worker.
        for (var branch : branches) {
            if (branch == null || branch.type == null || !matchesType(branch, type)) continue;
            ability.getManager().executeActionNow(ability, branch, ByteString.EMPTY, owner);
        }
    }

    // The generic predicate fallback can assume an enemy exists in empty scenes. For
    // autonomous attacks we require a living monster inside the skill's actual shape.
    private static boolean hasNearbyEnemy(Ability ability, EntityClientGadget owner) {
        var selector = ability.getData().modifiers.get("AutoAttack_SelectTarget_Attack01");
        if (selector == null || selector.onAdded == null) return false;
        for (var step : selector.onAdded) {
            if (step == null
                    || step.otherTargets == null
                    || !"SelectTargetsByShape".equals(step.otherTargets.get("$type"))) continue;
            var shape = new HashMap<>(step.otherTargets);
            shape.put("entityTypePriority", List.of("Monster"));
            // We only need an eligible monster, so the result need not be sorted or limited.
            shape.remove("topLimit");
            shape.remove("sortType");
            var matches = AbilityTargetSelector.select(shape, ability, owner);
            if (matches == null) return false;
            return matches.stream()
                    .anyMatch(enemy ->
                            enemy instanceof EntityMonster
                                    && PredicateEvaluator.all(
                                            step.targetPredicates, ability, owner, enemy, step));
        }
        return false;
    }

    private static boolean matchesType(AbilityModifierAction branch, int type) {
        if (branch.targetPredicates == null) return true;
        for (var condition : branch.targetPredicates) {
            if (condition == null
                    || !"ByTargetOverrideMapValue".equals(condition.get("$type"))
                    || !TYPE.equals(condition.get("targetKey"))) continue;
            // All three abilities use equality. The resource omits targetValue for zero.
            var expected = condition.getOrDefault("targetValue", 0);
            if (!"Equal".equals(condition.get("logic"))
                    || !(expected instanceof Number n)
                    || n.doubleValue() != type) return false;
        }
        return true;
    }
}
