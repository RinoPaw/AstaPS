package emu.grasscutter.game.player;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.MoveTeamReqOuterClass.MoveTeamReq;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.packet.send.PacketMoveTeamRsp;
import java.io.IOException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;

final class MoveTeamProtocolTest {
    @Test
    void requestAndResponseKeepSourceAndDestinationDistinct() throws IOException {
        assertEquals(2763, PacketOpcodes.AddBackupAvatarTeamReq);
        assertEquals(21709, PacketOpcodes.MoveTeamReq);
        var request = MoveTeamReq.parseFrom(HexFormat.of().parseHex("18016806"));
        assertEquals(6, request.getSourceTeamId());
        assertEquals(1, request.getTargetTeamId());
        var reply = new PacketMoveTeamRsp(6, 1, Retcode.RET_BACKUP_TEAM_ID_NOT_VALID);
        assertEquals(24279, reply.getOpcode());
        assertArrayEquals(HexFormat.of().parseHex("100638ad014801"), reply.getData());
    }

    @Test
    void movingAcrossADeletedTeamPreservesTheActivePartyAndIds() {
        var manager = new TeamManager(new Player());
        var teams = manager.getTeams();
        var original = teams.get(1);
        var backup = new TeamInfo();
        teams.put(6, backup);

        assertTrue(manager.moveTeam(6, 1));
        assertSame(backup, teams.get(1));
        assertSame(original, teams.get(2));
        assertEquals(2, manager.getCurrentTeamId());
        assertFalse(teams.containsKey(5));

        assertTrue(manager.moveTeam(2, 6));
        assertEquals(6, manager.getCurrentTeamId());
        assertSame(original, teams.get(6));
    }

    @Test
    void retiredAndUnknownFieldsCannotMoveAnyTeam() throws IOException {
        var manager = new TeamManager(new Player());
        var before = new LinkedHashMap<>(manager.getTeams());
        var request = MoveTeamReq.parseFrom(HexFormat.of().parseHex("38027801"));
        assertFalse(manager.moveTeam(request.getSourceTeamId(), request.getTargetTeamId()));
        assertFalse(manager.moveTeam(1, 99));
        assertEquals(before, manager.getTeams());
        assertEquals(1, manager.getCurrentTeamId());
    }
}
