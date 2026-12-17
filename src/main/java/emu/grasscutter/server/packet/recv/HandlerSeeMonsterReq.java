package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.SeeMonsterReqOuterClass.SeeMonsterReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketAddSeenMonsterNotify;
import emu.grasscutter.server.packet.send.PacketSeeMonsterRsp;

@Opcodes(PacketOpcodes.SeeMonsterReq)
public class HandlerSeeMonsterReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        int monsterId = SeeMonsterReq.parseFrom(payload).getMonsterId();
        if (monsterId > 0) {
            session.send(new PacketAddSeenMonsterNotify(monsterId));
        }
        session.send(new PacketSeeMonsterRsp(0));
    }
}
