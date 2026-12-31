package emu.grasscutter.game.props.ItemUseAction;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.common.ItemParamData;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.Inventory;
import emu.grasscutter.game.inventory.InventoryAddResult;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.ActionReason;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
class ItemUseOpenRandomChestTest {
    private static final int MATERIAL = 889100;
    private static final int ARTIFACT = 889101;

    @Test
    void reportsFullInventorySoTheChestUseIsNotConsumed() {
        withRewards(() -> {
            var inventory = new RecordingInventory();
            var chest = List.of(new ItemParamData(MATERIAL, 2));
            assertFalse(ItemUseOpenRandomChest.open(inventory, chest, 1));
            assertEquals(1, inventory.calls);

            inventory.accepts = true;
            assertTrue(ItemUseOpenRandomChest.open(inventory, chest, 1));
            assertEquals(2, inventory.calls);
        });
    }

    @Test
    void eachOpenedChestGrantsItsFixedItemsAndOneArtifact() {
        withRewards(() -> {
            var inventory = new RecordingInventory();
            inventory.accepts = true;
            var chest = List.of(new ItemParamData(MATERIAL, 2), new ItemParamData(ARTIFACT, 1));
            assertTrue(ItemUseOpenRandomChest.open(inventory, chest, 3));
            assertEquals(1, inventory.calls);
            assertEquals(
                    List.of(MATERIAL, ARTIFACT, ARTIFACT, ARTIFACT),
                    inventory.batch.stream().map(GameItem::getItemId).toList());
            assertEquals(
                    List.of(6, 1, 1, 1), inventory.batch.stream().map(GameItem::getCount).toList());
            assertNotSame(inventory.batch.get(1), inventory.batch.get(2));
        });
    }

    @Test
    void bundledTableIncludesFixedCakeAndConcertRewards() throws Exception {
        try (var stream = getClass().getResourceAsStream("/defaults/data/ShopChest.v2.json")) {
            assertNotNull(stream);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            var table = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals("107009:1,118002:1", table.get("23001000").getAsString());
            assertEquals("107009:1,118004:1", table.get("23001001").getAsString());
            assertEquals("107009:1,118006:1", table.get("23001002").getAsString());
            assertEquals("201:1000,140009:1,210099:1,373314:1", table.get("23010108").getAsString());
        }
    }

    @Test
    void missingGliderStopsTheWholeBundleBeforeDelivery() {
        var items = GameData.getItemDataMap();
        var card = new Gson().fromJson(
                """
                {"id":140009,"itemType":"ITEM_MATERIAL","materialType":"MATERIAL_FLYCLOAK",
                 "useOnGain":true,"itemUse":[{"useOp":"ITEM_USE_GAIN_FLYCLOAK","useParam":["140009"]}]}
                """,
                ItemData.class);
        card.onLoad();
        var previousCard = items.put(140009, card);
        var previousGlider = GameData.getAvatarFlycloakDataMap().remove(140009);
        try {
            withRewards(() -> {
                var inventory = new RecordingInventory();
                inventory.accepts = true;
                var bundle = List.of(new ItemParamData(MATERIAL, 1), new ItemParamData(140009, 1));
                assertFalse(ItemUseOpenRandomChest.open(inventory, bundle, 1));
                assertEquals(0, inventory.calls);
            });
        } finally {
            if (previousCard == null) items.remove(140009);
            else items.put(140009, previousCard);
            if (previousGlider != null) GameData.getAvatarFlycloakDataMap().put(140009, previousGlider);
        }
    }

    private static void withRewards(Runnable test) {
        var items = GameData.getItemDataMap();
        var gson = new Gson();
        var oldMaterial =
                items.put(
                        MATERIAL,
                        gson.fromJson(
                                """
                                {"id":%d,"itemType":"ITEM_MATERIAL","materialType":"MATERIAL_NONE","stackLimit":20}
                                """
                                        .formatted(MATERIAL),
                                ItemData.class));
        var oldArtifact =
                items.put(
                        ARTIFACT,
                        gson.fromJson(
                                """
                                {"id":%d,"itemType":"ITEM_RELIQUARY"}
                                """
                                        .formatted(ARTIFACT),
                                ItemData.class));
        try {
            test.run();
        } finally {
            if (oldMaterial == null) items.remove(MATERIAL);
            else items.put(MATERIAL, oldMaterial);
            if (oldArtifact == null) items.remove(ARTIFACT);
            else items.put(ARTIFACT, oldArtifact);
        }
    }

    private static final class RecordingInventory extends Inventory {
        List<GameItem> batch = List.of();
        boolean accepts;
        int calls;

        RecordingInventory() {
            super(new Player());
        }

        @Override
        public InventoryAddResult addItems(Collection<GameItem> items, ActionReason reason) {
            calls++;
            batch = List.copyOf(items);
            if (!accepts) {
                return InventoryAddResult.rejected(items, InventoryAddResult.Status.CAPACITY_FULL);
            }
            return new InventoryAddResult(
                    items.stream()
                            .map(item ->
                                    new InventoryAddResult.Entry(
                                            item.getItemId(),
                                            item.getCount(),
                                            item.getCount(),
                                            InventoryAddResult.Status.ADDED))
                            .toList());
        }
    }
}
