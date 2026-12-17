package emu.grasscutter.net.packet;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.proto.AvatarTraceEffectChangeNotifyOuterClass.AvatarTraceEffectChangeNotify;
import emu.grasscutter.net.proto.CheckUgcUpdateReqOuterClass.CheckUgcUpdateReq;
import emu.grasscutter.net.proto.DeleteFriendReqOuterClass.DeleteFriendReq;
import emu.grasscutter.net.proto.GetFriendShowAvatarInfoReqOuterClass.GetFriendShowAvatarInfoReq;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.net.proto.SceneEntityInfoOuterClass.SceneEntityInfo;
import emu.grasscutter.net.proto.SceneEntityUpdateNotifyOuterClass.SceneEntityUpdateNotify;
import emu.grasscutter.net.proto.TpsAmmunitionChangeNotifyEntryOuterClass.TpsAmmunitionChangeNotifyEntry;
import emu.grasscutter.net.proto.TpsAmmunitionChangeNotifyOuterClass.TpsAmmunitionChangeNotify;
import emu.grasscutter.net.proto.UgcTypeOuterClass.UgcType;
import emu.grasscutter.net.proto.VisionTypeOuterClass.VisionType;
import emu.grasscutter.net.proto.WidgetDoBagRspOuterClass.WidgetDoBagRsp;
import emu.grasscutter.server.packet.recv.HandlerCheckUgcUpdateReq;
import emu.grasscutter.server.packet.recv.HandlerDeleteFriendReq;
import emu.grasscutter.server.packet.recv.HandlerGetFriendShowAvatarInfoReq;
import emu.grasscutter.server.packet.send.PacketDungeonPlayerDieRsp;
import emu.grasscutter.server.packet.send.PacketExecuteGadgetLuaRsp;
import emu.grasscutter.server.packet.send.PacketWidgetDoBagRsp;
import org.junit.jupiter.api.Test;

// Fixed 7.3.0 wire examples keep the checks independent of the generated field constants.
final class Protocol73SupplementTest {
    private static void assertHandler(int id, Class<? extends PacketHandler> handler) {
        var route = handler.getAnnotation(Opcodes.class);
        assertFalse(route.disabled());
        assertEquals(id, route.value());
    }

    @Test
    void requestsUseTheCurrentHandlersAndTags() throws Exception {
        assertHandler(8516, HandlerCheckUgcUpdateReq.class);
        assertEquals(UgcType.UgcType_MUSIC_GAME,
                CheckUgcUpdateReq.parseFrom(new byte[] {0x20, 1}).getUgcType());
        assertHandler(6520, HandlerDeleteFriendReq.class);
        assertEquals(42, DeleteFriendReq.parseFrom(new byte[] {0x38, 42}).getTargetUid());
        assertHandler(21472, HandlerGetFriendShowAvatarInfoReq.class);
        assertEquals(42, GetFriendShowAvatarInfoReq.parseFrom(new byte[] {0x40, 42}).getUid());
    }

    @Test
    void responsesUseTheirOwnRetcodeTags() {
        var dungeon = new PacketDungeonPlayerDieRsp(Retcode.RET_SVR_ERROR);
        assertEquals(26540, dungeon.getOpcode());
        assertArrayEquals(new byte[] {0x18, 1}, dungeon.getData());
        var gadget = new PacketExecuteGadgetLuaRsp(1);
        assertEquals(3054, gadget.getOpcode());
        assertArrayEquals(new byte[] {0x30, 1}, gadget.getData());
        var widget = new PacketWidgetDoBagRsp(42);
        assertEquals(20343, widget.getOpcode());
        assertArrayEquals(new byte[] {0x48, 42}, widget.getData());
        assertEquals(15, WidgetDoBagRsp.RETCODE_FIELD_NUMBER);
    }

    @Test
    void entityNotificationsUseDistinctEntityTags() {
        var entity = SceneEntityInfo.getDefaultInstance();
        assertEquals(26251, PacketOpcodes.AvatarTraceEffectChangeNotify);
        var trace = AvatarTraceEffectChangeNotify.newBuilder().setEntityInfo(entity).build();
        assertArrayEquals(new byte[] {0x32, 0}, trace.toByteArray());
        assertEquals(22935, PacketOpcodes.SceneEntityUpdateNotify);
        var update = SceneEntityUpdateNotify.newBuilder()
                .addEntityList(entity)
                .setAppearType(VisionType.VisionType_VISION_MEET)
                .setParam(42)
                .build();
        assertArrayEquals(new byte[] {0x1a, 0, 0x38, 1, 0x70, 42}, update.toByteArray());
    }

    @Test
    void ammunitionUsesTheCurrentListAndEntryTags() {
        assertEquals(7080, PacketOpcodes.TpsAmmunitionChangeNotify);
        var change = TpsAmmunitionChangeNotify.newBuilder()
                .addAmmunitionList(TpsAmmunitionChangeNotifyEntry.newBuilder()
                        .setChangeCount(12)
                        .setAmmunitionConfigId(42))
                .build();
        assertArrayEquals(new byte[] {0x4a, 4, 0x20, 12, 0x50, 42}, change.toByteArray());
    }
}
