package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.DungeonDieOptionRspOuterClass.DungeonDieOptionRsp;
import emu.grasscutter.net.proto.PlayerDieOptionOuterClass.PlayerDieOption;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;

public class PacketDungeonDieOptionRsp extends BasePacket {
    public PacketDungeonDieOptionRsp(Retcode retcode, PlayerDieOption dieOption, int reviveCount) {
        super(PacketOpcodes.DungeonDieOptionRsp);

        DungeonDieOptionRsp proto =
                DungeonDieOptionRsp.newBuilder()
                        .setRetcode(retcode.getNumber())
                        .setDieOption(dieOption)
                        .setReviveCount(Math.max(0, reviveCount))
                        .build();

        this.setData(proto);
    }
}
