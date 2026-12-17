package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.leylinechallenge.StygianMatchmaking;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.MatchTypeOuterClass.MatchType;
import emu.grasscutter.net.proto.PlayerStartMatchReqOuterClass.PlayerStartMatchReq;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.PlayerStartMatchReq)
public final class HandlerPlayerStartMatchReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var p = session.getPlayer();
        if (p == null) return;
        var req = PlayerStartMatchReq.parseFrom(payload);
        int matchType = req.getMatchTypeValue();
        int dungeon = req.getDungeonId();
        if (req.getMatchType() != MatchType.MatchType_DUNGEON || dungeon < 20003 || dungeon > 20005) return;
        StygianMatchmaking.of(p.getServer())
                .start(p, matchType, dungeon, req.getMpPlayId(), req.getMatchId());
    }
}
