/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  emu.grasscutter.Grasscutter
 *  emu.grasscutter.data.GameData
 *  emu.grasscutter.data.common.ItemParamData
 *  emu.grasscutter.data.common.ItemUseData
 *  emu.grasscutter.data.excels.BattlePassRewardData
 *  emu.grasscutter.data.excels.ItemData
 *  emu.grasscutter.data.excels.RewardData
 *  emu.grasscutter.game.battlepass.BattlePassManager
 *  emu.grasscutter.game.battlepass.BattlePassReward
 *  emu.grasscutter.game.inventory.GameItem
 *  emu.grasscutter.game.inventory.MaterialType
 *  emu.grasscutter.game.player.Player
 *  emu.grasscutter.game.props.ItemUseOp
 *  emu.grasscutter.net.packet.BasePacket
 *  emu.grasscutter.net.proto.BattlePassCycleOuterClass$BattlePassCycle
 *  emu.grasscutter.net.proto.BattlePassProductOuterClass$BattlePassProduct
 *  emu.grasscutter.net.proto.BattlePassRewardPlanOption$_BattlePassRewardPlanOption
 *  emu.grasscutter.net.proto.BattlePassRewardTagOuterClass$BattlePassRewardTag
 *  emu.grasscutter.net.proto.BattlePassRewardTakeOptionOuterClass$BattlePassRewardTakeOption
 *  emu.grasscutter.net.proto.BattlePassScheduleOuterClass$BattlePassSchedule
 *  emu.grasscutter.net.proto.BattlePassScheduleOuterClass$BattlePassSchedule$Builder
 *  emu.grasscutter.net.proto.BattlePassUnlockStatusOuterClass$BattlePassUnlockStatus
 *  emu.grasscutter.server.packet.send.PacketBattlePassCurScheduleUpdateNotify
 *  emu.grasscutter.server.packet.send.PacketBeyondBattlePassCurScheduleUpdateNotify
 *  emu.grasscutter.server.packet.send.PacketTakeBattlePassRewardRsp
 */
