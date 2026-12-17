package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.proto.AvatarPromotionLevelRspOuterClass.AvatarPromotionLevelRsp;

public class PacketAvatarExtraLevelUpgradeRsp extends BasePacket {
    public PacketAvatarExtraLevelUpgradeRsp(long avatarGuid, int oldLevel, int curLevel) {
        this(avatarGuid, oldLevel, curLevel, 0);
    }

    public PacketAvatarExtraLevelUpgradeRsp(
            long avatarGuid, int oldLevel, int curLevel, int retcode) {
        super(PacketOpcodes.AvatarPromotionLevelRsp);
        this.setData(
                AvatarPromotionLevelRsp.newBuilder()
                        .setAvatarGuid(avatarGuid)
                        .setOldLevel(oldLevel)
                        .setCurLevel(curLevel)
                        .setRetcode(retcode)
                        .build());
    }
}
