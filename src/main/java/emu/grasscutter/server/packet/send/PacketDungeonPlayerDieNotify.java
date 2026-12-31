package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.DungeonPlayerDieNotifyOuterClass.DungeonPlayerDieNotify;
import emu.grasscutter.net.proto.PlayerDieTypeOuterClass.PlayerDieType;

public class PacketDungeonPlayerDieNotify extends BasePacket {

    public PacketDungeonPlayerDieNotify(
            PlayerDieType playerDieType,
            int killerId,
            int dungeonId,
            int waitTime,
            int reviveCount,
            boolean isGadget) {
        this(playerDieType, killerId, killerId, dungeonId, waitTime, reviveCount, isGadget);
    }

    public PacketDungeonPlayerDieNotify(
            PlayerDieType playerDieType,
            int killerEntityId,
            int killerDefId,
            int dungeonId,
            int waitTime,
            int reviveCount,
            boolean isGadget) {
        super(PacketOpcodes.DungeonPlayerDieNotify);

        DungeonPlayerDieNotify.Builder proto =
                DungeonPlayerDieNotify.newBuilder()
                        .setDieType(playerDieType)
                        .setReviveCount(Math.max(0, reviveCount))
                        .setWaitTime(Math.max(0, waitTime))
                        .setDungeonId(dungeonId)
                        .setMurdererEntityId(killerEntityId);

        if (isGadget) proto.setGadgetId(killerDefId);
        else proto.setMonsterId(killerDefId);

        this.setData(proto.build());
    }
}
