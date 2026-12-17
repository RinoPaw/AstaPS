package emu.grasscutter.net;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.GetPushTipsRewardReqOuterClass.GetPushTipsRewardReq;
import emu.grasscutter.net.proto.GetPushTipsRewardRspOuterClass.GetPushTipsRewardRsp;
import emu.grasscutter.net.proto.PushTipsAllDataNotifyOuterClass.PushTipsAllDataNotify;
import emu.grasscutter.net.proto.PushTipsChangeNotifyOuterClass.PushTipsChangeNotify;
import emu.grasscutter.net.proto.PushTipsDataOuterClass.PushTipsData;
import emu.grasscutter.net.proto.PushTipsReadFinishReqOuterClass.PushTipsReadFinishReq;
import emu.grasscutter.net.proto.PushTipsReadFinishRspOuterClass.PushTipsReadFinishRsp;
import emu.grasscutter.net.proto.SetCodexPushtipsReadReqOuterClass.SetCodexPushtipsReadReq;
import emu.grasscutter.net.proto.SetCodexPushtipsReadRspOuterClass.SetCodexPushtipsReadRsp;
import org.junit.jupiter.api.Test;

/** 7.3.0 field numbers and CmdIds of the push tips messages. */
final class PushTipsSchemaTest {
    @Test
    void commandIds() {
        assertEquals(23327, PacketOpcodes.PushTipsAllDataNotify);
        assertEquals(25924, PacketOpcodes.PushTipsChangeNotify);
        assertEquals(5176, PacketOpcodes.PushTipsReadFinishReq);
        assertEquals(24525, PacketOpcodes.PushTipsReadFinishRsp);
        assertEquals(1112, PacketOpcodes.GetPushTipsRewardReq);
        assertEquals(8566, PacketOpcodes.GetPushTipsRewardRsp);
        assertEquals(574, PacketOpcodes.SetCodexPushtipsReadReq);
        assertEquals(24544, PacketOpcodes.SetCodexPushtipsReadRsp);
    }

    @Test
    void tipDataAndAllDataNotify() {
        assertEquals(13, PushTipsData.STATE_FIELD_NUMBER);
        assertEquals(8, PushTipsData.PUSH_TIPS_ID_FIELD_NUMBER);
        assertEquals(10, PushTipsAllDataNotify.PUSH_TIPS_LIST_FIELD_NUMBER);
    }

    @Test
    void changeNotify() {
        assertEquals(4, PushTipsChangeNotify.PUSH_TIPS_LIST_FIELD_NUMBER);
        var descriptor = PushTipsChangeNotify.getDescriptor();
        assertEquals(9, descriptor.findFieldByName("_repeated_push_tips_id_list").getNumber());
    }

    @Test
    void readFinish() {
        assertEquals(5, PushTipsReadFinishReq.PUSH_TIPS_ID_FIELD_NUMBER);
        assertEquals(10, PushTipsReadFinishRsp.RETCODE_FIELD_NUMBER);
        assertEquals(1, PushTipsReadFinishRsp.PUSH_TIPS_ID_FIELD_NUMBER);
    }

    @Test
    void reward() {
        assertEquals(1, GetPushTipsRewardReq.PUSH_TIPS_ID_LIST_FIELD_NUMBER);
        assertEquals(11, GetPushTipsRewardRsp.PUSH_TIPS_ID_LIST_FIELD_NUMBER);
        assertEquals(6, GetPushTipsRewardRsp.RETCODE_FIELD_NUMBER);
    }

    @Test
    void codexRead() {
        assertEquals(15, SetCodexPushtipsReadReq.CODEX_ID_FIELD_NUMBER);
        assertEquals(4, SetCodexPushtipsReadReq.TYPE_ID_FIELD_NUMBER);
        assertEquals(12, SetCodexPushtipsReadRsp.TYPE_ID_FIELD_NUMBER);
        assertEquals(10, SetCodexPushtipsReadRsp.CODEX_ID_FIELD_NUMBER);
        assertEquals(6, SetCodexPushtipsReadRsp.RETCODE_FIELD_NUMBER);
    }
}
