package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.BeyondHallSwitchSceneTemplateReqOuterClass.BeyondHallSwitchSceneTemplateReq;
import emu.grasscutter.net.proto.BeyondHallSwitchSceneTemplateRspOuterClass.BeyondHallSwitchSceneTemplateRsp;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketBeyondHallTemplatesNotify;

@Opcodes(PacketOpcodes.BeyondHallSwitchSceneTemplateReq)
public final class HandlerBeyondHallTemplateReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        BeyondHallSwitchSceneTemplateReq.parseFrom(payload);
        int sequence = header == null ? 0 : PacketHead.parseFrom(header).getClientSequenceId();
        session.send(new PacketBeyondHallTemplatesNotify());
        var packet = new BasePacket(PacketOpcodes.BeyondHallSwitchSceneTemplateRsp, sequence);
        packet.setData(
                BeyondHallSwitchSceneTemplateRsp
                        .newBuilder()
                        .setRetcode(Retcode.RET_HALL_SYSTEM_ARCHIVE_NOT_EXIST_VALUE));
        session.send(packet);
    }
}
