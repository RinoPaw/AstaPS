package emu.grasscutter.game.avatar;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.data.excels.avatar.AvatarPromoteData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.AvatarInfoOuterClass;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.packet.send.PacketAvatarDataNotify;
import emu.grasscutter.server.packet.send.PacketAvatarExtraLevelUpgradeRsp;
import emu.grasscutter.server.packet.send.PacketAvatarPromoteRsp;
import emu.grasscutter.server.packet.send.PacketAvatarPropNotify;
import emu.grasscutter.server.packet.send.PacketAvatarUpgradeRsp;
import emu.grasscutter.utils.FileUtils;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2FloatArrayMap;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AvatarExtraLevelHelper {
    private static final int MAX_PROMOTE_LEVEL = 6;
    private static List<AvatarExtraLevelConfig> configs = Collections.emptyList();
    private static boolean configsLoaded;

    private AvatarExtraLevelHelper() {}

    public static void ensureConfigsLoaded() {
        if (configsLoaded) {
            return;
        }
        configsLoaded = true;
        Path path =
                FileUtils.getResourcePath(
                        (String) "ExcelBinOutput/AvatarExtraLevelExcelConfigData.json");
        if (!Files.isRegularFile(path, new LinkOption[0])) {
            Grasscutter.getLogger()
                    .warn("Missing AvatarExtraLevelExcelConfigData.json at {}", (Object) path);
            configs = Collections.emptyList();
            return;
        }
        try {
            List list = JsonUtils.loadToList((Path) path, AvatarExtraLevelConfig.class);
            configs = list == null ? Collections.emptyList() : list;
            Grasscutter.getLogger()
                    .info("Loaded {} avatar extra level upgrade rows", (Object) configs.size());
        } catch (Exception exception) {
            Grasscutter.getLogger()
                    .error(
                            "Failed to load AvatarExtraLevelExcelConfigData.json",
                            (Throwable) exception);
            configs = Collections.emptyList();
        }
    }

    public static void applyAvatarInfoExtraLevel(
            AvatarInfoOuterClass.AvatarInfo.Builder builder, Avatar avatar) {
        if (builder == null || avatar == null || avatar.getPromoteLevel() < 6) {
            return;
        }
        builder.setExtraLevel(AvatarExtraLevelHelper.getExtraLevelTier(avatar));
        builder.setExtraLevelMaxLevel(AvatarExtraLevelHelper.getEffectiveMaxLevel(avatar));
    }

    public static int getEffectiveMaxLevel(Avatar avatar) {
        if (avatar == null) {
            return 90;
        }
        if (avatar.getPromoteLevel() < 6) {
            AvatarPromoteData avatarPromoteData =
                    GameData.getAvatarPromoteData(
                            (int) avatar.getAvatarData().getAvatarPromoteId(),
                            (int) avatar.getPromoteLevel());
            return avatarPromoteData == null ? 90 : avatarPromoteData.getUnlockMaxLevel();
        }
        int n = avatar.getLevel();
        if (n >= 95) {
            return 100;
        }
        if (n >= 90) {
            return 95;
        }
        AvatarPromoteData avatarPromoteData =
                GameData.getAvatarPromoteData(
                        (int) avatar.getAvatarData().getAvatarPromoteId(),
                        (int) avatar.getPromoteLevel());
        return avatarPromoteData == null ? 90 : avatarPromoteData.getUnlockMaxLevel();
    }

    public static int getExtraLevelTier(Avatar avatar) {
        if (avatar == null) {
            return 0;
        }
        if (avatar.getLevel() >= 100) {
            return 2;
        }
        return avatar.getLevel() >= 95 ? 1 : 0;
    }

    public static boolean upgradeAvatar(Player player, Avatar avatar) {
        return tryUpgrade(player, avatar, PacketOpcodes.NONE);
    }

    /** Keep the reply tied to the current request, including concurrent players. */
    public static boolean tryUpgrade(Player player, Avatar avatar, int requestOpcode) {
        if (player == null || avatar == null) {
            return false;
        }
        ensureConfigsLoaded();
        if (!isEligibleForUpgrade(avatar)) {
            return false;
        }
        var config = findUpgradeRow(avatar.getLevel());
        return config != null && upgrade(player, avatar, config, requestOpcode);
    }

    public static void resyncAfterLogin(Player player) {
        if (player == null || player.getAvatars() == null) {
            return;
        }
        AvatarExtraLevelHelper.ensureConfigsLoaded();
        player.sendPacket((BasePacket) new PacketAvatarDataNotify(player));
        Grasscutter.getLogger()
                .info(
                        "AvatarExtraLevel login resync uid={} avatars={}",
                        (Object) player.getUid(),
                        (Object) player.getAvatars().getAvatarCount());
    }

    public static String describeEligibilityPublic(Avatar avatar) {
        return AvatarExtraLevelHelper.describeEligibility(avatar);
    }

    private static boolean upgrade(
            Player player, Avatar avatar, AvatarExtraLevelConfig avatarExtraLevelConfig, int n) {
        if (avatarExtraLevelConfig.getToLevel() <= avatar.getLevel()) {
            return false;
        }
        ItemParamData[] itemParamDataArray =
                AvatarExtraLevelHelper.normalizeCosts(avatarExtraLevelConfig.getCostItems());
        if (itemParamDataArray.length == 0) {
            Grasscutter.getLogger()
                    .warn(
                            "Avatar extra level {}->{} has no valid cost items",
                            (Object) avatarExtraLevelConfig.getFromLevel(),
                            (Object) avatarExtraLevelConfig.getToLevel());
            return false;
        }
        if (!player.getInventory().payItems(itemParamDataArray)) {
            player.sendMessage(
                    player,
                    (Object) "Not enough masterless stella (104300) for extra level breakthrough.");
            if (n == PacketOpcodes.AvatarPromoteReq) {
                player.sendPacket(new PacketAvatarPromoteRsp(avatar.getGuid(), Retcode.RET_ITEM_COUNT_NOT_ENOUGH));
            } else if (n == PacketOpcodes.AvatarPromotionLevelReq) {
                player.sendPacket(new PacketAvatarExtraLevelUpgradeRsp(
                        avatar.getGuid(), avatar.getLevel(), avatar.getLevel(),
                        Retcode.RET_ITEM_COUNT_NOT_ENOUGH.getNumber()));
            }
            return true;
        }
        int n2 = avatar.getLevel();
        Int2FloatArrayMap int2FloatArrayMap =
                new Int2FloatArrayMap((Int2FloatMap) avatar.getFightProperties());
        avatar.setLevel(avatarExtraLevelConfig.getToLevel());
        avatar.setExp(0);
        avatar.recalcStats(true);
        avatar.save();
        player.sendPacket((BasePacket) new PacketAvatarPropNotify(avatar));
        player.sendPacket(
                (BasePacket) new PacketAvatarUpgradeRsp(avatar, n2, (Map) int2FloatArrayMap));
        player.sendPacket((BasePacket) new PacketAvatarDataNotify(player));
        if (n == PacketOpcodes.AvatarPromoteReq) {
            player.sendPacket((BasePacket) new PacketAvatarPromoteRsp(avatar));
        } else if (n == PacketOpcodes.AvatarPromotionLevelReq) {
            player.sendPacket(new PacketAvatarExtraLevelUpgradeRsp(avatar.getGuid(), n2, avatar.getLevel()));
        }
        player.sendMessage(
                player,
                (Object)
                        String.format(
                                Locale.US,
                                "Extra level breakthrough: avatar %d %d -> %d",
                                avatar.getAvatarId(),
                                n2,
                                avatar.getLevel()));
        return true;
    }

    private static ItemParamData[] normalizeCosts(List<ItemParamData> list) {
        if (list == null || list.isEmpty()) {
            return new ItemParamData[0];
        }
        return (ItemParamData[])
                list.stream()
                        .filter(itemParamData ->
                                itemParamData != null
                                        && itemParamData.getId() > 0
                                        && itemParamData.getCount() > 0)
                        .map(itemParamData ->
                                new ItemParamData(itemParamData.getId(), itemParamData.getCount()))
                        .toArray(ItemParamData[]::new);
    }

    private static AvatarExtraLevelConfig findUpgradeRow(int n) {
        for (AvatarExtraLevelConfig avatarExtraLevelConfig : configs) {
            if (avatarExtraLevelConfig.getFromLevel() != n) continue;
            return avatarExtraLevelConfig;
        }
        return null;
    }

    private static String describeEligibility(Avatar avatar) {
        if (avatar == null || avatar.getAvatarData() == null) {
            return "avatar-missing";
        }
        if (avatar.getPromoteLevel() < 6) {
            return "promote<6 (need full ascension)";
        }
        int n = avatar.getLevel();
        if (n != 90 && n != 95) {
            return "level must be 90 or 95, got " + n;
        }
        if (n == 90) {
            AvatarPromoteData avatarPromoteData =
                    GameData.getAvatarPromoteData(
                            (int) avatar.getAvatarData().getAvatarPromoteId(),
                            (int) avatar.getPromoteLevel());
            if (avatarPromoteData == null) {
                return "missing promote excel row";
            }
            if (n != avatarPromoteData.getUnlockMaxLevel()) {
                return "level " + n + " != unlockMaxLevel " + avatarPromoteData.getUnlockMaxLevel();
            }
        }
        if (n == 95 && AvatarExtraLevelHelper.getExtraLevelTier(avatar) < 1) {
            return "tier must be >=1 for 95->100, got "
                    + AvatarExtraLevelHelper.getExtraLevelTier(avatar);
        }
        return AvatarExtraLevelHelper.findUpgradeRow(n) == null
                ? "no AvatarExtraLevelExcel row for level " + n
                : "ok";
    }

    private static boolean isEligibleForUpgrade(Avatar avatar) {
        return "ok".equals(AvatarExtraLevelHelper.describeEligibility(avatar));
    }
}
