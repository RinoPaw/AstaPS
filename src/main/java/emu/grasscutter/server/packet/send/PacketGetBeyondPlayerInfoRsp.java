package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.beyond.BeyondPlayerProfiles;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.GetBeyondPlayerInfoReq._GetBeyondPlayerInfoReq;
import emu.grasscutter.net.proto.GetBeyondPlayerInfoRsp._GetBeyondPlayerInfoRsp;
import emu.grasscutter.server.game.GameSession;

public final class PacketGetBeyondPlayerInfoRsp extends BasePacket {
    public PacketGetBeyondPlayerInfoRsp(GameSession session, _GetBeyondPlayerInfoReq request, int sequence) {
        super(PacketOpcodes._GetBeyondPlayerInfoRsp, sequence);
        var result = _GetBeyondPlayerInfoRsp.newBuilder().setReason(request.getReason());
        for (int uid : request.getPlayerUidListList().stream().distinct().toList()) {
            var player = BeyondPlayerProfiles.resolve(session, uid);
            if (player != null) result.addBeyondPlayerInfo(BeyondPlayerProfiles.presence(player));
        }
        setData(result);
    }
}
