package emu.grasscutter.game.activity.leylinechallenge;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.GalleryInitNotifyOuterClass.GalleryInitNotify;
import emu.grasscutter.net.proto.GalleryStageTypeOuterClass.GalleryStageType;
import emu.grasscutter.net.proto.GalleryStartNotifyOuterClass.GalleryStartNotify;
import emu.grasscutter.net.proto.GalleryStopNotifyOuterClass.GalleryStopNotify;
import emu.grasscutter.net.proto.GetAllSceneGalleryInfoRspOuterClass.GetAllSceneGalleryInfoRsp;
import emu.grasscutter.net.proto.SceneGalleryInfoOuterClass.SceneGalleryInfo;
import emu.grasscutter.net.proto.SceneGalleryInfoNotifyOuterClass.SceneGalleryInfoNotify;

public final class StygianGalleryPackets {
    public static final int STAGE_PRESTART = GalleryStageType.GalleryStageType_GALLERY_PRESTART_VALUE;
    public static final int STAGE_START = GalleryStageType.GalleryStageType_GALLERY_START_VALUE;

    private StygianGalleryPackets() {}

    public static int gallery(int sceneId, boolean battle) {
        int arenaOffset = Math.max(0, Math.min(2, sceneId - 30002));
        return 83301 + arenaOffset * 2 + (battle ? 1 : 0);
    }

    public static SceneGalleryInfo info(
            int gallery, int owner, int players, int stage, int startTime, int endTime) {
        return SceneGalleryInfo.newBuilder()
                .setGalleryId(gallery)
                .setStageValue(stage)
                .setEndTime(endTime)
                .setOwnerUid(owner)
                .setPlayerCount(players)
                .setStartTime(startTime)
                .build();
    }

    public static BasePacket init(int gallery) {
        return StygianProtocol.packet(
                PacketOpcodes.GalleryInitNotify, GalleryInitNotify.newBuilder().setGalleryId(gallery));
    }

    public static BasePacket start(
            int gallery, int owner, int players, int startTime, int endTime) {
        return StygianProtocol.packet(
                PacketOpcodes.GalleryStartNotify,
                GalleryStartNotify.newBuilder()
                        .setOwnerUid(owner)
                        .setGalleryId(gallery)
                        .setEndTime(endTime)
                        .setStartTime(startTime)
                        .setPlayerCount(players));
    }

    public static BasePacket stop(int gallery, int reason) {
        return StygianProtocol.packet(
                PacketOpcodes.GalleryStopNotify,
                GalleryStopNotify.newBuilder().setGalleryId(gallery).setStopReasonValue(reason));
    }

    public static BasePacket notify(
            int gallery, int owner, int players, int stage, int startTime, int endTime) {
        return StygianProtocol.packet(
                PacketOpcodes.SceneGalleryInfoNotify,
                SceneGalleryInfoNotify.newBuilder()
                        .setGalleryInfo(info(gallery, owner, players, stage, startTime, endTime)));
    }

    public static BasePacket list(SceneGalleryInfo info) {
        var reply = GetAllSceneGalleryInfoRsp.newBuilder();
        if (info != null) reply.addGalleryInfoList(info);
        return StygianProtocol.packet(PacketOpcodes.GetAllSceneGalleryInfoRsp, reply);
    }
}
