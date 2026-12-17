package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.avatar.AvatarExtraLevelHelper;
import emu.grasscutter.game.avatar.AvatarGuidCodec;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.AvatarPromoteReqParser;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.AvatarPromoteReq)
public class HandlerAvatarPromoteReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var player = session.getPlayer();
        long guid = AvatarGuidCodec.resolve(player, AvatarPromoteReqParser.parseGuid(payload));
        if (guid <= 0) {
            return;
        }
        var avatar = player.getAvatars().getAvatarByGuid(guid);
        if (!AvatarExtraLevelHelper.tryUpgrade(player, avatar, PacketOpcodes.AvatarPromoteReq)) {
            session.getServer().getInventorySystem().promoteAvatar(player, guid);
        }
    }
}
