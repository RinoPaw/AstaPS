package emu.grasscutter.server.packet.recv;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.BattlePassRewardData;
import emu.grasscutter.game.battlepass.BattlePassCompatHelper;
import emu.grasscutter.game.battlepass.BattlePassManager;
import emu.grasscutter.game.battlepass.BattlePassReward;
import emu.grasscutter.game.battlepass.BattlePassSelectChestHelper;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.BattlePassRewardTagOuterClass;
import emu.grasscutter.net.proto.BattlePassRewardTakeOptionOuterClass;
import emu.grasscutter.net.proto.BattlePassUnlockStatusOuterClass;
import emu.grasscutter.net.proto.TakeBattlePassRewardReqOuterClass.TakeBattlePassRewardReq;
import emu.grasscutter.server.game.GameSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Opcodes(PacketOpcodes.TakeBattlePassRewardReq)
public class HandlerTakeBattlePassRewardReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        Player player = session.getPlayer();
        if (player == null || player.getBattlePassManager() == null) return;
        BattlePassManager manager = player.getBattlePassManager();
        var options = TakeBattlePassRewardReq.parseFrom(payload).getTakeOptionListList();
        if (options.isEmpty() && payload.length == 0) {
            options = buildAllClaimableNonSelectable(manager);
        }
        manager.takeReward(options);
    }

    private static List<BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption>
            buildAllClaimableNonSelectable(BattlePassManager manager) {
        List<BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption> result =
                new ArrayList<>();
        int maxLevel = Math.min(Math.max(manager.getLevel(), 0), 50);
        Map<Integer, BattlePassReward> taken = manager.getTakenRewards();
        for (int level = 1; level <= maxLevel; level++) {
            BattlePassRewardData data =
                    GameData.getBattlePassRewardDataMap()
                            .get(BattlePassCompatHelper.rewardDataKey(level));
            if (data == null) {
                for (int plan = 1; plan <= 4 && data == null; plan++)
                    data = GameData.getBattlePassRewardDataMap().get(plan * 100 + level);
            }
            if (data == null) continue;
            addOptions(result, taken, level, data.getFreeRewardIdList(), false);
            if (manager.isPaid())
                addOptions(result, taken, level, data.getPaidRewardIdList(), true);
        }
        return result;
    }

    private static void addOptions(
            List<BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption> result,
            Map<Integer, BattlePassReward> taken,
            int level,
            List<Integer> ids,
            boolean paid) {
        if (ids == null) return;
        for (Integer id : ids) {
            if (id == null
                    || id <= 0
                    || taken.containsKey(id)
                    || BattlePassSelectChestHelper.isSelectableReward(id)) continue;
            result.add(
                    BattlePassRewardTakeOptionOuterClass.BattlePassRewardTakeOption.newBuilder()
                            .setOptionIdx(1)
                            .setTag(
                                    BattlePassRewardTagOuterClass.BattlePassRewardTag.newBuilder()
                                            .setRewardId(id)
                                            .setLevel(level)
                                            .setUnlockStatus(
                                                    paid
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
