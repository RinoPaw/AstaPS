package emu.grasscutter.game.activity.leylinechallenge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.LeyLineChallengeEnterReqOuterClass.LeyLineChallengeEnterReq;
import emu.grasscutter.net.proto.LeyLineChallengeSetTeamReqOuterClass.LeyLineChallengeSetTeamReq;
import emu.grasscutter.net.proto.LeyLineChallengeScheduleRecordOuterClass.LeyLineChallengeScheduleRecord;
import emu.grasscutter.net.proto.LeyLineChallengeDataOuterClass;
import emu.grasscutter.net.proto.LeyLineChallengeDifficultyInfoOuterClass.LeyLineChallengeDifficultyInfo;
import emu.grasscutter.net.proto.LeyLineChallengeDetailInfo._LeyLineChallengeDetailInfo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StygianProtocolTest {
    /** Read varints independently of the generated schema so wrong tags cannot round-trip. */
    private static Map<Integer, Integer> fields(byte[] payload) throws IOException {
        var result = new HashMap<Integer, Integer>();
        var in = CodedInputStream.newInstance(payload);
        for (int tag; (tag = in.readTag()) != 0; ) {
            if ((tag & 7) == 0) result.put(tag >>> 3, in.readUInt32());
            else if (!in.skipField(tag)) throw new IOException("Unexpected end group");
        }
        return result;
    }

    private static byte[] encodeTeam(boolean trial, int... avatars) throws IOException {
        var teamBytes = new ByteArrayOutputStream();
        var team = CodedOutputStream.newInstance(teamBytes);
        for (int id : avatars) {
            var avatarBytes = new ByteArrayOutputStream();
            var avatar = CodedOutputStream.newInstance(avatarBytes);
            if (trial) avatar.writeBool(7, true); // is_trial_avatar
            avatar.writeUInt32(4, id); // avatar_id
            avatar.flush();
            team.writeByteArray(10, avatarBytes.toByteArray()); // avatar_list
        }
        team.flush();
        return teamBytes.toByteArray();
    }

    private static byte[] roundRequest(int round, boolean trial, int... avatars)
            throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = CodedOutputStream.newInstance(bytes);
        out.writeByteArray(11, encodeTeam(trial, avatars)); // team
        out.writeUInt32(1, round); // round_id
        out.flush();
        return bytes.toByteArray();
    }

    @Test
    void verifiesAll73StygianAndMatchOpcodes() {
        assertEquals(27148, PacketOpcodes.LeyLineChallengeEnterReq);
        assertEquals(25459, PacketOpcodes.LeyLineChallengeEnterRsp);
        assertEquals(9584, PacketOpcodes.LeyLineChallengeSetTeamReq);
        assertEquals(867, PacketOpcodes.LeyLineChallengeSetTeamRsp);
        assertEquals(24444, PacketOpcodes.LeyLineChallengeSetRoundTeamReq);
        assertEquals(20958, PacketOpcodes.LeyLineChallengeSetRoundTeamRsp);
        assertEquals(24017, PacketOpcodes.LeyLineChallengeStartReq);
        assertEquals(27833, PacketOpcodes.LeyLineChallengeStartRsp);
        assertEquals(6596, PacketOpcodes.LeyLineChallengeRetryReq);
        assertEquals(1923, PacketOpcodes.LeyLineChallengeRetryRsp);
        assertEquals(27135, PacketOpcodes.LeyLineChallengeTerminateReq);
        assertEquals(21513, PacketOpcodes.LeyLineChallengeTerminateRsp);
        assertEquals(3815, PacketOpcodes.LeyLineChallengeStageNotify);
        assertEquals(28080, PacketOpcodes.LeyLineChallengeSettleNotify);
        assertEquals(5368, PacketOpcodes.LeyLineChallengeGetDataReq);
        assertEquals(77, PacketOpcodes.LeyLineChallengeGetDataRsp);
        assertEquals(21636, PacketOpcodes.GalleryInitNotify);
        assertEquals(9735, PacketOpcodes.SceneGalleryInfoNotify);
        assertEquals(7523, PacketOpcodes.GalleryStartNotify);
        assertEquals(20875, PacketOpcodes.GalleryStopNotify);
        assertEquals(22122, PacketOpcodes.GetAllSceneGalleryInfoRsp);
        assertEquals(8810, PacketOpcodes.PlayerStartMatchReq);
        assertEquals(6936, PacketOpcodes.PlayerStartMatchRsp);
        assertEquals(2040, PacketOpcodes.PlayerMatchInfoNotify);
        assertEquals(2439, PacketOpcodes.PlayerMatchSuccNotify);
        assertEquals(69, PacketOpcodes.PlayerMatchStopNotify);
        assertEquals(26522, PacketOpcodes.PlayerCancelMatchReq);
        assertEquals(20440, PacketOpcodes.PlayerCancelMatchRsp);
        assertEquals(25317, PacketOpcodes.PlayerConfirmMatchReq);
        assertEquals(6692, PacketOpcodes.PlayerConfirmMatchRsp);
        assertEquals(2017, PacketOpcodes.PlayerGuestConfirmMatchReq);
        assertEquals(27683, PacketOpcodes.PlayerGuestConfirmMatchRsp);
        assertEquals(6408, PacketOpcodes.PlayerMatchAgreedResultNotify);
    }

    @Test
    void roundRequestParsesExplicitAndHighDifficultyRoundOnlyPayloads() throws IOException {
        var request = StygianRoundRequest.parse(roundRequest(2, false, 10000007, 10000021));
        assertEquals(2, request.round());
        assertTrue(request.hasTeam());
        assertEquals(List.of(10000007, 10000021), request.avatars());

        // High difficulty omits the team and sends the round at field 1.
        var highDiff = StygianRoundRequest.parse(new byte[] {0x18, 1, 0x08, 2});
        assertEquals(2, highDiff.round());
        assertFalse(highDiff.hasTeam());
        assertTrue(highDiff.avatars().isEmpty());

        assertThrows(IOException.class, () -> StygianRoundRequest.parse(roundRequest(0, false, 1)));
        assertThrows(IOException.class, () -> StygianRoundRequest.parse(roundRequest(4, false, 1)));
        assertThrows(
                IOException.class, () -> StygianRoundRequest.parse(roundRequest(1, false, 1, 1)));
        assertThrows(IOException.class, () -> StygianRoundRequest.parse(roundRequest(1, true, 1)));
        assertThrows(
                IOException.class,
                () -> StygianRoundRequest.parse(roundRequest(1, false, 1, 2, 3, 4, 5)));
    }

    @Test
    void teamListParsesEnterAndSetTeamPayloads() throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = CodedOutputStream.newInstance(bytes);
        out.writeUInt32(6, 5); // difficulty
        out.writeByteArray(11, encodeTeam(false, 10000071, 10000089));
        out.writeByteArray(11, encodeTeam(false, 10000046));
        out.writeByteArray(11, encodeTeam(false));
        out.flush();

        var enter = LeyLineChallengeEnterReq.parseFrom(bytes.toByteArray());
        assertEquals(5, enter.getDifficulty());
        var teams = StygianProtocol.parseTeamList(enter.getTeamListList());
        assertEquals(3, teams.size());
        assertEquals(List.of(10000071, 10000089), teams.get(0));
        assertEquals(List.of(10000046), teams.get(1));
        assertEquals(List.of(), teams.get(2));

        bytes.reset();
        out.writeUInt32(9, 3);
        out.writeByteArray(10, encodeTeam(false, 10000071));
        out.flush();
        var set = LeyLineChallengeSetTeamReq.parseFrom(bytes.toByteArray());
        assertEquals(3, set.getDifficulty());
        assertEquals(List.of(List.of(10000071)), StygianProtocol.parseTeamList(set.getTeamListList()));
        assertThrows(
                IOException.class,
                () -> StygianProtocol.parseTeamList(java.util.Collections.nCopies(4, set.getTeamList(0))));
    }

    @Test
    void matchResponsesUse73WireTags() throws IOException {
        assertEquals(Map.of(9, 1, 12, 20003, 15, 1101),
                fields(StygianProtocol.startMatch(1, 20003, 1101).getData()));
        assertEquals(Map.of(2, 1, 3, 1563, 7, 1),
                fields(StygianProtocol.confirmMatch(1, true, false, 1563).getData()));
        assertEquals(Map.of(5, 1, 9, 1, 15, 1563),
                fields(StygianProtocol.confirmMatch(1, true, true, 1563).getData()));
        assertEquals(Map.of(7, 1, 11, 123, 15, 1),
                fields(StygianProtocol.matchStop(123, 1).getData()));
        assertEquals(Map.of(3, 14276), fields(StygianProtocol.enterRsp(14276).getData()));
        assertEquals(Map.of(7, 14276), fields(StygianProtocol.setTeamRsp(14276).getData()));
        assertEquals(Map.of(3, 14276), fields(StygianProtocol.setRoundTeamRsp(14276).getData()));
        assertEquals(Map.of(1, 14276), fields(StygianProtocol.startRsp(14276).getData()));
        assertEquals(Map.of(13, 14276), fields(StygianProtocol.retryRsp(14276).getData()));
        assertEquals(Map.of(2, 14276), fields(StygianProtocol.terminateRsp(14276).getData()));
        assertEquals(Map.of(11, 14276), fields(StygianProtocol.getDataRsp(14276, null).getData()));
    }

    @Test
    void stageAndSettlePacketsUse73WireTags() throws IOException {
        var records =
                List.of(
                        new StygianNativeState.RoundRecord(25, true, 1, 123, List.of(10000007)),
                        new StygianNativeState.RoundRecord(0, false, 2, 123, List.of(10000021)));
        var galleryInfo = StygianGalleryPackets.info(83302, 123, 1, 2, 5, 185);
        var stage =
                StygianNativeState.packet(
                        "tx-1", 123, 5, 2, true, 42L, galleryInfo, List.of(), records);
        assertEquals(3815, stage.getOpcode());

        var in = CodedInputStream.newInstance(stage.getData());
        int stageVal = 0, difficulty = 0, owner = 0, round = 0;
        var encodedRecords = new ArrayList<byte[]>();
        for (int tag; (tag = in.readTag()) != 0; ) {
            switch (tag >>> 3) {
                case 10 -> stageVal = in.readUInt32();
                case 9 -> encodedRecords.add(in.readByteArray());
                case 1 -> difficulty = in.readUInt32();
                case 7 -> owner = in.readUInt32();
                case 3 -> round = in.readUInt32();
                default -> in.skipField(tag);
            }
        }
        assertEquals(2, stageVal);
        assertEquals(5, difficulty);
        assertEquals(123, owner);
        assertEquals(2, round);
        assertEquals(2, encodedRecords.size());

        var first = fields(encodedRecords.get(0));
        var second = fields(encodedRecords.get(1));
        assertEquals(1, first.get(9)); // is_finished
        assertEquals(25, first.get(7)); // cost_time
        assertEquals(1, first.get(4)); // round_id
        assertEquals(2, second.get(4));

        var settle =
                StygianNativeState.settle(
                        5, 1, true, true, records.get(0), records, List.of(10000007));
        assertEquals(28080, settle.getOpcode());
        var settleFields = fields(settle.getData());
        assertEquals(Map.of(4, 1, 6, 5, 7, 1, 12, 1), settleFields);
    }

    @Test
    void galleryPacketsAndDetailInfoUse73WireTags() throws IOException {
        var init = StygianGalleryPackets.init(83302);
        assertEquals(21636, init.getOpcode());
        assertEquals(83302, fields(init.getData()).get(9));

        var start = StygianGalleryPackets.start(83302, 123, 1, 10, 190);
        assertEquals(7523, start.getOpcode());
        var sf = fields(start.getData());
        assertEquals(Map.of(1, 10, 2, 83302, 8, 123, 10, 1, 13, 190), sf);

        var stop = StygianGalleryPackets.stop(83302, 9);
        assertEquals(20875, stop.getOpcode());
        var stf = fields(stop.getData());
        assertEquals(83302, stf.get(8));
        assertEquals(9, stf.get(3));

        var notify = StygianGalleryPackets.notify(83302, 123, 1, 2, 10, 190);
        assertEquals(9735, notify.getOpcode());

        // Pin the 7.3 activity detail fields independently of their getter names.
        var detail =
                _LeyLineChallengeDetailInfo.newBuilder()
                        .setMPDLBANDCPD(LeyLineChallengeScheduleRecord.newBuilder().setScheduleId(5269013))
                        .addDifficultyInfoList(LeyLineChallengeDifficultyInfo.newBuilder().setDifficulty(3))
                        .setEndTime(1797991199L)
                        .setIsActive(true)
                        .setData(
                                LeyLineChallengeDataOuterClass.LeyLineChallengeData.newBuilder()
                                        .setIsShowRecord(true)
                                        .setActivityScheduleId(5269013))
                        .build();
        var seenTags = new ArrayList<Integer>();
        var din = CodedInputStream.newInstance(detail.toByteArray());
        for (int tag; (tag = din.readTag()) != 0; ) {
            seenTags.add(tag >>> 3);
            din.skipField(tag);
        }
        assertEquals(List.of(3, 5, 7, 14, 15), seenTags);
    }
}
