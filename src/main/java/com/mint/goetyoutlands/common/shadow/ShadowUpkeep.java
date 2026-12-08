package com.mint.goetyoutlands.common.shadow;

import com.Polarice3.Goety.utils.SEHelper;
import com.mint.goetyoutlands.common.data.ShadowRosterData;
import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerPlayer;

/** One billing clock per wearer. Entrances and withdrawal visuals are never charged. */
final class ShadowUpkeep {
    private static final int SOULS_PER_FIGHTER = 2;
    private long chargeAt = -1;

    static int capacity(ServerPlayer owner) {
        int souls = Math.max(0, SEHelper.getSoulAmountInt(owner));
        return Math.min(ShadowRosterData.MAX_SELECTED, souls / SOULS_PER_FIGHTER);
    }

    void admitted(long now) {
        if (chargeAt < 0) chargeAt = now + SharedConstants.TICKS_PER_SECOND;
    }

    int settle(ServerPlayer owner, long now, int active) {
        if (active == 0) {
            chargeAt = -1;
            return 0;
        }
        if (now < chargeAt) return active;
        chargeAt = now + SharedConstants.TICKS_PER_SECOND;
        int keep = Math.min(active, capacity(owner));
        // Use the host's active SE or totem and its normal loss notification, but not the armor's wand discount.
        if (keep > 0) SEHelper.decreaseSoulsNoDiscount(owner, keep * SOULS_PER_FIGHTER);
        return keep;
    }
}
