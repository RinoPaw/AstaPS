package emu.grasscutter.net;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.DungeonWayPointActivateReqOuterClass.DungeonWayPointActivateReq;
import emu.grasscutter.net.proto.HomeSceneJumpReqOuterClass.HomeSceneJumpReq;
import emu.grasscutter.net.proto.SceneEntityDrownReqOuterClass.SceneEntityDrownReq;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/** Previously mapped messages, with current 7.3 bindings and the remaining unbound routes. */
final class KitkatMappedProtocolTest {
    @Test
    void opcodesAreMapped() {
        assertEquals(5203, PacketOpcodes.SceneEntityDrownReq);
        assertEquals(0, PacketOpcodes.SceneEntityDrownRsp);
        assertEquals(343, PacketOpcodes.WorldPlayerReviveReq);
        assertEquals(0, PacketOpcodes.WorldPlayerReviveRsp);
        assertEquals(28706, PacketOpcodes.DungeonWayPointActivateReq);
        assertEquals(1686, PacketOpcodes.HomeSceneJumpReq);
        // Verified 7.3 portrait/frame Use-button requests; keep these enabled on migration.
        assertEquals(6541, PacketOpcodes.SetPlayerHeadImageReq);
        assertEquals(9867, PacketOpcodes.SetPlayerProfileFrameReq);
    }

    @Test
    void requestsUseCurrentFieldsAndRetainTheUnboundDrownDescriptor() throws Exception {
        // entity_id 5 on field 4, way_point_id 7 on field 14, is_enter_room_scene on field 9.
        assertEquals(
                5, SceneEntityDrownReq.parseFrom(HexFormat.of().parseHex("0805")).getEntityId());
        assertEquals(
                7,
                DungeonWayPointActivateReq.parseFrom(HexFormat.of().parseHex("5007"))
                        .getWayPointId());
        assertTrue(
                HomeSceneJumpReq.parseFrom(HexFormat.of().parseHex("4801")).getIsEnterRoomScene());
    }

    @Test
    void onlyVerifiedCurrentEmptyQueriesAreEnabled() {
        // 这两条空请求均已核对 7.3 原生发包链。
        assertEquals(5999, PacketOpcodes.GetWorldMpInfoReq);
        assertEquals(9526, PacketOpcodes.GetMapMarkTipsReq);
    }
}
