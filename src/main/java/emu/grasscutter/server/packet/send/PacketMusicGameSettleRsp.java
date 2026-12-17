package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.*;

public class PacketMusicGameSettleRsp extends BasePacket {

    public PacketMusicGameSettleRsp(int beatmapId, long musicShareId, boolean isNewRecord) {
        super(PacketOpcodes._MusicGameBookSettleRsp);

        var proto = MusicGameBookSettleRsp._MusicGameBookSettleRsp.newBuilder();

        proto.setBeatmapId(beatmapId).setUgcGuid(musicShareId).setIsNewRecord(isNewRecord);

        this.setData(proto);
    }

    public PacketMusicGameSettleRsp(
            RetcodeOuterClass.Retcode errorCode,
            MusicGameBookSettleReq._MusicGameBookSettleReq req) {
        super(PacketOpcodes._MusicGameBookSettleRsp);

        var proto =
                MusicGameBookSettleRsp._MusicGameBookSettleRsp.newBuilder()
                        .setRetcode(errorCode.getNumber())
                        .setBeatmapId(req.getBeatmapId())
                        .setUgcGuid(req.getUgcGuid());

        this.setData(proto);
    }
}
