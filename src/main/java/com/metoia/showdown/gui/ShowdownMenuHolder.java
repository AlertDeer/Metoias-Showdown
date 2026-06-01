package com.metoia.showdown.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public final class ShowdownMenuHolder implements InventoryHolder {
    private final MenuType type;
    private final int page;
    private Inventory inventory;

    public ShowdownMenuHolder(MenuType type, int page) {
        this.type = type;
        this.page = page;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public MenuType type() {
        return type;
    }

    public int page() {
        return page;
    }
}
