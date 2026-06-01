package com.metoia.showdown.gui;

import java.util.UUID;

public final class DuelSetup {
    private UUID targetUuid;
    private double wager;
    private boolean wagerSelected;
    private String arenaName;

    public UUID targetUuid() {
        return targetUuid;
    }

    public void targetUuid(UUID targetUuid) {
        this.targetUuid = targetUuid;
    }

    public double wager() {
        return wager;
    }

    public void wager(double wager) {
        this.wager = wager;
        this.wagerSelected = true;
    }

    public boolean wagerSelected() {
        return wagerSelected;
    }

    public String arenaName() {
        return arenaName;
    }

    public void arenaName(String arenaName) {
        this.arenaName = arenaName;
    }
}
