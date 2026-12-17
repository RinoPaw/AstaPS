package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.leylinechallenge.StygianMatchmaking;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.PlayerGuestConfirmMatchReqOuterClass.PlayerGuestConfirmMatchReq;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.PlayerGuestConfirmMatchReq)
public final class HandlerPlayerGuestConfirmMatchReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var p = session.getPlayer();
        if (p == null) return;
        if (!StygianMatchmaking.of(p.getServer()).reserved(p.getUid())) return;
        var req = PlayerGuestConfirmMatchReq.parseFrom(payload);
        StygianMatchmaking.of(p.getServer())
                .confirm(p, req.getMatchTypeValue(), req.getIsAgreed(), true);
    }
}
