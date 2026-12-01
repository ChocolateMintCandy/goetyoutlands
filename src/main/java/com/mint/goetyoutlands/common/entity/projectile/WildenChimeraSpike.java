package com.mint.goetyoutlands.common.entity.projectile;

import com.hollingsworth.arsnouveau.common.entity.EntityChimeraProjectile;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.common.entity.WildenChimeraServant;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

public final class WildenChimeraSpike extends EntityChimeraProjectile {
    public WildenChimeraSpike(EntityType<EntityChimeraProjectile> type, Level level) { super(type, level); }

    @Override public EntityType<?> getType() { return ModEntities.WILDEN_CHIMERA_SPIKE.get(); }

    @Override protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity target && target.canBeHitByProjectile() && getOwner() instanceof WildenChimeraServant chimera
                && !chimera.isPassengerOfSameVehicle(target) && chimera.mayHit(target);
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide || !(hit.getEntity() instanceof LivingEntity target) || !canHitEntity(target)) return;
        WildenChimeraServant caster = (WildenChimeraServant)getOwner();
        if (target.hurt(damageSources().indirectMagic(this, caster), 7.5F)) {
            caster.setLastHurtMob(target);
            super.doPostHurtEffects(target);
            playSound(getDefaultHitGroundSoundEvent(), 1, 1);
        }
        discard();
    }
}
