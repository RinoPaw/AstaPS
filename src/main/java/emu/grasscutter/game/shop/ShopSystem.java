package emu.grasscutter.game.shop;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.data.*;
import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.data.excels.ShopGoodsData;
import emu.grasscutter.server.game.*;
import emu.grasscutter.utils.Utils;
import it.unimi.dsi.fastutil.ints.*;
import java.util.*;
import lombok.Getter;

public class ShopSystem extends BaseGameSystem {
    private static final int REFRESH_HOUR = 4; // In GMT+8 server
    private static final String TIME_ZONE = "Asia/Shanghai"; // GMT+8 Timezone
    private final Int2ObjectMap<List<ShopInfo>> shopData;
    private final Int2ObjectMap<List<ItemParamData>> shopChestData;

    @Getter private final ArtifactShop artifactShop = new ArtifactShop();

    public ShopSystem(GameServer server) {
        super(server);
        this.shopData = new Int2ObjectOpenHashMap<>();
        this.shopChestData = new Int2ObjectOpenHashMap<>();
        this.load();
    }

    public static int getShopNextRefreshTime(ShopInfo shopInfo) {
        return switch (shopInfo.getShopRefreshType()) {
            case SHOP_REFRESH_DAILY ->
                    Utils.getNextTimestampOfThisHour(
                            REFRESH_HOUR, TIME_ZONE, shopInfo.getShopRefreshParam());
            case SHOP_REFRESH_WEEKLY ->
                    Utils.getNextTimestampOfThisHourInNextWeek(
                            REFRESH_HOUR, TIME_ZONE, shopInfo.getShopRefreshParam());
            case SHOP_REFRESH_MONTHLY ->
                    Utils.getNextTimestampOfThisHourInNextMonth(
                            REFRESH_HOUR, TIME_ZONE, shopInfo.getShopRefreshParam());
            default -> 0;
        };
    }

    public Int2ObjectMap<List<ShopInfo>> getShopData() {
        return shopData;
    }

    public List<ItemParamData> getShopChestData(int chestId) {
        return this.shopChestData.get(chestId);
    }

    private void loadShop() {
        getShopData().clear();
        try {
            List<ShopTable> banners = DataLoader.loadList("Shop.json", ShopTable.class);
            if (banners != null && !banners.isEmpty()) {
                for (ShopTable shopTable : banners) {
                    if (shopTable == null || shopTable.getItems() == null) continue;
                    var items = new ArrayList<ShopInfo>(shopTable.getItems().size());
                    for (ShopInfo info : shopTable.getItems()) {
                        if (info == null
                                || info.getGoodsId() <= 0
                                || info.getGoodsItem() == null
                                || info.getGoodsItem().getId() <= 0
                                || info.getGoodsItem().getCount() <= 0) {
                            continue;
                        }
                        info.removeVirtualCosts();
                        items.add(info);
                    }
                    getShopData().put(shopTable.getShopId(), items);
                }
                Grasscutter.getLogger().debug("Shop data successfully loaded.");
            } else {
                Grasscutter.getLogger().error("Unable to load shop data. Shop data size is 0.");
            }

            if (GAME_OPTIONS.enableShopItems) {
                mergeExcelShopGoods(getShopData(), GameData.getShopGoodsDataEntries());
            } else {
                Grasscutter.getLogger()
                        .info(
                                "Excel shop catalog merging is disabled because"
                                        + " server.game.gameOptions.enableShopItems is false in"
                                        + " config.json. Set it to true to enable Paimon's Bargains,"
                                        + " Gift Shop, and Character Outfit catalogs.");
            }
        } catch (Exception e) {
            Grasscutter.getLogger().error("Unable to load shop data.", e);
        }
    }

    /**
     * Merges valid Excel shop goods into {@code shopData} while keeping any curated {@code
     * Shop.json} override for the same {@code goodsId} and skipping rotating placeholder rows that
     * carry no concrete {@code itemId}.
     */
    static void mergeExcelShopGoods(
            Int2ObjectMap<List<ShopInfo>> shopData,
            Map<Integer, List<ShopGoodsData>> excelEntries) {
        if (shopData == null || excelEntries == null || excelEntries.isEmpty()) return;

        excelEntries.forEach((k, v) -> {
            if (k == null || v == null || v.isEmpty()) return;
            int shopId = k.intValue();
            List<ShopInfo> existing = shopData.get(shopId);
            List<ShopInfo> items =
                    existing == null ? new ArrayList<>(v.size()) : new ArrayList<>(existing);
            Set<Integer> seenGoodsIds = new HashSet<>(items.size() + v.size());
            for (ShopInfo info : items) {
                if (info != null) seenGoodsIds.add(info.getGoodsId());
            }

            for (ShopGoodsData sgd : v) {
                if (sgd == null
                        || sgd.getGoodsId() <= 0
                        || sgd.getItemId() <= 0
                        || sgd.getItemCount() <= 0) {
                    continue;
                }
                if (seenGoodsIds.add(sgd.getGoodsId())) {
                    items.add(new ShopInfo(sgd));
                }
            }

            if (!items.isEmpty()) {
                shopData.put(shopId, items);
            }
        });
    }

    private void loadShopChest() {
        shopChestData.clear();
        try {
            Map<Integer, String> chestMap =
                    DataLoader.loadMap("ShopChest.v2.json", Integer.class, String.class);
            chestMap.forEach((chestId, itemStr) -> {
                if (itemStr.isEmpty()) return;
                var entries = itemStr.split(",");
                var list = new ArrayList<ItemParamData>(entries.length);
                for (var entry : entries) {
                    var idAndCount = entry.split(":");
                    int id = Integer.parseInt(idAndCount[0]);
                    int count = Integer.parseInt(idAndCount[1]);
                    list.add(new ItemParamData(id, count));
                }
                this.shopChestData.put((int) chestId, list);
            });
            Grasscutter.getLogger().debug("Loaded " + chestMap.size() + " ShopChest entries.");
        } catch (Exception e) {
            Grasscutter.getLogger().error("Unable to load ShopChest data.", e);
        }
    }

    public synchronized void load() {
        loadShop();
        loadShopChest();
        loadArtifactShop();
    }

    /**
     * Lists the 5-star artifacts. Called on its own after the resources finish loading, because the
     * shop system is built before them and has no item data to work from yet.
     */
    public synchronized void loadArtifactShop() {
        this.artifactShop.install(getShopData());
    }

    public GameServer getServer() {
        return server;
    }
}
