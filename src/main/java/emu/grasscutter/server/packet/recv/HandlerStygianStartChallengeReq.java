package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.activity.leylinechallenge.StygianNativeEntry;
import emu.grasscutter.game.activity.leylinechallenge.StygianProtocol;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.LeyLineChallengeEnterReqOuterClass.LeyLineChallengeEnterReq;
import emu.grasscutter.server.game.GameSession;
import java.io.IOException;
import java.util.List;

@Opcodes(PacketOpcodes.LeyLineChallengeEnterReq)
public final class HandlerStygianStartChallengeReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var p = session.getPlayer();
        if (p == null) return;
        int difficulty;
        List<List<Integer>> teams;
        try {
            var req = LeyLineChallengeEnterReq.parseFrom(payload);
            difficulty = req.getDifficulty();
            teams = StygianProtocol.parseTeamList(req.getTeamListList());
        } catch (IOException invalid) {
            Grasscutter.getLogger()
                    .warn("Invalid Stygian enter teams uid={}: {}", p.getUid(), invalid.getMessage());
            session.send(StygianProtocol.enterRsp(14276));
            return;
        }
        int retcode = StygianNativeEntry.enter(p, difficulty, teams);
        session.send(StygianProtocol.enterRsp(retcode));
    }
}
