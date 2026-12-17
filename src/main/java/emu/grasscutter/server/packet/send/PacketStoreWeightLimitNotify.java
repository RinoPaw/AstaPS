package emu.grasscutter.server.packet.send;

import static emu.grasscutter.config.Configuration.INVENTORY_LIMITS;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.StoreTypeOuterClass.StoreType;
import emu.grasscutter.net.proto.StoreWeightLimitNotifyOuterClass.StoreWeightLimitNotify;

public class PacketStoreWeightLimitNotify extends BasePacket {

    public PacketStoreWeightLimitNotify() {
        super(PacketOpcodes.StoreWeightLimitNotify);

        int all = Math.max(1, INVENTORY_LIMITS.all);

        StoreWeightLimitNotify p =
                StoreWeightLimitNotify.newBuilder()
                        .setStoreType(StoreType.StoreType_STORE_PACK)
                        .setWeightLimit(all)
                        .setWeaponCountLimit(limit(INVENTORY_LIMITS.weapons, all))
                        .setMaterialCountLimit(limit(INVENTORY_LIMITS.materials, all))
                        .setFurnitureCountLimit(limit(INVENTORY_LIMITS.furniture, all))
                        .setItemCountLimit(all)
                        .setReliquaryCountLimit(limit(INVENTORY_LIMITS.relics, all))
                        .setBeyondHallFacilityCountLimit(all)
                        .build();

        this.setData(p);
    }

    private static int limit(int tab, int total) {
        return tab > 0 ? Math.min(tab, total) : total;
    }
}
