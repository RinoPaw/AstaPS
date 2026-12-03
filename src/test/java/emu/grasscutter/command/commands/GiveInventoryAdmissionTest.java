package emu.grasscutter.command.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.Inventory;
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
        } finally {
            if (previous == null) data.remove(100011);
            else data.put(100011, previous);
        }
    }

    private static final class RecordingInventory extends Inventory {
        final List<Integer> delivered = new ArrayList<>();

        RecordingInventory(Player player) {
            super(player);
        }

        @Override
        public boolean addItem(GameItem item, ActionReason reason) {
            assertEquals(100011, item.getItemId());
            assertEquals(ActionReason.SubfieldDrop, reason);
            delivered.add(item.getCount());
            return true;
        }
    }
}
