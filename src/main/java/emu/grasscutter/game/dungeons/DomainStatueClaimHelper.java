package emu.grasscutter.game.dungeons;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.proto.GadgetInteractReqOuterClass.GadgetInteractReq;
import emu.grasscutter.net.proto.InterOpTypeOuterClass.InterOpType;
import emu.grasscutter.net.proto.ResinCostTypeOuterClass.ResinCostType;

/** Resolves petrified-tree claim options from GadgetInteractReq. */
public final class DomainStatueClaimHelper {
    public static final int FRAGILE_RESIN_ITEM_ID = 107009;
    public static final int CONDENSED_RESIN_ITEM_ID = 220007;

    public enum ClaimMode {
        /** 20 original resin → 1× */
        NORMAL_1X(1, 20),
        /** 40 original resin → 2× */
        NORMAL_2X(2, 40),
        /** 1 condensed gives 3x, matching the ley line blossom UI. */
        CONDENSE(3, 0),
        /** 1 fragile → 3× */
        FRAGILE(3, 0),
        /** Primogems → 3×; same cost ladder + daily count as BuyResin */
        HCOIN(3, 0);

        public final int rollTimes;
        public final int originalResinCost;

        ClaimMode(int rollTimes, int originalResinCost) {
            this.rollTimes = rollTimes;
            this.originalResinCost = originalResinCost;
        }
    }

    private DomainStatueClaimHelper() {}

    public static boolean shouldOpenUiOnly(GadgetInteractReq req) {
        return req == null
                || req.getOpType() == InterOpType.InterOpType_INTER_OP_START
                || (req.getResinCostType() == ResinCostType.ResinCostType_NONE
                        && !req.getIsUseCondenseResin()
                        && req.getResinCostCount() == 0
                        && req.getInteractCount() == 0);
    }

    public static ClaimMode resolve(GadgetInteractReq req) {
        if (req == null) return ClaimMode.NORMAL_1X;
        return switch (req.getResinCostType()) {
            case ResinCostType_CONDENSE -> ClaimMode.CONDENSE;
            case ResinCostType_FRAGILE, ResinCostType_MATERIAL -> ClaimMode.FRAGILE;
            case ResinCostType_HCOIN -> ClaimMode.HCOIN;
            default -> {
                if (req.getIsUseCondenseResin()) yield ClaimMode.CONDENSE;
                int count = req.getResinCostCount();
                yield count == 2 || count == 40 || (count == 0 && req.getInteractCount() == 2)
                        ? ClaimMode.NORMAL_2X
                        : ClaimMode.NORMAL_1X;
            }
        };
    }

    public static void logInteract(int uid, GadgetInteractReq req, ClaimMode mode) {
        Grasscutter.getLogger()
                .debug("StatueClaim uid={} mode={} request={}", uid, mode, req);
    }
}
