package emu.grasscutter.game.battlepass;

import emu.grasscutter.net.proto.BattlePassCycleOuterClass.BattlePassCycle;
import emu.grasscutter.net.proto.BattlePassProductOuterClass.BattlePassProduct;
import emu.grasscutter.net.proto.BattlePassRewardPlanOption._BattlePassRewardPlanOption;
import emu.grasscutter.net.proto.BattlePassScheduleOuterClass.BattlePassSchedule;
import emu.grasscutter.net.proto.BattlePassUnlockStatusOuterClass.BattlePassUnlockStatus;
import emu.grasscutter.utils.GameDay;
import java.time.Instant;
import java.time.OffsetDateTime;

/** Builds the compatibility schedule with generated protobuf classes only. */
public final class SafeBattlePassSchedule {
    public static final int SCHEDULE_ID = 7300;

    // The 7.3 schedule has six 7-day cycles. Its Excel dates are 1998 placeholders.
    // Align the local display window to the Shanghai reset in release week. This does
    // not reset saved progress or grant a second set of rewards when the window rolls.
    private static final long FIRST_WEEK =
            OffsetDateTime.parse("2026-12-14T04:00:00+08:00").toEpochSecond();
    private static final long WEEK = 7L * 24 * 3600;
    private static final long PERIOD = 6 * WEEK;

    record Window(int begin, int end, int cycle) {}

    static Window window(long now) {
        long elapsed = Math.floorMod(now - FIRST_WEEK, PERIOD);
        long begin = now - elapsed;
        return new Window((int) begin, (int) (begin + PERIOD - 1), (int) (elapsed / WEEK) + 1);
    }

    private SafeBattlePassSchedule() {}

    public static BattlePassSchedule build(BattlePassManager battlePassManager) {
        return build(battlePassManager, Instant.now().getEpochSecond());
    }

    static BattlePassSchedule build(BattlePassManager battlePassManager, long now) {
        int level = battlePassManager != null ? battlePassManager.getLevel() : 0;
        int point = battlePassManager != null ? battlePassManager.getPoint() : 0;
        int cyclePoints = battlePassManager != null ? battlePassManager.getCyclePoints() : 0;
        boolean paid = battlePassManager != null && battlePassManager.isPaid();
        int plan =
                battlePassManager != null && battlePassManager.getPlayer() != null
                        ? Math.max(
                                1,
                                BattlePassCompatHelper.getSelectedPlan(
                                        battlePassManager.getPlayer()))
                        : 1;

        var window = window(now);
        int cycleStart = (int) GameDay.weeklyResetTime(now);
        int cycleEnd = (int) (GameDay.nextWeeklyResetTime(now) - 1);

        BattlePassProduct product =
                BattlePassProduct.newBuilder()
                        // Legacy 6.x fields retained for clients that still read them.
                        .setNormalProductId("201")
                        .setExtraProductId("202")
                        .setUpgradeProductId("203")
                        .build();

        BattlePassSchedule.Builder builder =
                BattlePassSchedule.newBuilder()
                        .setProductInfo(product)
                        .setIsViewed(true)
                        .setUnlockStatus(
                                paid
                                        ? BattlePassUnlockStatus
                                                .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_PAID
                                        : BattlePassUnlockStatus
                                                .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_FREE)
                        .setEndTime(window.end())
                        .setCurCycle(
                                BattlePassCycle.newBuilder()
                                        .setBeginTime(cycleStart)
                                        .setEndTime(cycleEnd)
                                        .setCycleIdx(window.cycle())
                                        .build())
                        .setScheduleId(SCHEDULE_ID)
                        .setBeginTime(window.begin())
                        .setLevel(level)
                        .setPaidPlatformFlags(paid ? 3 : 0)
                        .setCurCyclePoints(cyclePoints)
                        .setPoint(point);

        for (int i = 1; i <= 5; i++) {
            builder.addRewardPlanOptionList(
                    _BattlePassRewardPlanOption.newBuilder()
                            .setBattlePassPlan(plan)
                            .setTierId(i)
                            .setIsPlanLocked(false)
                            .build());
        }

        if (battlePassManager != null && battlePassManager.getTakenRewards() != null) {
            for (BattlePassReward reward : battlePassManager.getTakenRewards().values()) {
                if (reward == null || !paid && reward.isPaid()) continue;
                builder.addRewardTakenList(reward.toProto());
            }
        }
        return builder.build();
    }
}
