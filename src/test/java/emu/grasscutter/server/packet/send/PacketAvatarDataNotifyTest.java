package emu.grasscutter.server.packet.send;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.WireFormat;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.entity.EntityAvatar;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.TeamInfo;
import emu.grasscutter.game.player.TeamManager;
import emu.grasscutter.net.proto.AvatarDataNotifyOuterClass.AvatarDataNotify;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class PacketAvatarDataNotifyTest {
    @Test
    void fieldNumbersMatchTheSevenThreeClientLayout() {
        assertEquals(9, AvatarDataNotify.OWNED_COSTUME_LIST_FIELD_NUMBER);
        assertEquals(1, AvatarDataNotify.OWNED_TRACE_EFFECT_LIST_FIELD_NUMBER);
        assertEquals(13, AvatarDataNotify.OWNED_FLYCLOAK_LIST_FIELD_NUMBER);
        assertEquals(14, AvatarDataNotify.BACKUP_AVATAR_TEAM_ORDER_LIST_FIELD_NUMBER);

        var descriptor = AvatarDataNotify.getDescriptor();
        assertEquals(9, descriptor.findFieldByName("owned_costume_list").getNumber());
        assertEquals(1, descriptor.findFieldByName("owned_trace_effect_list").getNumber());
        assertEquals(13, descriptor.findFieldByName("owned_flycloak_list").getNumber());
        assertEquals(
                14, descriptor.findFieldByName("backup_avatar_team_order_list").getNumber());
    }

    @Test
    void packetEncodesCostumesTraceEffectsFlycloaksAndBackupTeamOrderOnClientFields()
            throws Exception {
        var player = new TestPlayer();
        player.getTeamManager().getActiveTeam().add(new EntityAvatar(new Avatar()));
        player.getCostumeList().add(200901);
        player.getTraceEffectList().addAll(Set.of(215001, 215002));
        player.getFlyCloakList().add(140001);
        player.getTeamManager().getTeams().put(5, new TeamInfo());

        var packet = new PacketAvatarDataNotify(player);
        assertEquals(3249, packet.getOpcode());
        var data = packet.getData();

        var decoded = AvatarDataNotify.parseFrom(data);
        assertEquals(Set.of(200901), Set.copyOf(decoded.getOwnedCostumeListList()));
        assertEquals(Set.of(215001, 215002), Set.copyOf(decoded.getOwnedTraceEffectListList()));
        assertEquals(List.of(140001), decoded.getOwnedFlycloakListList());
        assertEquals(List.of(5), decoded.getBackupAvatarTeamOrderListList());
        assertEquals(
                player.getTeamManager().getCurrentTeamId(), decoded.getCurAvatarTeamId());

        var wireFields = readRepeatedUInt32Fields(data);
        assertEquals(
                List.of(200901), wireFields.get(AvatarDataNotify.OWNED_COSTUME_LIST_FIELD_NUMBER));
        assertEquals(
                Set.of(215001, 215002),
                Set.copyOf(
                        wireFields.get(AvatarDataNotify.OWNED_TRACE_EFFECT_LIST_FIELD_NUMBER)));
        assertEquals(
                List.of(140001),
                wireFields.get(AvatarDataNotify.OWNED_FLYCLOAK_LIST_FIELD_NUMBER));
        assertEquals(
                List.of(5),
                wireFields.get(AvatarDataNotify.BACKUP_AVATAR_TEAM_ORDER_LIST_FIELD_NUMBER));
    }

    private static Map<Integer, List<Integer>> readRepeatedUInt32Fields(byte[] payload)
            throws IOException {
        var fields = new HashMap<Integer, List<Integer>>();
        var input = CodedInputStream.newInstance(payload);
        while (true) {
            int tag = input.readTag();
            if (tag == 0) {
                break;
            }
            int fieldNumber = WireFormat.getTagFieldNumber(tag);
            int wireType = WireFormat.getTagWireType(tag);
            boolean tracked =
                    fieldNumber == AvatarDataNotify.OWNED_TRACE_EFFECT_LIST_FIELD_NUMBER
                            || fieldNumber == AvatarDataNotify.OWNED_COSTUME_LIST_FIELD_NUMBER
                            || fieldNumber == AvatarDataNotify.OWNED_FLYCLOAK_LIST_FIELD_NUMBER
                            || fieldNumber
                                    == AvatarDataNotify.BACKUP_AVATAR_TEAM_ORDER_LIST_FIELD_NUMBER;
            if (!tracked) {
                input.skipField(tag);
                continue;
            }
            var values = fields.computeIfAbsent(fieldNumber, ignored -> new ArrayList<>());
            if (wireType == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                var packed = CodedInputStream.newInstance(input.readByteArray());
                while (!packed.isAtEnd()) {
                    values.add(packed.readUInt32());
                }
            } else {
                assertEquals(WireFormat.WIRETYPE_VARINT, wireType);
                values.add(input.readUInt32());
            }
        }
        return fields;
    }

    private static final class TestPlayer extends Player {
        private final TeamManager teamManager = new TeamManager(this);

        @Override
        public TeamManager getTeamManager() {
            return teamManager;
        }
    }
}
