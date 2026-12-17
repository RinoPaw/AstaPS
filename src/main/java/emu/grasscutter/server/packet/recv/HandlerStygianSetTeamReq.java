package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.activity.leylinechallenge.LeyLineChallengeCombat;
import emu.grasscutter.game.activity.leylinechallenge.StygianProtocol;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.LeyLineChallengeSetTeamReqOuterClass.LeyLineChallengeSetTeamReq;
import emu.grasscutter.server.game.GameSession;
import java.io.IOException;

@Opcodes(PacketOpcodes.LeyLineChallengeSetTeamReq)
public final class HandlerStygianSetTeamReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var p = session.getPlayer();
        if (p == null) return;
        try {
            var req = LeyLineChallengeSetTeamReq.parseFrom(payload);
            var teams = StygianProtocol.parseTeamList(req.getTeamListList());
            int retcode = LeyLineChallengeCombat.setTeams(p, req.getDifficulty(), teams);
            session.send(StygianProtocol.setTeamRsp(retcode));
        } catch (IOException invalid) {
            Grasscutter.getLogger()
                    .warn("Invalid Stygian set-team request uid={}: {}", p.getUid(), invalid.getMessage());
            session.send(StygianProtocol.setTeamRsp(14276));
        }
    }
}
