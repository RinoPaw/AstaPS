package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.beyond.BeyondAvatarSystem;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.BeyondHallAuthMode._BeyondHallAuthMode;
import emu.grasscutter.net.proto.BeyondHallAccessInfoOuterClass.BeyondHallAccessInfo;
import emu.grasscutter.net.proto.CostumeInfo._CostumeInfo;
import emu.grasscutter.net.proto.BeyondAvatarPlacementInfoOuterClass.BeyondAvatarPlacementInfo;
import emu.grasscutter.net.proto.BeyondHallInfoOuterClass.BeyondHallInfo;
import emu.grasscutter.net.proto.BeyondHallSceneLayoutOuterClass.BeyondHallSceneLayout;
import emu.grasscutter.net.proto.BeyondHallDataNotifyOuterClass.BeyondHallDataNotify;
import emu.grasscutter.net.proto.BeyondHallSettingsOuterClass.BeyondHallSettings;
import emu.grasscutter.net.proto.BeyondHallPlacementOuterClass.BeyondHallPlacement;
import emu.grasscutter.net.proto.BeyondHallDescriptionOuterClass.BeyondHallDescription;
import emu.grasscutter.net.proto.PrimitiveAvatarInfo._PrimitiveAvatarInfo;

/** The actual local public hall instance, independently of its furniture archive notification. */
public final class PacketBeyondHallDataNotify extends BasePacket {
    public PacketBeyondHallDataNotify(Player player) {
        super(PacketOpcodes.BeyondHallDataNotify);
        var world = player.getWorld();
        int owner =
                world != null && world.getHost() != null
                        ? world.getHost().getUid()
                        : player.getUid();
        // A stable identity for this host world's real hall scene, without claiming a saved
        // archive.
        long guid = ((long) owner << 32) | Integer.toUnsignedLong(player.getSceneId());
        var state =
                BeyondHallPlacement
                        .newBuilder()
                        .setAccess(
                                BeyondHallAccessInfo
                                        .newBuilder()
                                        .setAuthMode(_BeyondHallAuthMode._BeyondHallAuthMode_HALL_AUTH_MODE_FREEDOM))
                        .setSettings(BeyondHallSettings.newBuilder().setName("千星奇域公共大厅"));
        var members =
                player.getScene() == null
                        ? java.util.List.of(player)
                        : player.getScene().getPlayers();
        for (var member : members) {
            if (member.getSceneId() != player.getSceneId()) continue;
            state.addPlayerUidList(member.getUid());
            var avatar =
                    member.getTeamManager() == null
                            ? null
                            : member.getTeamManager().getCurrentAvatarEntity();
            if (avatar == null) continue;
            var data =
                    BeyondAvatarPlacementInfo
                            .newBuilder()
                            .setUid(member.getUid())
                            .setPos(member.getPosition().toProto())
                            .setRot(member.getRotation().toProto());
            var outfit = BeyondAvatarSystem.outfit(avatar.getAvatar());
            if (outfit != null)
                data.setCostumeInfo(
                        _CostumeInfo.newBuilder()
                                .setAvatarId(avatar.getAvatar().getAvatarId())
                                .setCostumeSetDetail(outfit));
            else
                data.setPrimitiveAvatarInfo(
                        _PrimitiveAvatarInfo.newBuilder()
                                .setAvatarId(avatar.getAvatar().getAvatarId())
                                .setCostumeId(avatar.getAvatar().getCostume()));
            state.addAvatarList(data);
        }
        setData(
                BeyondHallDataNotify
                        .newBuilder()
                        .setHallData(
                                BeyondHallInfo
                                        .newBuilder()
                                        .setHallGuid(guid)
                                        .setOwnerUid(owner)
                                        .setDescription(
                                                BeyondHallDescription.newBuilder().setName("千星奇域公共大厅"))
                                        .setLayout(
                                                BeyondHallSceneLayout.newBuilder().setPlacement(state))));
    }
}
