package emu.grasscutter.data.excels;

import com.google.gson.annotations.SerializedName;
import emu.grasscutter.data.*;
import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.game.shop.ShopInfo;
import java.util.List;

@ResourceType(name = "ShopGoodsExcelConfigData.json")
public class ShopGoodsData extends GameResource {
    private int goodsId;
    private int shopType;
    private int itemId;

    private int itemCount;

    private int costScoin;
    private int costHcoin;
    private int costMcoin;

    private List<ItemParamData> costItems;
    private int minPlayerLevel;
    private int maxPlayerLevel;

    private int buyLimit;

    @SerializedName(
            value = "subTabId",
            alternate = {"secondarySheetId"})
    private int subTabId;

    private String precondition;
    private List<String> preconditionParamList;
    private transient List<Integer> preGoodsIdList = List.of();

    private String refreshType;
    private transient ShopInfo.ShopRefreshType refreshTypeEnum;

    private int refreshParam;

    @Override
    public void onLoad() {
        // Most rows ship no costItems at all, and ShopInfo streams this straight from the
        // constructor - one null would throw out of loadShop's forEach and cost every
        // remaining shop, not just this row.
        if (this.costItems == null) this.costItems = List.of();

        if ("SHOP_PRECONDITION_SPECIFY".equals(this.precondition)
                && this.preconditionParamList != null
                && !this.preconditionParamList.isEmpty()) {
            var parsed = new java.util.ArrayList<Integer>();
            for (String raw : this.preconditionParamList) {
                if (raw == null || raw.isBlank()) continue;
                try {
                    int id = Integer.parseInt(raw.trim());
                    if (id > 0) parsed.add(id);
                } catch (NumberFormatException ignored) {
                }
            }
            this.preGoodsIdList = List.copyOf(parsed);
        } else {
            this.preGoodsIdList = List.of();
        }

        if (this.refreshType == null) this.refreshTypeEnum = ShopInfo.ShopRefreshType.NONE;
        else {
            this.refreshTypeEnum =
                    switch (this.refreshType) {
                        case "SHOP_REFRESH_DAILY" -> ShopInfo.ShopRefreshType.SHOP_REFRESH_DAILY;
                        case "SHOP_REFRESH_WEEKLY" -> ShopInfo.ShopRefreshType.SHOP_REFRESH_WEEKLY;
                        case "SHOP_REFRESH_MONTHLY" ->
                                ShopInfo.ShopRefreshType.SHOP_REFRESH_MONTHLY;
                        default -> ShopInfo.ShopRefreshType.NONE;
                    };
        }
    }

    @Override
    public int getId() {
        return getGoodsId();
    }

    public int getGoodsId() {
        return goodsId;
    }

    public int getShopType() {
        return shopType;
    }

    public int getItemId() {
        return itemId;
    }

    public int getItemCount() {
        return itemCount;
    }

    public int getCostScoin() {
        return costScoin;
    }

    public int getCostHcoin() {
        return costHcoin;
    }

    public int getCostMcoin() {
        return costMcoin;
    }

    public List<ItemParamData> getCostItems() {
        return costItems;
    }

    public int getMinPlayerLevel() {
        return minPlayerLevel;
    }

    public int getMaxPlayerLevel() {
        return maxPlayerLevel;
    }

    public int getBuyLimit() {
        return buyLimit;
    }

    public int getSubTabId() {
        return subTabId;
    }

    public List<Integer> getPreGoodsIdList() {
        return preGoodsIdList;
    }

    public ShopInfo.ShopRefreshType getRefreshType() {
        return refreshTypeEnum;
    }

    public int getRefreshParam() {
        return refreshParam;
    }
}
