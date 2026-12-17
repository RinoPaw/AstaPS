package emu.grasscutter.game.ability.mixins;

import com.google.protobuf.ByteString;
import com.google.protobuf.InvalidProtocolBufferException;
import emu.grasscutter.data.binout.AbilityMixinData;
import emu.grasscutter.data.binout.AbilityModifier.AbilityModifierAction;
import emu.grasscutter.game.ability.Ability;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.net.proto.AbilityMixinCheckScanEntityOuterClass.AbilityMixinCheckScanEntity;

/**
 * The "is a Saurian in range" scan behind Natlan's soul-attach (龙之魂附).
 *
 * <p>The interaction key is a hold, not a tap: the client scans while the key is down and reports
 * the result as an {@code ABILITY_MIXIN_CHECK_SCAN_ENTITY} invoke whose payload carries the entity
 * it picked. An empty payload means the hold ended without a target. That is the whole signal - the
 * client never sends anything else for this interaction, so dropping the invoke loses the press
 * entirely.
 *
 * <p>The scanned entity is remembered on the {@link emu.grasscutter.game.ability.AbilityManager}
 * because {@link TryEnterVehicleMixin} runs later, off a modifier attach, and the Saurian is not
 * named anywhere in that invoke.
 */
@AbilityMixin(value = AbilityMixinData.Type.CheckSubTagScanEntityMixin)
public class CheckSubTagScanEntityMixin extends AbilityMixinHandler {

    @Override
    public boolean execute(
            Ability ability,
            AbilityMixinData abilityMixinData,
            ByteString byteString,
            GameEntity target) {
        if (ability == null || abilityMixinData == null) return false;

        GameEntity owner = target != null ? target : ability.getOwner();
        var manager = ability.getManager();
        if (manager == null) return false;

        int scannedId = firstScannedEntityId(byteString);
        GameEntity scanned =
                scannedId == 0 || owner == null || owner.getScene() == null
                        ? null
                        : owner.getScene().getEntityById(scannedId);

        manager.setScanTarget(scanned);

        AbilityModifierAction[] actions =
                scanned != null ? abilityMixinData.onSelectStart : abilityMixinData.onSelectEnd;

        if (actions == null || owner == null) return true;

        GameEntity actionTarget = scanned != null ? scanned : owner;
        for (AbilityModifierAction action : actions) {
            if (action == null) continue;
            manager.executeActionNow(ability, action, byteString, actionTarget);
        }
        return true;
    }

    /** An empty or malformed scan clears the previous selection. Zero entries are padding. */
    public static int firstScannedEntityId(ByteString bytes) {
        if (bytes == null || bytes.isEmpty()) return 0;
        try {
            var scan = AbilityMixinCheckScanEntity.parseFrom(bytes);
            for (int id : scan.getAbilityParamListList()) {
                if (id != 0) return id;
            }
        } catch (InvalidProtocolBufferException ignored) {
            return 0;
        }
        return 0;
    }
}
