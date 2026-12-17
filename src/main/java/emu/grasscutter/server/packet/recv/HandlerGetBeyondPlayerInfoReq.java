package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.GetBeyondPlayerInfoReq._GetBeyondPlayerInfoReq;
import emu.grasscutter.server.packet.send.PacketGetBeyondPlayerInfoRsp;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes._GetBeyondPlayerInfoReq)
public final class HandlerGetBeyondPlayerInfoReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = _GetBeyondPlayerInfoReq.parseFrom(payload);
        int sequence = header == null ? 0 : PacketHead.parseFrom(header).getClientSequenceId();
        session.send(new PacketGetBeyondPlayerInfoRsp(session, request, sequence));
    }
}
