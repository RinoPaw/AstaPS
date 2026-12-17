package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.MoveTeamRspOuterClass.MoveTeamRsp;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;

public final class PacketMoveTeamRsp extends BasePacket {
    public PacketMoveTeamRsp(int source, int target, Retcode retcode) {
        super(PacketOpcodes.MoveTeamRsp);
        setData(
                MoveTeamRsp.newBuilder()
                        .setSourceTeamId(source)
                        .setTargetTeamId(target)
                        .setRetcode(retcode.getNumber()));
    }
}
