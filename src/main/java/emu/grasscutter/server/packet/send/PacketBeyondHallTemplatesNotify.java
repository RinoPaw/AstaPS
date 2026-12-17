package emu.grasscutter.server.packet.send;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.scene.BeyondHallData;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.BeyondHallTemplateNameOuterClass.BeyondHallTemplateName;
import emu.grasscutter.net.proto.BeyondPrivateHallBriefUpdateNotifyOuterClass.BeyondPrivateHallBriefUpdateNotify;
import java.util.Comparator;

/** Resource-backed built-in themes. No personal archive is claimed to exist. */
public final class PacketBeyondHallTemplatesNotify extends BasePacket {
    public PacketBeyondHallTemplatesNotify() {
        super(PacketOpcodes.BeyondPrivateHallBriefUpdateNotify);
        var data = BeyondPrivateHallBriefUpdateNotify.newBuilder();
        GameData.getBeyondHallDataMap().values().stream()
                .filter(hall -> "BEYOND_HALL_PRIVATE".equals(hall.getHallType()))
                .filter(hall -> GameData.getSceneDataMap().containsKey(hall.getMainSceneId()))
                .sorted(Comparator.comparingInt(BeyondHallData::getId))
                .forEach(hall ->
                        data.addSlotList(BeyondHallTemplateName.newBuilder().setSlotId(hall.getId())));
        setData(data);
    }
}
