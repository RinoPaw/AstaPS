package emu.grasscutter.game.beyond;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.CodedInputStream;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.game.player.BeyondProfilePictureTable;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.proto.BeyondDoGachaRsp._BeyondDoGachaRsp;
import emu.grasscutter.net.proto.BeyondProfilePictureDataNotify._BeyondProfilePictureDataNotify;
import emu.grasscutter.net.proto.GetBeyondGachaInfoRsp._GetBeyondGachaInfoRsp;
import emu.grasscutter.net.proto.GetBeyondPlayerInfoRsp._GetBeyondPlayerInfoRsp;
import emu.grasscutter.net.proto.GetBeyondPlayerSocialInfoRsp._GetBeyondPlayerSocialInfoRsp;
import emu.grasscutter.net.proto.PacketHeadOuterClass.PacketHead;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.net.proto.SetBeyondProfilePictureRspOuterClass.SetBeyondProfilePictureRsp;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.recv.*;
import emu.grasscutter.server.packet.send.PacketBeyondProfilePictureDataNotify;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class BeyondPlayerServicesTest {
    private Field tableField;
    private Object previousTable;
    private RecordingPlayer player;
    private RecordingSession session;
    private final byte[] header =
            PacketHead.newBuilder().setClientSequenceId(321).build().toByteArray();

    @BeforeEach
    void setup() throws Exception {
        tableField = BeyondProfilePictureTable.class.getDeclaredField("entries");
        tableField.setAccessible(true);
        previousTable = tableField.get(null);
        tableField.set(
                null,
                List.of(
                        new BeyondProfilePictureTable.Entry(900001, "", 0),
                        new BeyondProfilePictureTable.Entry(900002, "", 0),
                        new BeyondProfilePictureTable.Entry(900003, "", 0)));
        player = new RecordingPlayer();
        player.setUid(1099);
        player.setNickname("Test Nickname");
        player.setSignature("Test Signature");
        player.setHeadImage(2);
        player.saves = 0;
        session = new RecordingSession();
        session.setPlayer(player);
        player.setSession(session);
    }

    @AfterEach
    void restore() throws Exception {
        tableField.set(null, previousTable);
    }

    @Test
    void beyondPortraitUseRequestPersistsItsOwnSelectionAndSendsNativeReply()
            throws Exception {
        assertEquals(
                1687,
                HandlerSetBeyondProfilePictureReq.class.getAnnotation(Opcodes.class).value());
        // Captured editor Use action: field 3 = 900001.
        new HandlerSetBeyondProfilePictureReq()
                .handle(session, header, HexFormat.of().parseHex("10a1f736"));
        assertEquals(900001, player.getBeyondProfilePictureId());
        assertEquals(2, player.getHeadImage());
        assertEquals(1, player.saves);
        assertEquals(2, session.packets.size());
        var reply = session.packets.getFirst();
        assertEquals(28979, reply.getOpcode());
        assertEquals(321, PacketHead.parseFrom(reply.getHeader()).getClientSequenceId());
        var wire = CodedInputStream.newInstance(reply.getData());
        assertEquals(96, wire.readTag()); // Picture ID at field 12.
        assertEquals(900001, wire.readUInt32());
        assertTrue(wire.isAtEnd());
        assertEquals(7579, session.packets.getLast().getOpcode());
        var current =
                _BeyondProfilePictureDataNotify.parseFrom(session.packets.getLast().getData());
        assertEquals(900001, current.getBeyondProfilePicture().getProfilePictureId());
        assertEquals(0, current.getSlotInfoListCount());
        // Login uses this same snapshot rather than converting it back to the Teyvat portrait.
        assertEquals(
                current,
                _BeyondProfilePictureDataNotify.parseFrom(
                        new PacketBeyondProfilePictureDataNotify(player).getData()));
    }

    @Test
    void unknownOrUnbackedPhotoSelectionsFailWithoutSaving() throws Exception {
        var handler = new HandlerSetBeyondProfilePictureReq();
        handler.handle(session, header, HexFormat.of().parseHex("1001"));
        assertEquals(
                Retcode.RET_PROFILE_PICTURE_NOT_UNLOCKED_VALUE,
                SetBeyondProfilePictureRsp.parseFrom(session.packets.getLast().getData())
                        .getRetcode());
        handler.handle(session, header, HexFormat.of().parseHex("10a1f7365801"));
        assertEquals(
                Retcode.RET_BEYOND_PROFILE_PICTURE_NO_CUSTOM_VALUE,
                SetBeyondProfilePictureRsp.parseFrom(session.packets.getLast().getData())
                        .getRetcode());
        assertEquals(0, player.saves);
        assertEquals(0, player.getBeyondProfilePictureId());
    }

    @Test
    void socialQueryReturnsRealProfileAndOnlyMarksMissingUidsInvalid() throws Exception {
        // Packed UIDs [1099,97,99], param UINT32_MAX-1.
        new HandlerGetBeyondPlayerSocialInfoReq()
                .handle(session, header, HexFormat.of().parseHex("5204cb08616358feffffff0f"));
        var packet = session.packets.getFirst();
        assertEquals(20415, packet.getOpcode());
        assertEquals(321, PacketHead.parseFrom(packet.getHeader()).getClientSequenceId());
        var response = _GetBeyondPlayerSocialInfoRsp.parseFrom(packet.getData());
        assertEquals(-2, response.getParam());
        assertEquals(List.of(97, 99), response.getInvalidPlayerUidListList());
        var profile = response.getBeyondPlayerSocialInfoList(0);
        assertEquals(1099, profile.getUid());
        assertEquals("Test Nickname", profile.getNickname());
        assertEquals("Test Signature", profile.getSignature());
        assertEquals(900003, profile.getBeyondProfilePicture().getProfilePictureId());
        assertEquals(2, profile.getProfilePicture().getProfilePictureId());
        assertEquals(0, player.saves);
    }

    @Test
    @Tag("integration") // Requires the external resource pack.
    void validPreviewDrawFailsForMissingDrawConfigurationWithoutMutatingTheAccount()
            throws Exception {
        var request =
                emu.grasscutter.net.proto.BeyondDoGachaReq._BeyondDoGachaReq.newBuilder()
                        .setBeyondGachaType(1000)
                        .setScheduleId(1)
                        .setGachaTimes(1)
                        .setVerifyCode(BeyondGachaCatalog.VERIFY_CODE)
                        .build();
        new HandlerBeyondDoGachaReq().handle(session, header, request.toByteArray());
        var response = _BeyondDoGachaRsp.parseFrom(session.packets.getLast().getData());
        assertEquals(Retcode.RET_NOT_FOUND_CONFIG_VALUE, response.getRetcode());
        assertEquals(0, response.getBeyondGachaItemListCount());
        assertEquals(0, player.saves);
        assertTrue(player.getBeyondInventory().getMaterials().isEmpty());
        assertTrue(player.getBeyondInventory().getCostumes().isEmpty());
    }

    @Test
    void presenceQueryReadsCurrentUidAndReasonFields() throws Exception {
        new HandlerGetBeyondPlayerInfoReq()
                .handle(session, header, HexFormat.of().parseHex("7a02cb085007"));
        var packet = session.packets.getFirst();
        assertEquals(5626, packet.getOpcode());
        assertEquals(321, PacketHead.parseFrom(packet.getHeader()).getClientSequenceId());
        var response = _GetBeyondPlayerInfoRsp.parseFrom(packet.getData());
        assertEquals(7, response.getReason());
        assertEquals(1099, response.getBeyondPlayerInfo(0).getUid());
    }

    @Test
    @Tag("integration") // Requires the external resource pack.
    void gachaQueriesListLocalPreviewsWhileStaleDrawsFailWithoutCostsOrRewards() throws Exception {
        new HandlerGetBeyondGachaInfoReq().handle(session, header, new byte[0]);
        var infoPacket = session.packets.getFirst();
        assertEquals(72, infoPacket.getOpcode());
        assertEquals(321, PacketHead.parseFrom(infoPacket.getHeader()).getClientSequenceId());
        var info = _GetBeyondGachaInfoRsp.parseFrom(infoPacket.getData());
        assertEquals(0, info.getRetcode());
        assertEquals(21, info.getBeyondGachaInfoListCount());
        new HandlerBeyondDoGachaReq()
                .handle(session, header, HexFormat.of().parseHex("080a48015801"));
        var drawPacket = session.packets.getLast();
        assertEquals(21012, drawPacket.getOpcode());
        var draw = _BeyondDoGachaRsp.parseFrom(drawPacket.getData());
        assertEquals(Retcode.RET_BEYOND_GACHA_SCHEDULE_INVALID_VALUE, draw.getRetcode());
        assertEquals(1, draw.getScheduleId());
        assertEquals(10, draw.getGachaTimes());
        assertEquals(0, draw.getBeyondGachaItemListCount());
        assertEquals(0, player.saves);
    }

    private static final class RecordingSession extends GameSession {
        final List<BasePacket> packets = new ArrayList<>();

        RecordingSession() {
            super(null);
        }

        @Override
        public void send(BasePacket packet) {
            packets.add(packet);
        }
    }

    private static final class RecordingPlayer extends Player {
        int saves;

        @Override
        public Optional<emu.grasscutter.game.home.GameHome> tryGetHome() {
            return Optional.empty();
        }

        @Override
        public void save() {
            saves++;
        }
    }
}
