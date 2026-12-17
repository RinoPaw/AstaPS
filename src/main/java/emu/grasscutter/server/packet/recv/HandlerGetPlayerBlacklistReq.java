package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.GetPlayerBlacklistRspOuterClass.GetPlayerBlacklistRsp;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.GetPlayerBlacklistReq)
public class HandlerGetPlayerBlacklistReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var response = new BasePacket(PacketOpcodes.GetPlayerBlacklistRsp, true);
        // The server currently has no stored blacklist entries.
        response.setData(GetPlayerBlacklistRsp.getDefaultInstance());
        session.send(response);
    }
}
