package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.battlepass.BattlePassCompatHelper;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SetBattlePassViewedReqOuterClass.SetBattlePassViewedReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketSetBattlePassViewedRsp;

@Opcodes(PacketOpcodes.SetBattlePassViewedReq)
public class HandlerSetBattlePassViewedReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        int scheduleId = SetBattlePassViewedReq.parseFrom(payload).getScheduleId();
        if (scheduleId <= 0) scheduleId = BattlePassCompatHelper.SCHEDULE_ID;
        if (session.getPlayer() != null && session.getPlayer().getBattlePassManager() != null) {
            session.getPlayer().getBattlePassManager().updateViewed();
        }
        session.send(new PacketSetBattlePassViewedRsp(scheduleId));
    }
}
