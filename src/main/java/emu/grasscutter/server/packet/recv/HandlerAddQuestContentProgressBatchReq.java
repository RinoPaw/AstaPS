package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.quest.enums.QuestContent;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.AddQuestContentProgressBatchReq._AddQuestContentProgressBatchReq;
import emu.grasscutter.net.proto.AddQuestContentProgressBatchRsp._AddQuestContentProgressBatchRsp;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.server.game.GameSession;

/** Queue each reported step with the same validation as the single-entry request. */
@Opcodes(PacketOpcodes._AddQuestContentProgressBatchReq)
public class HandlerAddQuestContentProgressBatchReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var req = _AddQuestContentProgressBatchReq.parseFrom(payload);
        int sequence = header == null ? 0 : PacketHead.parseFrom(header).getClientSequenceId();
        var player = session.getPlayer();

        for (var info : req.getProgressInfoListList()) {
            var type = QuestContent.getContentTriggerByValue(info.getContentType());
            HandlerAddQuestContentProgressReq.queueReportedProgress(player, type, info.getParam());
        }

        var response = new BasePacket(PacketOpcodes._AddQuestContentProgressBatchRsp, sequence);
        response.setData(_AddQuestContentProgressBatchRsp.getDefaultInstance());
        session.send(response);
    }
}
