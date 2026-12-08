package com.mint.goetyoutlands.compat.ars;

import com.Polarice3.Goety.config.SpellConfig;
import com.Polarice3.Goety.utils.WandUtil;
import com.hollingsworth.arsnouveau.api.event.EffectResolveEvent;
import com.hollingsworth.arsnouveau.api.spell.SpellStats;
import com.hollingsworth.arsnouveau.common.items.SpellBook;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAccelerate;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectBurst;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectFangs;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectLinger;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SchoolBiting {
    private static final String AREA_CHILD_DEPTH = "goety_outlands:biting_area_child_depth";

    private SchoolBiting() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void resolveFangs(EffectResolveEvent.Pre event) {
        EffectFangs fangs = EffectFangs.INSTANCE;
        if (!(event.world instanceof ServerLevel level) || !(event.shooter instanceof ServerPlayer caster)
                || !(event.context.getCasterTool().getItem() instanceof SpellBook) || !fangs.isRealPlayer(caster)
                || !GoetySchoolGlyphs.ILL.isEnabled()) return;

        boolean areaHit = trackAreaSelection(event);
        if (event.resolveEffect != fangs || !event.spellStats.hasBuff(GoetySchoolGlyphs.ILL)) return;
        HitResult hit = event.rayTraceResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) return;
        boolean hitCaster = hit instanceof EntityHitResult entityHit && entityHit.getEntity() == caster;
        if (!areaHit && event.spell.getCastMethod() != (hitCaster ? MethodSelf.INSTANCE : MethodTouch.INSTANCE)) return;

        event.setCanceled(true); // Replace only these fangs; Ars keeps the original hit for the suffix.
        if (!caster.isAlive() || caster.serverLevel() != level) return;
        SpellStats stats = event.spellStats;
        double baseDamage = SpellConfig.FangDamage.get().floatValue() * WandUtil.damageMultiply();
        int bonus = (int) Math.max(-baseDamage, fangs.AMP_VALUE.get() * stats.getAmpMultiplier());
        double time = stats.getDurationMultiplier();
        int speed = 1 + stats.getBuffCount(AugmentAccelerate.INSTANCE);
        float facing = (caster.getYHeadRot() + 90.0F) * Mth.DEG_TO_RAD;
        if (hitCaster) {
            ring(caster, 5, 1.5D, facing, warmup(0, time, speed), bonus);
            ring(caster, 8, 2.5D, facing + Mth.TWO_PI / 5, warmup(3, time, speed), bonus);
            return;
        }

        Vec3 target = hit.getLocation(); // Use the resolved point even after a delay; do not ray trace again.
        double dx = target.x - caster.getX(), dz = target.z - caster.getZ();
        float angle = dx == 0 && dz == 0 ? facing : (float) Mth.atan2(dz, dx);
        double low = Math.max(level.getMinBuildHeight(), Math.min(caster.getY(), target.y));
        double high = Math.min(level.getMaxBuildHeight() - 1, Math.max(caster.getY(), target.y) + 1);
        for (int i = 0; i < 16; i++) {
            spawn(caster, angle, 1.25D * (i + 1), low, high, warmup(i, time, speed), bonus);
        }
    }

    private static boolean trackAreaSelection(EffectResolveEvent.Pre event) {
        var context = event.context;
        boolean selects = event.resolveEffect == EffectBurst.INSTANCE || event.resolveEffect == EffectLinger.INSTANCE;
        int childDepth = context.tag.getInt(AREA_CHILD_DEPTH);
        if (childDepth == 0 && (!selects || !event.spell.recipe.contains(EffectFangs.INSTANCE)
                || !event.spell.recipe.contains(GoetySchoolGlyphs.ILL))) return false;

        // Ars copies the tag into each child. Reset can move the parent's cursor before a child ever runs.
        int depth = 0;
        for (var parent = context.getPreviousContext(); parent != null; parent = parent.getPreviousContext()) depth++;
        if (childDepth > 0 && depth >= childDepth) return true;
        if (selects) context.tag.putInt(AREA_CHILD_DEPTH, depth + 1);
        else context.tag.remove(AREA_CHILD_DEPTH); // The selector's own continuation is not an area hit.
        return false;
    }

    private static int warmup(int base, double time, int speed) {
        // Goety bites when the decremented timer hits -8. Don't shorten past the bite itself.
        return Math.max(-7, (int) ((base + time) / speed));
    }

    private static void ring(ServerPlayer caster, int count, double radius, float startAngle, int warmup, int bonus) {
        for (int i = 0; i < count; i++) {
            spawn(caster, startAngle + Mth.TWO_PI * i / count, radius, caster.getY(), caster.getY() + 1, warmup, bonus);
        }
    }

    private static void spawn(ServerPlayer caster, float angle, double distance, double low, double high, int warmup, int bonus) {
        double x = caster.getX() + Mth.cos(angle) * distance;
        double z = caster.getZ() + Mth.sin(angle) * distance;
        ServerLevel level = caster.serverLevel();
        BlockPos column = BlockPos.containing(x, caster.getY(), z);
        if (!level.isInWorldBounds(column) || !level.getWorldBorder().isWithinBounds(column) || !level.hasChunkAt(column)) return;
        // Let Goety find support and own the bite. Shorter overloads can borrow enchantments from an offhand focus.
        WandUtil.spawnFangs(caster, x, z, low, high, angle, warmup, bonus, 0, false, 0);
    }
}
