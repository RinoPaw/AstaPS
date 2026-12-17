package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.SeeMonsterRspOuterClass.SeeMonsterRsp;

public class PacketSeeMonsterRsp extends BasePacket {
    public PacketSeeMonsterRsp() {
        this(0);
    }

    public PacketSeeMonsterRsp(int retcode) {
        super(PacketOpcodes.SeeMonsterRsp);
        setData(SeeMonsterRsp.newBuilder().setRetcode(retcode));
    }
}
