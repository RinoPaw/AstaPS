package emu.grasscutter.command.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.Inventory;
import emu.grasscutter.game.inventory.InventoryAddResult;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.ActionReason;
import java.util.ArrayList;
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
            var player = new Player() {
                final RecordingInventory inventory = new RecordingInventory(this);

                @Override
                public Inventory getInventory() {
                    return inventory;
                }
            };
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
                    new String[]{"100011", "-l", "1"}, new String[]{"100011", "--refinement", "6"},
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

    private static final class RecordingInventory extends Inventory {
        final List<Integer> delivered = new ArrayList<>();
        int remaining = Integer.MAX_VALUE;
        InventoryAddResult.Status failure;

        RecordingInventory(Player player) {
            super(player);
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
