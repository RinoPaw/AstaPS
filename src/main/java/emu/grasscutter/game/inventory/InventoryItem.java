package emu.grasscutter.game.inventory;

/** The resource ID and session-scoped GUID of an inventory item. */
public interface InventoryItem {
    int getItemId();

    long getGuid();
}
