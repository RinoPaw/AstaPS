package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.BeyondProfilePictureTable;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.ProfilePictureUnlockNotifyOuterClass.ProfilePictureUnlockNotify;

public final class PacketProfilePictureUnlockNotify extends BasePacket {
    public PacketProfilePictureUnlockNotify(Player player) {
        super(PacketOpcodes.ProfilePictureUnlockNotify);
        setData(ProfilePictureUnlockNotify.newBuilder()
                .addAllSpecialProfilePictureList(BeyondProfilePictureTable.all().stream()
                        .map(entry -> entry.id).toList())
                .addAllUnlockedProfileFrameList(BeyondProfilePictureTable.allFrameIds()));
    }
}
