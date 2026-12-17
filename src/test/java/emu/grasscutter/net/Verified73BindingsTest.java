package emu.grasscutter.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.protobuf.CodedInputStream;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.ActivityTakeWatcherRewardReqOuterClass.ActivityTakeWatcherRewardReq;
import emu.grasscutter.net.proto.AvatarPromoteReqOuterClass.AvatarPromoteReq;
import emu.grasscutter.net.proto.AvatarPromoteReqParser;
import emu.grasscutter.net.proto.CancelCoopTaskReqOuterClass.CancelCoopTaskReq;
import emu.grasscutter.net.proto.DelBackupAvatarTeamReqOuterClass.DelBackupAvatarTeamReq;
import emu.grasscutter.net.proto.DelMailReqOuterClass.DelMailReq;
import emu.grasscutter.net.proto.GetGachaInfoRspOuterClass.GetGachaInfoRsp;
import emu.grasscutter.net.proto.GetMailItemReqOuterClass.GetMailItemReq;
import emu.grasscutter.net.proto.GetPushTipsRewardReqOuterClass.GetPushTipsRewardReq;
import emu.grasscutter.net.proto.GetPushTipsRewardRspOuterClass.GetPushTipsRewardRsp;
import emu.grasscutter.net.proto.HomeChangeBgmReqOuterClass.HomeChangeBgmReq;
import emu.grasscutter.net.proto.HomeChangeBgmRspOuterClass.HomeChangeBgmRsp;
import emu.grasscutter.net.proto.HomeChangeEditModeReqOuterClass.HomeChangeEditModeReq;
import emu.grasscutter.net.proto.HomeChangeModuleReqOuterClass.HomeChangeModuleReq;
import emu.grasscutter.net.proto.HomeChooseModuleReqOuterClass.HomeChooseModuleReq;
import emu.grasscutter.net.proto.HomeResourceOuterClass.HomeResource;
import emu.grasscutter.net.proto.ReadMailNotifyOuterClass.ReadMailNotify;
import emu.grasscutter.net.proto.ReceivedTrialAvatarActivityRewardReqOuterClass.ReceivedTrialAvatarActivityRewardReq;
import emu.grasscutter.net.proto.SetNameCardReqOuterClass.SetNameCardReq;
import emu.grasscutter.net.proto.SetPlayerSignatureReqOuterClass.SetPlayerSignatureReq;
import emu.grasscutter.net.proto.TakeFurnitureMakeRspOuterClass.TakeFurnitureMakeRsp;
import emu.grasscutter.net.proto.TowerBuffSelectReqOuterClass.TowerBuffSelectReq;
import emu.grasscutter.net.proto.TowerBuffSelectRspOuterClass.TowerBuffSelectRsp;
import emu.grasscutter.net.proto.UnlockPersonalLineReqOuterClass.UnlockPersonalLineReq;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class Verified73BindingsTest {
    @Test
    void cancellingAHangoutUsesItsOwnResponseOpcodeAndFields() throws Exception {
        var packet = new emu.grasscutter.server.packet.send.PacketCancelCoopTaskRsp(123, 1);
        assertEquals(3489, packet.getOpcode());
        assertArrayEquals(HexFormat.of().parseHex("087b3001"), packet.getData());
    }

    @Test
    void worldAreaSnapshotUsesTheNativePackedField() throws Exception {
        var wire = HexFormat.of().parseHex("c22e0301027b");
        var message =
                emu.grasscutter.net.proto.PlayerWorldSceneInfoListNotifyOuterClass
                        .PlayerWorldSceneInfoListNotify.parseFrom(wire);
        assertEquals(java.util.List.of(1, 2, 123), message.getUnlockedAreaIdListList());
        assertArrayEquals(wire, message.toByteArray());
        assertTrue(message.getUnknownFields().asMap().isEmpty());
    }

    @Test
    void ascensionUsesTheNativeRequestGuid() throws Exception {
        // 7.3 carries the 64-bit GUID at field 5.
        var bytes = HexFormat.of().parseHex("288180808010");
        assertEquals(29314, PacketOpcodes.AvatarPromoteReq);
        assertEquals(0x100000001L, AvatarPromoteReq.parseFrom(bytes).getGuid());
        assertEquals(0x100000001L, AvatarPromoteReqParser.parseGuid(bytes));
        assertArrayEquals(
                bytes, AvatarPromoteReq.newBuilder().setGuid(0x100000001L).build().toByteArray());
        assertEquals(0, AvatarPromoteReqParser.parseGuid(new byte[] {0x28, (byte) 0x80}));
    }

    @Test
    void homeResourceKeepsStoredValueSeparateFromCapacity() throws Exception {
        var nativeData = HexFormat.of().parseHex("38e807587b");
        var resource = HomeResource.parseFrom(nativeData);
        assertEquals(123, resource.getStoreValue());
        assertEquals(1000, resource.getStoreLimit());

        var output = HomeResource.newBuilder().setStoreValue(123).setStoreLimit(1000).build();
        var input = CodedInputStream.newInstance(output.toByteArray());
        var fields = new HashMap<Integer, Integer>();
        while (!input.isAtEnd()) {
            int tag = input.readTag();
            fields.put(tag >>> 3, input.readUInt32());
        }
        assertEquals(Map.of(11, 123, 7, 1000), fields);
    }

    @Test
    void gachaFlagsAreReadFromTheCurrentClientSlots() throws Exception {
        var bytes = HexFormat.of().parseHex("28013801");
        var response = GetGachaInfoRsp.parseFrom(bytes);
        assertTrue(response.getCFBBFNGADFC());
        assertTrue(response.getEFKFJHLMKLG());
        assertArrayEquals(bytes, response.toByteArray());
    }

    @Test
    void furnitureOutputDoesNotBecomeReturnedMaterials() throws Exception {
        var bytes = HexFormat.of().parseHex("120508ca011001520508cb011002");
        var response = TakeFurnitureMakeRsp.parseFrom(bytes);
        assertEquals(1, response.getOutputItemListCount());
        assertEquals(202, response.getOutputItemList(0).getItemId());
        assertEquals(1, response.getOutputItemList(0).getCount());
        assertEquals(1, response.getReturnItemListCount());
        assertEquals(203, response.getReturnItemList(0).getItemId());
        assertEquals(2, response.getReturnItemList(0).getCount());
        assertArrayEquals(bytes, response.toByteArray());
    }

    @Test
    void profileRequestsUseTheNativeCardAndSignatureFields() throws Exception {
        assertEquals(23687, PacketOpcodes.SetNameCardReq);
        var card = SetNameCardReq.parseFrom(HexFormat.of().parseHex("28ffffffff0f"));
        assertEquals(0xffffffffL, Integer.toUnsignedLong(card.getNameCardId()));

        assertEquals(20939, PacketOpcodes.SetPlayerSignatureReq);
        var bytes = HexFormat.of().parseHex("3206e7adbee5908d");
        var signature = SetPlayerSignatureReq.parseFrom(bytes);
        assertEquals("签名", signature.getSignature());
        assertArrayEquals(bytes, signature.toByteArray());
    }

    @Test
    void homeMusicRequestAndReplyUseTheCurrentClientBindings() throws Exception {
        assertEquals(21916, PacketOpcodes.HomeChangeBgmReq);
        assertEquals(3069, PacketOpcodes.HomeChangeBgmRsp);
        var request = HomeChangeBgmReq.parseFrom(HexFormat.of().parseHex("60e907"));
        assertEquals(1001, request.getBgmId());

        var bytes = HexFormat.of().parseHex("388401");
        assertEquals(132, HomeChangeBgmRsp.parseFrom(bytes).getRetcode());
        assertArrayEquals(
                bytes, HomeChangeBgmRsp.newBuilder().setRetcode(132).build().toByteArray());
    }

    @Test
    void teamDeletionUsesTheCurrentIdField() throws Exception {
        assertEquals(994, PacketOpcodes.DelBackupAvatarTeamReq);
        var request = DelBackupAvatarTeamReq.parseFrom(HexFormat.of().parseHex("207b3809"));
        assertEquals(9, request.getBackupAvatarTeamId());
        assertEquals(3242, PacketOpcodes.GetAllUnlockNameCardReq);
    }

    @Test
    void mailOperationsUseTheirOwnIdLists() throws Exception {
        assertEquals(23728, PacketOpcodes.GetMailItemReq);
        var claimBytes = HexFormat.of().parseHex("3a0601ffffffff0f");
        var claim = GetMailItemReq.parseFrom(claimBytes);
        assertEquals(1, claim.getMailIdList(0));
        assertEquals(0xffffffffL, Integer.toUnsignedLong(claim.getMailIdList(1)));
        assertArrayEquals(claimBytes, claim.toByteArray());

        assertEquals(1314, PacketOpcodes.DelMailReq);
        var deletion = DelMailReq.parseFrom(HexFormat.of().parseHex("6a03010207"));
        assertEquals(java.util.List.of(1, 2, 7), deletion.getMailIdListList());

        assertEquals(8844, PacketOpcodes.ReadMailNotify);
        var read = ReadMailNotify.parseFrom(HexFormat.of().parseHex("5202092a"));
        assertEquals(java.util.List.of(9, 42), read.getMailIdListList());
    }

    @Test
    void emptyRequestsHaveDistinctCurrentBindings() {
        assertEquals(3943, PacketOpcodes.GetProfilePictureDataReq);
        assertEquals(28417, PacketOpcodes.GetPlayerAskFriendListReq);
        assertEquals(2562, PacketOpcodes.GetPlayerFriendListReq);
        assertEquals(7431, PacketOpcodes.GetOnlinePlayerListReq);
        assertEquals(9730, PacketOpcodes.GetCityReputationMapInfoReq);
        assertEquals(9526, PacketOpcodes.GetMapMarkTipsReq);
        assertEquals(26567, PacketOpcodes.BackMyWorldReq);
        assertEquals(24943, PacketOpcodes.BuyResinReq);

        var tips = new emu.grasscutter.server.packet.send.PacketGetMapMarkTipsRsp();
        assertEquals(24735, tips.getOpcode());
        assertArrayEquals(new byte[0], tips.getData());
    }

    @Test
    void cooperativeTaskCancellationUsesTheCurrentChapterField() throws Exception {
        assertEquals(5210, PacketOpcodes.CancelCoopTaskReq);
        var bytes = HexFormat.of().parseHex("30a09c01");
        assertEquals(20000, CancelCoopTaskReq.parseFrom(bytes).getChapterId());
        assertArrayEquals(
                bytes, CancelCoopTaskReq.newBuilder().setChapterId(20000).build().toByteArray());
    }

    @Test
    void trialRewardUsesTheCurrentTrialIndexField() throws Exception {
        assertEquals(20887, PacketOpcodes.ReceivedTrialAvatarActivityRewardReq);
        var request =
                ReceivedTrialAvatarActivityRewardReq.parseFrom(
                        HexFormat.of().parseHex("0807689f01"));
        assertEquals(159, request.getTrialAvatarIndexId());
        assertArrayEquals(
                HexFormat.of().parseHex("689f01"),
                ReceivedTrialAvatarActivityRewardReq.newBuilder()
                        .setTrialAvatarIndexId(159)
                        .build()
                        .toByteArray());
    }

    @Test
    void homeRealmSwitchUsesTheCurrentTargetField() throws Exception {
        assertEquals(24314, PacketOpcodes.HomeChangeModuleReq);
        var request = HomeChangeModuleReq.parseFrom(HexFormat.of().parseHex("70070804"));
        assertEquals(4, request.getTargetModuleId());
        assertArrayEquals(
                HexFormat.of().parseHex("0804"),
                HomeChangeModuleReq.newBuilder().setTargetModuleId(4).build().toByteArray());
    }

    @Test
    void activityWatcherClaimKeepsBothIdsInTheirCurrentFields() throws Exception {
        assertEquals(8458, PacketOpcodes.ActivityTakeWatcherRewardReq);
        var bytes = HexFormat.of().parseHex("10e907188a27");
        var request = ActivityTakeWatcherRewardReq.parseFrom(bytes);
        assertEquals(5002, request.getActivityId());
        assertEquals(1001, request.getWatcherId());
        assertArrayEquals(
                bytes,
                ActivityTakeWatcherRewardReq.newBuilder()
                        .setActivityId(5002)
                        .setWatcherId(1001)
                        .build()
                        .toByteArray());
    }

    @Test
    void storyUnlockAndHomeEditModeUseTheirCurrentRequests() throws Exception {
        assertEquals(4767, PacketOpcodes.UnlockPersonalLineReq);
        var story = UnlockPersonalLineReq.parseFrom(HexFormat.of().parseHex("28a09c01"));
        assertEquals(20000, story.getPersonalLineId());

        assertEquals(26645, PacketOpcodes.HomeChangeEditModeReq);
        var bytes = HexFormat.of().parseHex("5801");
        assertTrue(HomeChangeEditModeReq.parseFrom(bytes).getIsEnterEditMode());
        assertArrayEquals(
                bytes,
                HomeChangeEditModeReq.newBuilder().setIsEnterEditMode(true).build().toByteArray());
    }

    @Test
    void towerBuffSelectionAndFirstRealmChoiceUseCurrentFields() throws Exception {
        assertEquals(9346, PacketOpcodes.TowerBuffSelectReq);
        var selection = TowerBuffSelectReq.parseFrom(HexFormat.of().parseHex("60e90770d20f"));
        assertEquals(2002, selection.getTowerBuffId());

        assertEquals(28256, PacketOpcodes.TowerBuffSelectRsp);
        var reply = TowerBuffSelectRsp.parseFrom(HexFormat.of().parseHex("20d20918d20f"));
        assertEquals(2002, reply.getTowerBuffId());
        assertEquals(0, reply.getRetcode());

        assertEquals(3170, PacketOpcodes.HomeChooseModuleReq);
        var choice = HomeChooseModuleReq.parseFrom(HexFormat.of().parseHex("68074804"));
        assertEquals(4, choice.getModuleId());
    }

    @Test
    void pushTipRewardsReplyWithTheCurrentIdListAndRetcode() throws Exception {
        assertEquals(1112, PacketOpcodes.GetPushTipsRewardReq);
        var request = GetPushTipsRewardReq.parseFrom(HexFormat.of().parseHex("0a070129ffffffff0f"));
        assertEquals(java.util.List.of(1, 41, -1), request.getPushTipsIdListList());

        var packet =
                new emu.grasscutter.server.packet.send.PacketGetPushTipsRewardRsp(
                        132, request.getPushTipsIdListList());
        assertEquals(8566, packet.getOpcode());
        assertArrayEquals(HexFormat.of().parseHex("3084015a070129ffffffff0f"), packet.getData());
        var reply = GetPushTipsRewardRsp.parseFrom(packet.getData());
        assertEquals(request.getPushTipsIdListList(), reply.getPushTipsIdListList());
        assertEquals(132, reply.getRetcode());
    }

    @Test
    void multiplayerRequestsAndHostRoutingUseCurrentFields() throws Exception {
        assertEquals(25091, PacketOpcodes.PlayerApplyEnterMpReq);
        var request =
                emu.grasscutter.net.proto.PlayerApplyEnterMpReqOuterClass.PlayerApplyEnterMpReq
                        .parseFrom(HexFormat.of().parseHex("607b"));
        assertEquals(123, request.getTargetUid());
        var notification =
                emu.grasscutter.net.proto.PlayerApplyEnterMpNotifyOuterClass
                        .PlayerApplyEnterMpNotify.parseFrom(HexFormat.of().parseHex("20073009"));
        assertEquals(7, notification.getSrcThreadIndex());
        assertEquals(9, notification.getSrcAppId());
        assertEquals(5276, PacketOpcodes.PlayerApplyEnterHomeNotify);
        var home =
                emu.grasscutter.net.proto.PlayerApplyEnterHomeNotifyOuterClass
                        .PlayerApplyEnterHomeNotify.parseFrom(
                        HexFormat.of().parseHex("5202087b6009"));
        assertEquals(9, home.getSrcAppId());
        assertEquals(123, home.getSrcPlayerInfo().getUid());
        assertEquals(25426, PacketOpcodes.SceneKickPlayerReq);
    }

    @Test
    void towerAndHomeCompletionRepliesHaveCurrentRoutes() throws Exception {
        assertEquals(7025, PacketOpcodes.TowerTeamSelectRsp);
        assertEquals(26723, PacketOpcodes.TowerSurrenderRsp);
        assertEquals(
                132,
                emu.grasscutter.net.proto.TowerTeamSelectRspOuterClass.TowerTeamSelectRsp.parseFrom(
                                HexFormat.of().parseHex("708401"))
                        .getRetcode());
        assertEquals(
                132,
                emu.grasscutter.net.proto.TowerSurrenderRspOuterClass.TowerSurrenderRsp.parseFrom(
                                HexFormat.of().parseHex("708401"))
                        .getRetcode());
        assertEquals(5785, PacketOpcodes.HomeEnterEditModeFinishReq);
        var packet = new emu.grasscutter.server.packet.send.PacketHomeEnterEditModeFinishRsp();
        assertEquals(9922, packet.getOpcode());
        assertEquals(26022, PacketOpcodes.DelTeamEntityNotify);
        var removed =
                emu.grasscutter.net.proto.DelTeamEntityNotifyOuterClass.DelTeamEntityNotify
                        .parseFrom(HexFormat.of().parseHex("48035a020708"));
        assertEquals(java.util.List.of(7, 8), removed.getDelEntityIdListList());
        assertEquals(3, removed.getSceneId());
    }
}
