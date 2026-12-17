package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.leylinechallenge.StygianMatchmaking;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.PlayerCancelMatchReqOuterClass.PlayerCancelMatchReq;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.PlayerCancelMatchReq)
public final class HandlerPlayerCancelMatchReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var p = session.getPlayer();
        if (p == null) return;
        if (!StygianMatchmaking.of(p.getServer()).reserved(p.getUid())) return;
        var req = PlayerCancelMatchReq.parseFrom(payload);
        StygianMatchmaking.of(p.getServer()).cancel(p, req.getMatchTypeValue());
    }
}
