package com.mint.goetyoutlands.api.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * One press of the shared armor ability mapping, posted to the client Forge event bus.
 * A handler whose equipment applies cancels the event when it handles the press. Leave it
 * uncanceled otherwise. Gameplay effects and permission checks still belong on the server.
 */
@OnlyIn(Dist.CLIENT)
@Cancelable
public final class ArmorAbilityKeyEvent extends Event {
    private final LocalPlayer player;
    private final boolean sneaking;

    public ArmorAbilityKeyEvent(LocalPlayer player, boolean sneaking) {
        this.player = player;
        this.sneaking = sneaking;
    }

    public LocalPlayer player() { return player; }
    public boolean sneaking() { return sneaking; }
}
