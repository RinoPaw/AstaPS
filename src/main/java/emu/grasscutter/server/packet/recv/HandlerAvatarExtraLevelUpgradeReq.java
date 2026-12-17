package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.avatar.AvatarExtraLevelHelper;
import emu.grasscutter.game.avatar.AvatarGuidCodec;
import emu.grasscutter.net.packet.Opcodes;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.AvatarPromotionLevelReqOuterClass.AvatarPromotionLevelReq;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketAvatarExtraLevelUpgradeRsp;

@Opcodes(PacketOpcodes.AvatarPromotionLevelReq)
public class HandlerAvatarExtraLevelUpgradeReq extends PacketHandler {
    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var request = AvatarPromotionLevelReq.parseFrom(payload);
        var player = session.getPlayer();
        long guid = AvatarGuidCodec.resolve(player, request.getAvatarGuid());
        var avatar = player.getAvatars().getAvatarByGuid(guid);
        if (!AvatarExtraLevelHelper.tryUpgrade(player, avatar, PacketOpcodes.AvatarPromotionLevelReq)) {
            int level = avatar == null ? 0 : avatar.getLevel();
            session.send(new PacketAvatarExtraLevelUpgradeRsp(
                    guid, level, level, Retcode.RET_FAIL.getNumber()));
        }
    }
}
