package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.MoveTeamReqOuterClass.MoveTeamReq;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketAvatarTeamAllDataNotify;
import emu.grasscutter.server.packet.send.PacketAvatarTeamUpdateNotify;
import emu.grasscutter.server.packet.send.PacketMoveTeamRsp;

@Opcodes(PacketOpcodes.MoveTeamReq)
public final class HandlerMoveTeamReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var player = session.getPlayer();
        if (player == null) return;
        var request = MoveTeamReq.parseFrom(payload);
        int source = request.getSourceTeamId();
        int target = request.getTargetTeamId();
        if (!player.getTeamManager().moveTeam(source, target)) {
            session.send(new PacketMoveTeamRsp(source, target, Retcode.RET_BACKUP_TEAM_ID_NOT_VALID));
            return;
        }

        player.save();
        player.sendPacket(new PacketAvatarTeamUpdateNotify(player));
        player.sendPacket(new PacketAvatarTeamAllDataNotify(player));
        session.send(new PacketMoveTeamRsp(source, target, Retcode.RET_SUCC));
    }
}
