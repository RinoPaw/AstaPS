package emu.grasscutter.server.packet.send;

import emu.grasscutter.data.excels.scene.BeyondHallData;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.BeyondHallSlotOuterClass.BeyondHallSlot;
import emu.grasscutter.net.proto.BeyondHallSceneInfoNotifyOuterClass.BeyondHallSceneInfoNotify;
import emu.grasscutter.net.proto.BeyondHallSlotInfoOuterClass.BeyondHallSlotInfo;

/** The actual local hall scene/theme; archive contents and custom template indices stay absent. */
public final class PacketBeyondHallSceneInfoNotify extends BasePacket {
    public PacketBeyondHallSceneInfoNotify(BeyondHallData hall) {
        super(PacketOpcodes.BeyondHallSceneInfoNotify);
        setData(
                BeyondHallSceneInfoNotify
                        .newBuilder()
                        .setSceneId(hall.getMainSceneId())
                        .setSlot(
                                BeyondHallSlot
                                        .newBuilder()
                                        .setBasicInfo(
                                                BeyondHallSlotInfo
                                                        .newBuilder()
                                                        .setSlotId(hall.getId()))));
    }
}
