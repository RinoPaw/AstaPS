package emu.grasscutter.game.activity.leylinechallenge;

import emu.grasscutter.net.proto.LeyLineChallengeSetRoundTeamReqOuterClass.LeyLineChallengeSetRoundTeamReq;
import java.io.IOException;
import java.util.List;

/** A high-difficulty round can use the existing party and omit the team. */
public record StygianRoundRequest(int round, List<Integer> avatars, boolean hasTeam) {
    public static StygianRoundRequest parse(byte[] payload) throws IOException {
        var req = LeyLineChallengeSetRoundTeamReq.parseFrom(payload);
        int round = req.getRoundId();
        if (round < 1 || round > 3) throw new IOException("Invalid round: " + round);
        if (!req.hasTeam()) return new StygianRoundRequest(round, List.of(), false);
        var avatars = StygianProtocol.parseTeam(req.getTeam());
        if (avatars.isEmpty()) throw new IOException("Empty explicit team");
        return new StygianRoundRequest(round, avatars, true);
    }
}
