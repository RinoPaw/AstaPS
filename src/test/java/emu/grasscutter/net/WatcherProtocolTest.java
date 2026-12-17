package emu.grasscutter.net;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.IceCreatureDataNotifyOuterClass.IceCreatureDataNotify;
import emu.grasscutter.net.proto.IceCreatureTypeGadgetOuterClass.IceCreatureTypeGadget;
import emu.grasscutter.net.proto.IceCreatureSetTypeGadgetReqOuterClass.IceCreatureSetTypeGadgetReq;
import emu.grasscutter.net.proto.UnlockTransPointRspOuterClass.UnlockTransPointRsp;
import emu.grasscutter.net.proto.WatcherEventNotifyOuterClass.WatcherEventNotify;
import emu.grasscutter.net.proto.WatcherEventTypeNotifyOuterClass.WatcherEventTypeNotify;
import emu.grasscutter.server.packet.send.PacketWatcherAllDataNotify;
import emu.grasscutter.server.packet.send.PacketWatcherChangeNotify;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

final class WatcherProtocolTest {
    private static String hex(byte[] data) {
        return HexFormat.of().formatHex(data);
    }

    @Test
    void allDataListsWatchersOnFourteen() {
        var packet = new PacketWatcherAllDataNotify(List.of(80001));
        assertEquals(27522, packet.getOpcode());
        // watcher_list (14, packed): 80001 = 81 f1 04.
        assertEquals("720381f104", hex(packet.getData()));
    }

    @Test
    void legacyChangeRetainsItsDescriptorButHasNoCurrentRoute() {
        var packet = new PacketWatcherChangeNotify(List.of(), List.of(81005));
        assertEquals(0, packet.getOpcode());
        assertEquals("6203edf804", hex(packet.getData()));
    }

    @Test
    void clientEventsParseSevenThreeFields() throws Exception {
        // watcher_id (8) = 81005, add_progress (13) = 1.
        var event = WatcherEventNotify.parseFrom(HexFormat.of().parseHex("40edf8046801"));
        assertEquals(81005, event.getWatcherId());
        assertEquals(1, event.getAddProgress());
        assertEquals(24983, PacketOpcodes.WatcherEventNotify);

        // watcher_trigger_type (5) = 113, param_list (2) = [70510009], add_progress (10) = 1.
        var type =
                WatcherEventTypeNotify.parseFrom(
                        HexFormat.of().parseHex("2871" + "1204b9cbcf21" + "5001"));
        assertEquals(113, type.getWatcherTriggerType());
        assertEquals(List.of(70510009), type.getParamListList());
        assertEquals(1, type.getAddProgress());
    }

    @Test
    void unlockTransPointRspRetcodeOnFourteen() {
        assertEquals(21108, PacketOpcodes.UnlockTransPointRsp);
        assertEquals(
                "7001", hex(UnlockTransPointRsp.newBuilder().setRetcode(1).build().toByteArray()));
    }

    @Test
    void iceCreatureWheelUsesSevenThreeNativeFields() {
        assertEquals(29452, PacketOpcodes.IceCreatureDataNotify);
        var data =
                IceCreatureDataNotify.newBuilder()
                        .addUnlockedGadgetIdList(73094016)
                        .addTypeGadgetList(
                                IceCreatureTypeGadget.newBuilder().setGadgetId(73094016).setType(1))
                        .build()
                        .toByteArray();
        // Choices at field 4 include gadget and type at fields 3 and 15. Unlocks use field 5.
        assertEquals("2207" + "1880a7ed22" + "7801" + "2a0480a7ed22", hex(data));
    }

    @Test
    void iceCreatureSelectionParsesSevenThreeNativeFields() throws Exception {
        assertEquals(29930, PacketOpcodes.IceCreatureSetTypeGadgetReq);
        // gadget_id (5) = 73174021, auto_replace (6) = 2, type (10) = 21.
        var req =
                IceCreatureSetTypeGadgetReq.parseFrom(
                        HexFormat.of().parseHex("288598f22230025015"));
        assertEquals(21, req.getType());
        assertEquals(73174021, req.getGadgetId());
        assertEquals(2, req.getAutoReplaceValue());
    }
}