package emu.grasscutter.game.battlepass;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.BattlePassRewardData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.BattlePassRewardTagOuterClass;
import emu.grasscutter.net.proto.BattlePassRewardTakeOptionOuterClass;
import emu.grasscutter.net.proto.BattlePassScheduleOuterClass;
import emu.grasscutter.net.proto.BattlePassUnlockStatusOuterClass;
import emu.grasscutter.server.packet.send.PacketBattlePassCurScheduleUpdateNotify;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class BattlePassCompatHelper {
    public static final int SCHEDULE_ID = SafeBattlePassSchedule.SCHEDULE_ID;
    public static final int DEFAULT_PLAN = 1;
    public static final int BEYOND_SCHEDULE_ID = SafeBattlePassSchedule.SCHEDULE_ID;
    public static final int PLAN_SEGMENT_COUNT = 5;
    public static final int BEYOND_LEVEL = 30;
    public static final boolean DISABLE_UI = false;
    public static final boolean DISPLAY_TEST = false;
    public static final int DISPLAY_TEST_ROUND = 2;
    public static final boolean RESET_TAKEN_FOR_UI_CLAIM = false;
    public static final boolean AUTO_CLAIM_ON_LOGIN = false;
    private static final ConcurrentHashMap<Integer, Integer> SELECTED_PLAN =
            new ConcurrentHashMap();
    private static final ConcurrentHashMap<Integer, Boolean> CLAIMED_THIS_SESSION =
            new ConcurrentHashMap();
    private static final ConcurrentHashMap<Integer, Boolean> CLEARED_TAKEN_ONCE =
            new ConcurrentHashMap();
    private static final int[] BP_STACK_TRIPLE_ITEMS =
            new int[] {202, 104001, 104002, 104003, 104013};

    private BattlePassCompatHelper() {}

    public static int getSelectedPlan(Player player) {
        return player == null ? 1 : SELECTED_PLAN.getOrDefault(player.getUid(), 1);
    }

    public static void setSelectedPlan(Player player, int n) {
        if (player != null) {
            SELECTED_PLAN.put(player.getUid(), n > 0 ? n : 1);
        }
    }

    public static int rewardDataKey(int n) {
        return 100 + n;
    }

    static int scaledCount(int n, int n2) {
        if (n2 <= 0) {
            return n2;
        }
        for (int n3 : BP_STACK_TRIPLE_ITEMS) {
            if (n3 != n) continue;
            return Math.multiplyExact(n2, 3);
        }
        return n2;
    }

    static BattlePassUnlockStatusOuterClass.BattlePassUnlockStatus rewardStatus(
            BattlePassManager manager, int level, int rewardId) {
        if (level > 0 && level <= manager.getLevel() && rewardId > 0) {
            // The compatibility packets accept the reward plans present in the 7.2 tables.
            for (int plan = 1; plan <= 4; plan++) {
                var data = GameData.getBattlePassRewardDataMap().get(plan * 100 + level);
                if (data == null) continue;
                if (data.getFreeRewardIdList() != null
                        && data.getFreeRewardIdList().contains(rewardId)) {
                    return BattlePassUnlockStatusOuterClass.BattlePassUnlockStatus
                            .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_FREE;
                }
                if (manager.isPaid()
                        && data.getPaidRewardIdList() != null
                        && data.getPaidRewardIdList().contains(rewardId)) {
                    return BattlePassUnlockStatusOuterClass.BattlePassUnlockStatus
                            .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_PAID;
                }
            }
        }
        return BattlePassUnlockStatusOuterClass.BattlePassUnlockStatus
                .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_INVALID;
    }

    public static void clearSession(int n) {
        CLAIMED_THIS_SESSION.remove(n);
    }

    public static void clearPlayerState(int uid) {
        clearSession(uid);
        SELECTED_PLAN.remove(uid);
        CLEARED_TAKEN_ONCE.remove(uid);
    }

    public static int beginTime() {
        return SafeBattlePassSchedule.window(Instant.now().getEpochSecond()).begin();
    }

    public static int endTime() {
        return SafeBattlePassSchedule.window(Instant.now().getEpochSecond()).end();
    }

    public static BattlePassScheduleOuterClass.BattlePassSchedule buildSchedule(
            BattlePassManager battlePassManager) {
        return SafeBattlePassSchedule.build(battlePassManager);
    }

    public static boolean unlockPaidFromItem(Player player) {
        if (player != null && player.getBattlePassManager() != null) {
            BattlePassManager battlePassManager = player.getBattlePassManager();
            if (!BattlePassCompatHelper.setPaidFlag(battlePassManager, true)) {
                return false;
            }
            battlePassManager.save();
            player.sendPacket((BasePacket) new PacketBattlePassCurScheduleUpdateNotify(player));
            Grasscutter.getLogger()
                    .info("BattlePass unlocked paid via item uid={}", (Object) player.getUid());
            return true;
        }
        return false;
    }

    public static boolean setPaidFlag(BattlePassManager battlePassManager, boolean bl) {
        if (battlePassManager == null) return false;
        battlePassManager.setPaid(bl);
        return true;
    }

    public static void prepareClaimState(BattlePassManager battlePassManager) {}

    public static void ensureClaimReady(BattlePassManager battlePassManager) {
        if (battlePassManager == null || battlePassManager.getPlayer() == null) {
            // empty if block
        }
    }

    public static void claimAllAvailableOnce(BattlePassManager battlePassManager) {
        int n;
        if (battlePassManager != null
                && battlePassManager.getPlayer() != null
                && !Boolean.TRUE.equals(
                        CLAIMED_THIS_SESSION.putIfAbsent(
                                n = battlePassManager.getPlayer().getUid(), Boolean.TRUE))) {
            BattlePassCompatHelper.ensureClaimReady(battlePassManager);
            ArrayList<BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption> arrayList =
                    new ArrayList<
                            BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption>();
            for (int i = 1; i <= battlePassManager.getLevel() && i <= 50; ++i) {
                BattlePassRewardData battlePassRewardData =
                        (BattlePassRewardData)
                                GameData.getBattlePassRewardDataMap()
                                        .get(BattlePassCompatHelper.rewardDataKey(i));
                if (battlePassRewardData == null) continue;
                BattlePassCompatHelper.addOptions(
                        arrayList,
                        battlePassManager,
                        i,
                        battlePassRewardData.getFreeRewardIdList(),
                        false);
                BattlePassCompatHelper.addOptions(
                        arrayList,
                        battlePassManager,
                        i,
                        battlePassRewardData.getPaidRewardIdList(),
                        true);
            }
            if (arrayList.isEmpty()) {
                Grasscutter.getLogger()
                        .info("BattlePass auto-claim uid={} nothing left", (Object) n);
            } else {
                Grasscutter.getLogger()
                        .info(
                                "BattlePass auto-claim uid={} options={}",
                                (Object) n,
                                (Object) arrayList.size());
                try {
                    battlePassManager.takeReward(arrayList);
                } catch (Exception exception) {
                    CLAIMED_THIS_SESSION.remove(n);
                    Grasscutter.getLogger()
                            .error("BattlePass auto-claim failed uid=" + n, (Throwable) exception);
                }
            }
        }
    }

    private static void addOptions(
            List<BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption> list,
            BattlePassManager battlePassManager,
            int n,
            List<Integer> list2,
            boolean bl) {
        if (list2 != null) {
            for (int n2 : list2) {
                if (n2 <= 0 || battlePassManager.getTakenRewards().containsKey(n2)) continue;
                list.add(
                        BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption.newBuilder()
                                .setOptionIdx(1)
                                .setTag(
                                        BattlePassRewardTagOuterClass.BattlePassRewardTag
                                                .newBuilder()
                                                .setLevel(n)
                                                .setRewardId(n2)
                                                .setUnlockStatus(
                                                        bl
                                                                ? BattlePassUnlockStatusOuterClass
                                                                        .BattlePassUnlockStatus
                                                                        .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_PAID
                                                                : BattlePassUnlockStatusOuterClass
                                                                        .BattlePassUnlockStatus
                                                                        .BattlePassUnlockStatus_BATTLE_PASS_UNLOCK_FREE)
                                                .build())
                                .build());
            }
        }
    }

    public static void logBuilt(Player player, String string) {
        Grasscutter.getLogger()
                .info(
                        "BattlePassCompat {} uid={} uiDisabled={} displayTest={} r{} schedule={}",
                        new Object[] {
                            string, player != null ? player.getUid() : 0, DISABLE_UI, DISPLAY_TEST, DISPLAY_TEST_ROUND, SCHEDULE_ID
                        });
    }

    public static void logMissions(Player player, int n) {
        Grasscutter.getLogger()
                .info(
                        "BattlePass missions seeded uid={} count={}",
                        (Object) (player != null ? player.getUid() : 0),
                        (Object) n);
    }
}
