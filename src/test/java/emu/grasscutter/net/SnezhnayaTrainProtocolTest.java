package emu.grasscutter.net;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.SnezhnayaTrainCallNotifyOuterClass.SnezhnayaTrainCallNotify;
import emu.grasscutter.net.proto.SnezhnayaTrainCallReqOuterClass.SnezhnayaTrainCallReq;
import emu.grasscutter.net.proto.SnezhnayaTrainSetDestReqOuterClass.SnezhnayaTrainSetDestReq;
import emu.grasscutter.net.proto.SnezhnayaTrainStateOuterClass.SnezhnayaTrainState;
import emu.grasscutter.net.proto.SnezhnayaTrainMapInfoNotifyOuterClass.SnezhnayaTrainMapInfoNotify;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 7.3 fixtures with the route and coordinates from the previous train captures. */
final class SnezhnayaTrainProtocolTest {
    private static byte[] hex(String s) {
        return HexFormat.of().parseHex(s);
    }

    @Test
    void usesSevenThreeTrainRoutes() {
        assertEquals(9454, PacketOpcodes.SnezhnayaTrainCallReq);
        assertEquals(28608, PacketOpcodes.SnezhnayaTrainCallNotify);
        assertEquals(6819, PacketOpcodes.SnezhnayaTrainMapInfoNotify);
        assertEquals(7096, PacketOpcodes.SnezhnayaTrainSetDestReq);
    }

    @Test
    void callReqCarriesTheCurveTheClientStandsBy() throws Exception {
        var req =
                SnezhnayaTrainCallReq.parseFrom(
                        hex(
                                "2a2010a7a080b10118042574aca63e2d1f9697403a0c0a0aa6a080b101a7a080b101"));
        var info = req.getVineManRunPlatform();
        assertEquals(371200039, info.getCurveId());
        assertEquals(4, info.getCurveGroupId());
        assertEquals(0.3255f, info.getPointProgress(), 1e-4f);
        assertEquals(4.737f, info.getSpeed(), 1e-3f);
        assertEquals(List.of(371200038, 371200039), info.getCurveGroupList(0).getCurveIdListList());
    }

    @Test
    void callNotifySelectsTheTrack() throws Exception {
        assertEquals(2, SnezhnayaTrainCallNotify.parseFrom(hex("5802")).getTrackId());
        assertEquals(
                "5802",
                HexFormat.of()
                        .formatHex(
                                SnezhnayaTrainCallNotify.newBuilder()
                                        .setTrackId(2)
                                        .build()
                                        .toByteArray()));
    }

    @Test
    void stateNotifyBeforeAndAfterDeparture() throws Exception {
        var waiting =
                SnezhnayaTrainMapInfoNotify.parseFrom(
                        hex("3a0f0d97840546153d1152431d20d8f445600478a7a080b101"));
        assertEquals(371200039, waiting.getCurveId());
        assertEquals(4, waiting.getPointIndex());
        assertEquals(8545.1f, waiting.getPos().getX(), 0.1f);
        assertEquals(SnezhnayaTrainState.SNEZHNAYA_TRAIN_STATE_NONE, waiting.getState());

        var running =
                SnezhnayaTrainMapInfoNotify.parseFrom(
                        hex(
                                "180328013a0f0d0ca1054615921152431d499af3454202010260046a03010203700178c5a080b101"));
        assertEquals(371200069, running.getCurveId());
        assertEquals(3, running.getDestId());
        assertEquals(1, running.getSourceId());
        assertEquals(List.of(1, 2), running.getPassedStationIdListList());
        assertEquals(List.of(1, 2, 3), running.getStationIdListList());
        assertEquals(SnezhnayaTrainState.SNEZHNAYA_TRAIN_STATE_RUNNING, running.getState());
    }

    @Test
    void setRouteReqNamesTheDestination() throws Exception {
        var req =
                SnezhnayaTrainSetDestReq.parseFrom(
                        hex(
                                "2a250a2387a080b10188a080b101a6a080b101c5a080b101c6a080b101a9a080b101aaa080b1013a0301020340035001"));
        assertEquals(1, req.getSourceId());
        assertEquals(3, req.getDestId());
        assertEquals(List.of(1, 2, 3), req.getStationIdListList());
        assertEquals(
                List.of(
                        371200007, 371200008, 371200038, 371200069, 371200070, 371200041,
                        371200042),
                req.getCurveGroupList(0).getCurveIdListList());
    }
}
