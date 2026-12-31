package emu.grasscutter.game.shop;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.config.ConfigContainer;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.data.excels.ShopGoodsData;
import emu.grasscutter.data.excels.avatar.AvatarCostumeData;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.BuyGoodsReqOuterClass.BuyGoodsReq;
import emu.grasscutter.net.proto.BuyGoodsRspOuterClass.BuyGoodsRsp;
import emu.grasscutter.net.proto.GetShopBatchReq._GetShopBatchReq;
import emu.grasscutter.net.proto.GetShopBatchRsp._GetShopBatchRsp;
import emu.grasscutter.net.proto.GetShopReqOuterClass.GetShopReq;
import emu.grasscutter.net.proto.GetShopRspOuterClass.GetShopRsp;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameServer;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.recv.HandlerBuyGoodsReq;
import emu.grasscutter.server.packet.recv.HandlerGetShopBatchReq;
import emu.grasscutter.server.packet.recv.HandlerGetShopReq;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

final class ShopCatalogAndBatchTest {
    @Test
    @DisplayName("Excel shop items are enabled by default in fresh configuration")
    void enableShopItemsDefaultsToTrue() {
        assertTrue(new ConfigContainer().server.game.gameOptions.enableShopItems);
    }

    @Test
    @DisplayName(
            "ShopGoodsBuilder encodes 7.3 currency fields without duplicating them in cost_item_list")
    void shopGoodsBuilderDoesNotDuplicateVirtualCurrenciesInCostItemList() {
        var costume =
                JsonUtils.decode(
                        """
                        {"goodsId":106001,"goodsItem":{"id":340001,"count":1},
                         "costItemList":[],"mcoin":1680,"hcoin":0,"scoin":0,"buyLimit":1}
                        """,
                        ShopInfo.class);
        var builtCostume = ShopGoodsBuilder.fromShopInfo(costume, 0, 0).build();
        assertEquals(1680, builtCostume.getMcoin());
        assertEquals(0, builtCostume.getHcoin());
        assertEquals(0, builtCostume.getScoin());
        assertEquals(0, builtCostume.getCostItemListCount());

        var crown =
                JsonUtils.decode(
                        """
                        {"goodsId":102012,"goodsItem":{"id":104319,"count":1},
                         "costItemList":[{"id":221,"count":50},{"id":0,"count":0}],
                         "buyLimit":1,"refreshType":"SHOP_REFRESH_MONTHLY","shopRefreshParam":1}
                        """,
                        ShopInfo.class);
        var builtCrown = ShopGoodsBuilder.fromShopInfo(crown, 0, 0).build();
        assertEquals(0, builtCrown.getMcoin());
        assertEquals(1, builtCrown.getCostItemListCount());
        assertEquals(221, builtCrown.getCostItemList(0).getItemId());
        assertEquals(50, builtCrown.getCostItemList(0).getCount());
    }

    @Test
    @DisplayName(
            "mergeExcelShopGoods merges missing Excel goods while keeping overrides and skipping rotate placeholders")
    void mergeExcelShopGoodsKeepsOverridesAndSkipsPlaceholders() {
        var shopData = new Int2ObjectOpenHashMap<List<ShopInfo>>();
        var curated = new ShopInfo();
        curated.setGoodsId(102003);
        curated.setGoodsItem(new ItemParamData(223, 1));
        curated.setCostItemList(List.of(new ItemParamData(221, 5)));
        shopData.put(1001, new ArrayList<>(List.of(curated)));

        var dupExcel =
                decodeShopGoods(
                        """
                        {"goodsId":102003,"shopType":1001,"itemId":223,"itemCount":1,
                         "costItems":[{"id":221,"count":99}],"buyLimit":5}
                        """);
        var rotatePlaceholder =
                decodeShopGoods(
                        """
                        {"goodsId":102005,"shopType":1001,"itemCount":1,"buyLimit":1,
                         "costItems":[{"id":221,"count":34}]}
                        """);
        var crownExcel =
                decodeShopGoods(
                        """
                        {"goodsId":102012,"shopType":1001,"itemId":104319,"itemCount":1,
                         "costItems":[{"id":221,"count":50}],"buyLimit":1,
                         "refreshType":"SHOP_REFRESH_MONTHLY","refreshParam":1,
                         "precondition":"SHOP_PRECONDITION_SPECIFY","preconditionParamList":["102505",""]}
                        """);
        var giftExcel =
                decodeShopGoods(
                        """
                        {"goodsId":103008,"shopType":902,"itemId":115044,"itemCount":1,
                         "costMcoin":75,"buyLimit":2,"refreshType":"SHOP_REFRESH_WEEKLY","refreshParam":1}
                        """);

        ShopSystem.mergeExcelShopGoods(
                shopData,
                Map.of(
                        1001, List.of(dupExcel, rotatePlaceholder, crownExcel),
                        902, List.of(giftExcel)));

        var paimon = shopData.get(1001);
        assertEquals(2, paimon.size(), "Override kept, placeholder skipped, Crown added");
        assertEquals(5, paimon.get(0).getCostItemList().get(0).getCount());
        assertEquals(102012, paimon.get(1).getGoodsId());
        assertEquals(List.of(102505), paimon.get(1).getPreGoodsIdList());
        assertEquals(99, paimon.get(1).getMaxLevel());

        var gifts = shopData.get(902);
        assertNotNull(gifts);
        assertEquals(1, gifts.size());
        assertEquals(103008, gifts.get(0).getGoodsId());
        assertEquals(75, gifts.get(0).getMcoin());
    }

