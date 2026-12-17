package emu.grasscutter.server.packet.recv;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.beyond.BeyondAvatarSystem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.BeyondChangeHallAvatarReqOuterClass.BeyondChangeHallAvatarReq;
import emu.grasscutter.net.proto.BeyondChangeHallAvatarRspOuterClass.BeyondChangeHallAvatarRsp;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.BeyondChangeHallAvatarReq)
public final class HandlerBeyondSelectAvatarReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = BeyondChangeHallAvatarReq.parseFrom(payload);
        int sequence = header == null ? 0 : PacketHead.parseFrom(header).getClientSequenceId();
        Retcode result;
        try {
            result = BeyondAvatarSystem.selectAvatar(session.getPlayer(), request.getAvatarGuid());
        } catch (RuntimeException error) {
            Grasscutter.getLogger()
                    .error(
                            "Beyond avatar selection failed for {}",
                            session.getPlayer().getUid(),
                            error);
            result = Retcode.RET_FAIL;
        }
        var packet = new BasePacket(PacketOpcodes.BeyondChangeHallAvatarRsp, sequence);
        packet.setData(
                BeyondChangeHallAvatarRsp
                        .newBuilder()
                        .setRetcode(result.getNumber())
                        .setAvatarGuid(session.getPlayer().getBeyondAvatarGuid()));
        session.send(packet);
    }
}
