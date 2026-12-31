package emu.grasscutter.game.dungeons;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.DungeonDieOptionRspOuterClass.DungeonDieOptionRsp;
import emu.grasscutter.net.proto.DungeonPlayerDieNotifyOuterClass.DungeonPlayerDieNotify;
import emu.grasscutter.net.proto.PlayerDieOptionOuterClass.PlayerDieOption;
import emu.grasscutter.net.proto.PlayerDieTypeOuterClass.PlayerDieType;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.packet.send.PacketDungeonDieOptionRsp;
import emu.grasscutter.server.packet.send.PacketDungeonPlayerDieNotify;
import org.junit.jupiter.api.Test;

final class DungeonReviveTest {
    @Test
    void computesRemainingReviveCountWithClamping() {
        assertEquals(10, DungeonManager.remainingReviveCount(10, 0));
        assertEquals(9, DungeonManager.remainingReviveCount(10, 1));
        assertEquals(0, DungeonManager.remainingReviveCount(10, 10));
        assertEquals(0, DungeonManager.remainingReviveCount(10, 15));
        assertEquals(0, DungeonManager.remainingReviveCount(0, 0));
        assertEquals(0, DungeonManager.remainingReviveCount(-2, 0));
        assertEquals(5, DungeonManager.remainingReviveCount(5, -1));
    }

    @Test
    void encodesDungeonPlayerDieNotifyWithDistinctEntityAndDefIds() throws Exception {
        var packet =
                new PacketDungeonPlayerDieNotify(
                        PlayerDieType.PlayerDieType_PLAYER_DIE_KILL_BY_MONSTER,
                        33554433,
                        20020101,
                        3004,
                        30,
                        10,
                        false);
        assertEquals(PacketOpcodes.DungeonPlayerDieNotify, packet.getOpcode());
        var proto = DungeonPlayerDieNotify.parseFrom(packet.getData());
        assertEquals(33554433, proto.getMurdererEntityId());
        assertEquals(20020101, proto.getMonsterId());
        assertEquals(3004, proto.getDungeonId());
        assertEquals(30, proto.getWaitTime());
        assertEquals(10, proto.getReviveCount());
    }

    @Test
    void encodesDungeonDieOptionRspFields() throws Exception {
        var packet =
                new PacketDungeonDieOptionRsp(
                        Retcode.RET_SUCC, PlayerDieOption.PlayerDieOption_DIE_OPT_REVIVE, 9);
        assertEquals(PacketOpcodes.DungeonDieOptionRsp, packet.getOpcode());
        var proto = DungeonDieOptionRsp.parseFrom(packet.getData());
        assertEquals(Retcode.RET_SUCC_VALUE, proto.getRetcode());
        assertEquals(PlayerDieOption.PlayerDieOption_DIE_OPT_REVIVE, proto.getDieOption());
        assertEquals(9, proto.getReviveCount());
    }
}
