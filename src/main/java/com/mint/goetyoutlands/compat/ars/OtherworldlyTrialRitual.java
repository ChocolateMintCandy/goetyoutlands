package com.mint.goetyoutlands.compat.ars;

import com.hollingsworth.arsnouveau.api.registry.RitualRegistry;
import com.hollingsworth.arsnouveau.api.ritual.AbstractRitual;
import com.hollingsworth.arsnouveau.common.block.tile.RitualBrazierTile;
import com.hollingsworth.arsnouveau.common.entity.WildenChimera;
import com.hollingsworth.arsnouveau.common.items.RitualTablet;
import com.hollingsworth.arsnouveau.setup.registry.ItemsRegistry;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

public final class OtherworldlyTrialRitual extends AbstractRitual {
    private static final int TICKS_PER_STAGE = 20;
    private static final int SOURCE_PER_STAGE = 125;
    public static final int DURATION_TICKS = 8 * TICKS_PER_STAGE;
    private BlockPos effectPos;

    public static Item createTablet() {
        return new RitualTablet(new OtherworldlyTrialRitual());
    }

    public static void register() {
        // Forge already owns this tablet; publish it to Ars before its queued common setup work.
        RitualTablet tablet = (RitualTablet) ModItems.OTHERWORLDLY_TRIAL_TABLET.get();
        RitualRegistry.registerRitual(tablet.ritual);
        RitualRegistry.getRitualItemMap().put(tablet.ritual.getRegistryName(), tablet);
    }

    @Override public ResourceLocation getRegistryName() {
        return ModItems.OTHERWORLDLY_TRIAL_TABLET.getId();
    }

    @Override public String getName() {
        return Component.translatable(ModItems.OTHERWORLDLY_TRIAL_TABLET.get().getDescriptionId()).getString();
    }

    private boolean hasTribute() {
        return didConsumeItem(ItemsRegistry.WILDEN_TRIBUTE);
    }

    @Override public boolean canConsumeItem(ItemStack stack) {
        return !isDone() && !isRunning() && stack.is(ItemsRegistry.WILDEN_TRIBUTE.get()) && !hasTribute();
    }

    @Override public boolean canStart(@Nullable Player player) {
        return !isDone() && !isRunning() && hasTribute();
    }

    @Override public int getSourceCost() {
        return SOURCE_PER_STAGE;
    }

    @Override public boolean consumesSource() {
        // The brazier ticks on both sides. Only the server may withdraw Source.
        return getWorld() == null || !getWorld().isClientSide;
    }

    @Override public void onStart(@Nullable Player player) {
        if (!(getWorld() instanceof ServerLevel) || !canStart(player)) return;
        super.onStart(player);
        requestStage();
    }

    private void requestStage() {
        setNeedsSource(true);
        tile.setChanged();
    }

    @Override public void read(CompoundTag tag) {
        super.read(tag);
        // A started save from the instant, free version has not paid for its first stage.
        if (isRunning() && getProgress() == 0) getContext().needsSourceToRun = true;
    }

    @Override public void tryTick(RitualBrazierTile destination) {
        if (destination == null || needsSourceNow()) return;
        // Relays move the effect, not the paying brazier or the block entity that saves/syncs progress.
        effectPos = destination.getBlockPos();
        super.tryTick(tile);
    }

    @Override protected void tick() {
        var world = getWorld();
        if (!(world instanceof ServerLevel level)) {
            if (world != null) WildenChimera.spawnPhaseParticles(effectPos.above(), world, 1);
            return;
        }

        incrementProgress();
        int elapsed = getProgress();
        if (elapsed >= DURATION_TICKS) {
            setFinished();
            tile.updateBlock();
            if (hasTribute()) ModEntities.OUTLANDS_CHIMERA.get().spawn(level, effectPos.above(), MobSpawnType.TRIGGERED);
        } else if (elapsed % TICKS_PER_STAGE == 0) {
            requestStage();
        } else if (elapsed % 5 == 0) {
            tile.updateBlock(); // HUD snapshots; do not send the entire tile every tick.
        } else {
            tile.setChanged();
        }
    }
}
