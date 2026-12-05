package emu.grasscutter.command.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.data.excels.avatar.AvatarData;
import emu.grasscutter.data.excels.avatar.AvatarSkillDepotData;
import emu.grasscutter.data.excels.reliquary.ReliquarySetData;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.inventory.EquipInventoryTab;
import emu.grasscutter.game.inventory.EquipType;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.Inventory;
import emu.grasscutter.game.inventory.InventoryAddResult;
import emu.grasscutter.game.inventory.ItemType;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.ActionReason;
import emu.grasscutter.net.packet.BasePacket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;

@ExtendWith(ServerResourceFixture.class)
@ResourceLock("GameData")
final class GiveInventoryAdmissionTest {
    @Test
    void numericItemAndPositionalCountReachInventory() {
        var data = GameData.getItemDataMap();
        var previous = data.put(100011, new Gson().fromJson(
                """
                {"id":100011,"itemType":"ITEM_MATERIAL","materialType":"MATERIAL_NONE","stackLimit":99}
                """, ItemData.class));
        try {
            var player = new TestPlayer();
            var feedback = new ArrayList<String>();
            for (String[] args : List.of(new String[]{"100011", "3"}, new String[]{"100011"})) {
                assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                        () -> new GiveCommand().createCommandLine(null, player).execute(args)));
            }
            assertEquals(List.of(3, 1), player.inventory.delivered);
            assertEquals(2, feedback.size());
            for (String[] args : List.of(
                    new String[]{"100011", "0"}, new String[]{"100011", "+3"},
                    new String[]{"100011", "0x3"}, new String[]{"100011", "2147483648"},
                    new String[]{"100011", "--amount", "3"}, new String[]{"100011", "-n", "3"},
                    new String[]{"100011", "-l", "1"}, new String[]{"100011", "--level", "1"},
                    new String[]{"100011", "--refinement", "1"}, new String[]{"100011", "--refinement", "6"},
                    new String[]{"100011", "--main-stat", "atk"}, new String[]{"100011", "--skill-level", "1"},
                    new String[]{"mats"}, new String[]{"materials"}, new String[]{"all"},
                    new String[]{"weapons"}, new String[]{"avatars"}, new String[]{"characters"})) {
                assertNotEquals(0, new GiveCommand().createCommandLine(null, player).execute(args),
                        String.join(" ", args));
            }
            assertEquals(List.of(3, 1), player.inventory.delivered);
            player.inventory.remaining = 2;
            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("100011", "5")));
            assertEquals(List.of(3, 1, 2), player.inventory.delivered);
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 5; granted 2")));
            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("100011", "5")));
            assertEquals(List.of(3, 1, 2), player.inventory.delivered);
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 5; granted 0")));
            for (var failure : List.of(
                    InventoryAddResult.Status.INVALID_ITEM,
                    InventoryAddResult.Status.UNSUPPORTED_TYPE,
                    InventoryAddResult.Status.EFFECT_FAILED,
                    InventoryAddResult.Status.AUTHORIZATION_FAILED)) {
                player.inventory.failure = failure;
                feedback.clear();
                assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                        () -> new GiveCommand().createCommandLine(null, player).execute("100011", "5")),
                        failure.name());
                assertEquals(List.of(3, 1, 2), player.inventory.delivered);
                assertFalse(feedback.isEmpty());
                assertFalse(feedback.stream().anyMatch(line -> line.contains("Requested 5; granted 0")));
            }
        } finally {
            if (previous == null) data.remove(100011);
            else data.put(100011, previous);
        }
    }

    @Test
    void weaponGrantConstructsOnlyWhatFitsAndReportsActualQuantity() {
        int weaponId = 100012;
        var data = GameData.getItemDataMap();
        var previous = data.put(weaponId, new Gson().fromJson(
                """
                {"id":100012,"itemType":"ITEM_WEAPON","equipType":"EQUIP_WEAPON","rankLevel":1}
                """, ItemData.class));
        try {
            var player = new TestPlayer();
            player.inventory.createInventoryTab(ItemType.ITEM_WEAPON, new EquipInventoryTab(2));
            var feedback = new ArrayList<String>();
            String[] args = {"100012", "2147483647", "--refinement", "3"};
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("100012", "--level", "0")));
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("100012", "--constellation", "0")));
            assertTrue(player.inventory.equipment.isEmpty());
            player.inventory.failure = InventoryAddResult.Status.INVALID_ITEM;
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute(args)));
            assertTrue(player.inventory.equipment.isEmpty());
            assertFalse(feedback.stream().anyMatch(line -> line.contains("inventory capacity")));

            player.inventory.failure = null;
            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute(args)));
            assertEquals(2, player.inventory.equipment.size());
            assertTrue(player.inventory.equipment.stream()
                    .allMatch(item -> item.getItemId() == weaponId && item.getRefinement() == 2));
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 2147483647; granted 2")));

            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute(args)));
            assertEquals(2, player.inventory.equipment.size());
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 2147483647; granted 0")));
        } finally {
            if (previous == null) data.remove(weaponId);
            else data.put(weaponId, previous);
        }
    }

    @Test
    void artifactSetFillsCompleteSetsBeforeStartingTheNextSet() {
        int setId = 10005;
        var gson = new Gson();
        var sets = GameData.getReliquarySetDataMap();
        var previousSet = sets.put(setId, gson.fromJson("{\"setId\":10005}", ReliquarySetData.class));
        var data = GameData.getItemDataMap();
        var previousItems = new HashMap<Integer, ItemData>();
        var slots = List.of(EquipType.EQUIP_BRACER, EquipType.EQUIP_NECKLACE, EquipType.EQUIP_SHOES,
                EquipType.EQUIP_RING, EquipType.EQUIP_DRESS);
        try {
            for (int i = 0; i < slots.size(); i++) {
                int id = 100020 + i;
                var piece = gson.fromJson(
                        """
                        {"id":%d,"itemType":"ITEM_RELIQUARY","equipType":"%s","setId":%d,
                         "rankLevel":6,"maxLevel":1}
                        """.formatted(id, slots.get(i), setId), ItemData.class);
                previousItems.put(id, data.put(id, piece));
            }
            var player = new TestPlayer();
            player.inventory.createInventoryTab(ItemType.ITEM_RELIQUARY, new EquipInventoryTab(7));
            var feedback = new ArrayList<String>();
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("genshin.artifact.berserker", "--level", "1")));
            assertTrue(player.inventory.equipment.isEmpty());
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("genshin.artifact.berserker", "2147483647", "--level", "0")));
            assertTrue(player.inventory.equipment.stream().allMatch(item -> item.getLevel() == 1));
            assertEquals(List.of(100020, 100021, 100022, 100023, 100024, 100020, 100021),
                    player.inventory.equipment.stream().map(GameItem::getItemId).toList());
            assertTrue(feedback.stream().anyMatch(line ->
                    line.contains("granted 1 complete set(s) and 2 extra piece(s)")));
        } finally {
            if (previousSet == null) sets.remove(setId);
            else sets.put(setId, previousSet);
            previousItems.forEach((id, previous) -> {
                if (previous == null) data.remove(id.intValue());
                else data.put(id.intValue(), previous);
            });
        }
    }

    @Test
    void givingAnOwnedAvatarWithUnchangedPropertiesHasNoSideEffects() {
        int avatarId = 10000099;
        var data = GameData.getAvatarDataMap();
        var previous = data.put(avatarId, new Gson().fromJson(
                "{\"id\":10000099}", AvatarData.class));
        try {
            var player = new TestPlayer();
            var owned = new Avatar() {
                @Override
                public void recalcStats(boolean forceSendAbilityChange) {
                    fail("An unchanged avatar must not be recalculated");
                }

                @Override
                public void save() {
                    fail("An unchanged avatar must not be saved");
                }
            };
            owned.setLevel(20);
            owned.setPromoteLevel(1);
            player.getAvatars().getAvatars().put(avatarId, owned);

            var feedback = new ArrayList<String>();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("10000099")));
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("10000099", "--level", "20", "--constellation", "0")));
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("10000099", "--level", "30", "--skill-level", "0")));
            assertEquals(20, owned.getLevel());
            assertEquals(1, owned.getPromoteLevel());
            assertEquals(2, feedback.stream().filter(line -> line.contains("already owned and unchanged")).count());
        } finally {
            if (previous == null) data.remove(avatarId);
            else data.put(avatarId, previous);
        }
    }

    @Test
    void virtualBalanceGrantUsesActualCapacityAndRefusedWritesFail() {
        int itemId = 202;
        var data = GameData.getItemDataMap();
        var previous = data.put(itemId, new Gson().fromJson(
                "{\"id\":202,\"itemType\":\"ITEM_VIRTUAL\"}", ItemData.class));
        try {
            var player = new Player() {
                boolean refuseBalanceChange;

                @Override
                public void sendPacket(BasePacket packet) {}

                @Override
                public boolean setMora(int value) {
                    return !refuseBalanceChange && super.setMora(value);
                }
            };
            assertTrue(player.setMora(Integer.MAX_VALUE - 2));

            var feedback = new ArrayList<String>();
            player.refuseBalanceChange = true;
            assertEquals(1, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("202", "5")));
            assertEquals(Integer.MAX_VALUE - 2, player.getMora());

            player.refuseBalanceChange = false;
            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("202", "5")));
            assertEquals(Integer.MAX_VALUE, player.getMora());
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 5; granted 2")));

            feedback.clear();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player).execute("202", "5")));
            assertTrue(feedback.stream().anyMatch(line -> line.contains("Requested 5; granted 0")));
        } finally {
            if (previous == null) data.remove(itemId);
            else data.put(itemId, previous);
        }
    }

    @Test
    void avatarAscensionClampsLevelAndIndividualTalentsOverrideTheCommonLevel() {
        var gson = new Gson();
        int avatarId = 10000099;
        var data = GameData.getAvatarDataMap();
        var previous = data.put(avatarId, gson.fromJson("{\"id\":10000099}", AvatarData.class));
        try {
            var depot = gson.fromJson(
                    "{\"skills\":[999991,999992],\"energySkill\":999993,\"talents\":[]}",
                    AvatarSkillDepotData.class);
            var talents = new HashMap<Integer, Integer>();
            var avatar = new Avatar() {
                @Override
                public AvatarSkillDepotData getSkillDepot() {
                    return depot;
                }

                @Override
                public java.util.Map<Integer, Integer> getSkillLevelMap() {
                    return talents;
                }

                @Override
                public boolean setSkillLevel(int skillId, int level) {
                    talents.put(skillId, level);
                    return true;
                }

                @Override
                public void recalcStats(boolean forceSendAbilityChange) {}

                @Override
                public void save() {}
            };
            var player = new Player() {
                @Override
                public void sendPacket(BasePacket packet) {}
            };
            player.getAvatars().getAvatars().put(avatarId, avatar);
            var feedback = new ArrayList<String>();
            assertEquals(0, CommandOutput.withConsoleOutput(feedback::add,
                    () -> new GiveCommand().createCommandLine(null, player)
                            .execute("10000099", "--level", "90", "--ascension", "2",
                                    "--skill-level", "5", "--elemental-skill-level", "8")));
            assertEquals(2, avatar.getPromoteLevel());
            assertEquals(50, avatar.getLevel());
            assertEquals(java.util.Map.of(999991, 5, 999992, 8, 999993, 5), talents);
        } finally {
            if (previous == null) data.remove(avatarId);
            else data.put(avatarId, previous);
        }
    }

    private static final class TestPlayer extends Player {
        final RecordingInventory inventory = new RecordingInventory(this);

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class RecordingInventory extends Inventory {
        final List<Integer> delivered = new ArrayList<>();
        final List<GameItem> equipment = new ArrayList<>();
        int remaining = Integer.MAX_VALUE;
        InventoryAddResult.Status failure;

        RecordingInventory(Player player) {
            super(player);
        }

        @Override
        public InventoryAddResult addItems(Collection<GameItem> items, ActionReason reason) {
            assertEquals(ActionReason.SubfieldDrop, reason);
            if (failure != null) return InventoryAddResult.rejected(items, failure);

            var entries = new ArrayList<InventoryAddResult.Entry>();
            for (GameItem item : items) {
                var tab = getInventoryTab(item.getItemType());
                assertTrue(tab.getSize() < tab.getMaxCapacity());
                tab.onAddItem(item);
                equipment.add(item);
                entries.add(new InventoryAddResult.Entry(
                        item.getItemId(), 1, 1, InventoryAddResult.Status.ADDED));
            }
            return new InventoryAddResult(entries);
        }

        @Override
        public InventoryAddResult addMaterialUpToCapacity(GameItem item, ActionReason reason) {
            assertEquals(100011, item.getItemId());
            assertEquals(ActionReason.SubfieldDrop, reason);
            if (failure != null) return InventoryAddResult.rejected(List.of(item), failure);
            int added = Math.min(remaining, item.getCount());
            remaining -= added;
            if (added > 0) delivered.add(added);
            return new InventoryAddResult(List.of(new InventoryAddResult.Entry(
                    item.getItemId(), item.getCount(), added,
                    added == 0 ? InventoryAddResult.Status.STACK_LIMIT : InventoryAddResult.Status.ADDED)));
        }
    }
}
