package emu.grasscutter.database;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.player.Player;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

public final class GameItemPersistenceIdTest {
    @Test
    void firstWriteReservesStableItemId() {
        GameItem item = new GameItem();
        var first = item.ensurePersistenceId();
        assertNotNull(first);
        assertSame(first, item.ensurePersistenceId());
    }

    @Test
    void enqueuedWritesKeepTheEquipmentRelationshipAtSubmission() {
        var player = new Player();
        player.setUid(10001);
        var item = new GameItem();
        item.setOwner(player);
        item.setCount(1);
        var written = new ArrayList<GameItem>();
        var persistence = new ItemPersistenceService(null, null, written::add, ignored -> {});

        item.setEquipCharacter(0);
        var unequip = persistence.prepareSave(item);
        item.setEquipCharacter(10000007);
        var equip = persistence.prepareSave(item);
        item.setCount(0);

        unequip.run();
        equip.run();

        assertEquals(0, written.get(0).getEquipCharacter());
        assertEquals(10000007, written.get(1).getEquipCharacter());
        assertEquals(1, written.get(0).getCount());
        assertSame(item.getObjectId(), written.get(0).getObjectId());
        assertSame(item.getObjectId(), written.get(1).getObjectId());
    }
}