    @Test
    @DisplayName(
            "GetShopReq sets top-level shop_type and GetShopBatchReq returns all requested shops")
    void singleAndBatchShopRequestsPopulateShopLists() throws Exception {
        var crown =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":102012,"shopType":1001,"itemId":104319,"itemCount":1,
                                 "costItems":[{"id":221,"count":50}],"buyLimit":1,
                                 "refreshType":"SHOP_REFRESH_MONTHLY","refreshParam":1}
                                """));
        var gift =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":103008,"shopType":902,"itemId":115044,"itemCount":1,
                                 "costMcoin":75,"buyLimit":2,
                                 "refreshType":"SHOP_REFRESH_WEEKLY","refreshParam":1}
                                """));
        var costume =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":106001,"shopType":1052,"itemId":340001,"itemCount":1,
                                 "costMcoin":1680,"buyLimit":1}
                                """));

        var server =
                serverWith(
                        Map.of(
                                1001, List.of(crown),
                                902, List.of(gift),
                                1052, List.of(costume)));
        var player = quietPlayer();
        var session = new CaptureSession(server);
        session.setPlayer(player);

        // Single shop request
        var singleReq = GetShopReq.newBuilder().setShopType(1001).build();
        new HandlerGetShopReq().handle(session, new byte[0], singleReq.toByteArray());
        assertEquals(1, session.sent.size());
        assertEquals(PacketOpcodes.GetShopRsp, session.sent.get(0).getOpcode());
        var singleRsp = GetShopRsp.parseFrom(session.sent.get(0).getData());
        assertEquals(1001, singleRsp.getShopType());
        assertEquals(1001, singleRsp.getShop().getShopType());
        assertEquals(1, singleRsp.getShop().getGoodsListCount());
        assertEquals(102012, singleRsp.getShop().getGoodsList(0).getGoodsId());

        // Batch shop request (including a duplicate shopType)
        session.sent.clear();
        var batchReq =
                _GetShopBatchReq.newBuilder()
                        .addAllShopTypeList(List.of(1001, 902, 1052, 1001))
                        .build();
        new HandlerGetShopBatchReq().handle(session, new byte[0], batchReq.toByteArray());
        assertEquals(1, session.sent.size());
        assertEquals(PacketOpcodes._GetShopBatchRsp, session.sent.get(0).getOpcode());
        var batchRsp = _GetShopBatchRsp.parseFrom(session.sent.get(0).getData());
        assertEquals(3, batchRsp.getShopListCount());
        assertEquals(1001, batchRsp.getShopList(0).getShopType());
        assertEquals(902, batchRsp.getShopList(1).getShopType());
        assertEquals(1052, batchRsp.getShopList(2).getShopType());
        assertEquals(75, batchRsp.getShopList(1).getGoodsList(0).getMcoin());
        assertEquals(0, batchRsp.getShopList(1).getGoodsList(0).getCostItemListCount());
        assertEquals(1680, batchRsp.getShopList(2).getGoodsList(0).getMcoin());
        assertEquals(0, batchRsp.getShopList(2).getGoodsList(0).getCostItemListCount());
    }

    @Test
    @DisplayName("Buying Crown of Insight, Gift Pack, and Costume succeeds end-to-end")
    void purchaseCrownGiftAndCostumeSucceeds() throws Exception {
        var crown =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":102012,"shopType":1001,"itemId":104319,"itemCount":1,
                                 "costItems":[{"id":221,"count":50}],"buyLimit":1,
                                 "refreshType":"SHOP_REFRESH_MONTHLY","refreshParam":1}
                                """));
        var gift =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":103008,"shopType":902,"itemId":115044,"itemCount":1,
                                 "costMcoin":75,"buyLimit":2,
                                 "refreshType":"SHOP_REFRESH_WEEKLY","refreshParam":1}
                                """));
        var costumeGoods =
                new ShopInfo(
                        decodeShopGoods(
                                """
                                {"goodsId":106001,"shopType":1052,"itemId":340001,"itemCount":1,
                                 "costMcoin":1680,"buyLimit":1}
                                """));

        var items = GameData.getItemDataMap();
        var costumes = GameData.getAvatarCostumeDataMap();
        var costumesByItem = GameData.getAvatarCostumeDataItemIdMap();
        var old221 = items.put(221, material(221));
        var old104319 = items.put(104319, material(104319));
        var old115044 = items.put(115044, material(115044));
        var old340001 = items.put(340001, costumeItem(340001, 200301));
        var costumeData =
                JsonUtils.decode(
                        "{\"skinId\":200301,\"itemId\":340001,\"characterId\":10000003}",
                        AvatarCostumeData.class);
        var oldCostume = costumes.put(200301, costumeData);
        var oldCostumeByItem = costumesByItem.put(340001, costumeData);
        try {
            var server =
                    serverWith(
                            Map.of(
                                    1001, List.of(crown),
                                    902, List.of(gift),
                                    1052, List.of(costumeGoods)));
            var player = quietPlayer();
            player.setCrystals(2000);
            assertTrue(player.getInventory().addItem(221, 100));
            var session = new CaptureSession(server);
            session.setPlayer(player);

            // 1. Buy Crown of Insight (50 Starglitter)
            var crownRsp = buy(session, 1001, crown, 1);
            assertEquals(Retcode.RET_SUCC_VALUE, crownRsp.getRetcode());
            assertEquals(1, player.getInventory().getFirstItem(104319).getCount());
            assertEquals(50, player.getInventory().getFirstItem(221).getCount());

            // 2. Buy Gift Pack (75 Genesis Crystals)
            var giftRsp = buy(session, 902, gift, 2);
            assertEquals(Retcode.RET_SUCC_VALUE, giftRsp.getRetcode());
            assertEquals(2, player.getInventory().getFirstItem(115044).getCount());
            assertEquals(1850, player.getCrystals());

            // 3. Buy Costume (1680 Genesis Crystals)
            var costumeRsp = buy(session, 1052, costumeGoods, 1);
            assertEquals(Retcode.RET_SUCC_VALUE, costumeRsp.getRetcode());
            assertTrue(player.getCostumeList().contains(200301));
            assertEquals(170, player.getCrystals());
        } finally {
            restore(items, 221, old221);
            restore(items, 104319, old104319);
            restore(items, 115044, old115044);
            restore(items, 340001, old340001);
            restore(costumes, 200301, oldCostume);
            restore(costumesByItem, 340001, oldCostumeByItem);
        }
    }

    private static BuyGoodsRsp buy(CaptureSession session, int shopType, ShopInfo goods, int count)
            throws Exception {
        session.sent.clear();
        var req =
                BuyGoodsReq.newBuilder()
                        .setShopType(shopType)
                        .setGoods(ShopGoodsBuilder.fromShopInfo(goods, 0, 0))
                        .setBuyCount(count)
                        .build();
        new HandlerBuyGoodsReq().handle(session, new byte[0], req.toByteArray());
        var reply =
                session.sent.stream()
                        .filter(p -> p.getOpcode() == PacketOpcodes.BuyGoodsRsp)
                        .findFirst()
                        .orElseThrow();
        return BuyGoodsRsp.parseFrom(reply.getData());
    }

    private static ShopGoodsData decodeShopGoods(String json) {
        var row = JsonUtils.decode(json, ShopGoodsData.class);
        row.onLoad();
        return row;
    }

    private static ItemData material(int id) {
        var data =
                JsonUtils.decode(
                        """
                        {"id":%d,"itemType":"ITEM_MATERIAL","materialType":"MATERIAL_NONE","stackLimit":9999}
                        """
                                .formatted(id),
                        ItemData.class);
        data.onLoad();
        return data;
    }

    private static ItemData costumeItem(int itemId, int costumeId) {
        var data =
                JsonUtils.decode(
                        """
                        {"id":%d,"itemType":"ITEM_MATERIAL","materialType":"MATERIAL_COSTUME","stackLimit":1000,
                         "itemUse":[{"useOp":"ITEM_USE_GAIN_COSTUME","useParam":["%d"]}]}
                        """
                                .formatted(itemId, costumeId),
                        ItemData.class);
        data.onLoad();
        return data;
    }

    private static <V> void restore(
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<V> map, int key, V prev) {
        if (prev == null) map.remove(key);
        else map.put(key, prev);
    }

    private static Player quietPlayer() {
        return new Player() {
            @Override
            public void save() {}

            @Override
            public void sendPacket(BasePacket packet) {}
        };
    }

    private static GameServer serverWith(Map<Integer, List<ShopInfo>> shops) throws Exception {
        var unsafe = Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var server = (GameServer) ((Unsafe) unsafe.get(null)).allocateInstance(GameServer.class);
        var shop = new ShopSystem(server);
        shop.getShopData().clear();
        shops.forEach((k, v) -> shop.getShopData().put(k.intValue(), v));
        var field = GameServer.class.getDeclaredField("shopSystem");
        field.setAccessible(true);
        field.set(server, shop);
        var invField = GameServer.class.getDeclaredField("inventorySystem");
        invField.setAccessible(true);
        invField.set(server, new emu.grasscutter.game.systems.InventorySystem(server));
        return server;
    }

    private static final class CaptureSession extends GameSession {
        final List<BasePacket> sent = new ArrayList<>();

        private CaptureSession(GameServer server) {
            super(server);
        }

        @Override
        public void send(BasePacket packet) {
            sent.add(packet);
        }
    }
}
