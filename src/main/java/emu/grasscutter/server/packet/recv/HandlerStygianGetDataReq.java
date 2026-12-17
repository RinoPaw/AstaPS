package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.leylinechallenge.LeyLineChallengeActivityHandler;
import emu.grasscutter.game.activity.leylinechallenge.LeyLineChallengeData;
import emu.grasscutter.game.activity.leylinechallenge.StygianProtocol;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.LeyLineChallengeGetDataReq)
public final class HandlerStygianGetDataReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        if (session.getPlayer() == null) return;
        var schedule = LeyLineChallengeData.currentSchedule();
        boolean active = LeyLineChallengeData.isScheduleActive(schedule);
        session.send(
                StygianProtocol.getDataRsp(
                        0, LeyLineChallengeActivityHandler.buildSummaryState(schedule, active)));
    }
}
