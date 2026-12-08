package com.mint.goetyoutlands.client.model;

import com.mint.goetyoutlands.Register.TenShadowsWheelSync;
import com.mint.goetyoutlands.common.shadow.ShadowBinding;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.ApiStatus;

/** animation.wheel_adapt, from the armor's Blockbench timeline (one shot). */
@ApiStatus.Internal
@OnlyIn(Dist.CLIENT)
public final class TenShadowsWheelAnimation {
    private static final float[] TIME = {0, .08F, .28F, .42F, .55F, .65F};
    private static final float[] TURN = {0, -4, 49, 43.5F, 45, 45};
    private static final float[] LIFT = {0, -.15F, .45F, .08F, 0, 0};
    private final ModelPart mount, wheel;

    public TenShadowsWheelAnimation(ModelPart head) {
        mount = head.getChild("adaptation_wheel_mount");
        wheel = mount.getChild("adaptation_wheel");
    }

    public void pose(LivingEntity wearer, float partial) {
        // The helmet rig is shared by all rendered entities, including stands and inventory previews.
        mount.resetPose();
        wheel.resetPose();
        if (!(wearer instanceof Player player) || !ShadowBinding.available(player)) return;
        var attr = player.getAttribute(TenShadowsWheelSync.WHEEL.get());
        if (attr == null) return;
        float turn = 45F * TenShadowsWheelSync.restSteps(attr), lift = 0;
        long now = player.level().getGameTime();
        for (var m : attr.getModifiers(AttributeModifier.Operation.ADDITION)) {
            if (m.getId().getMostSignificantBits() != TenShadowsWheelSync.PULSE_DOMAIN) continue;
            long elapsed = now - m.getId().getLeastSignificantBits();
            if (elapsed >= TenShadowsWheelSync.DURATION) continue;
            float t = Math.max(0F, elapsed + partial) / SharedConstants.TICKS_PER_SECOND;
            turn += (sample(TURN, t) - 45F) * (int)m.getAmount();
            float y = sample(LIFT, t);
            if (Math.abs(y) > Math.abs(lift)) lift = y; // Simultaneous hits turn further, not higher.
        }
        wheel.yRot += turn * Mth.DEG_TO_RAD;
        mount.y -= lift; // Java model Y grows downward (Blockbench posVec convention).
    }

    private static float sample(float[] values, float t) {
        int last = TIME.length - 1;
        if (t >= TIME[last]) return values[last];
        int i = 0;
        while (t > TIME[i + 1]) i++;
        float u = (t - TIME[i]) / (TIME[i + 1] - TIME[i]);
        if (i + 1 == last) return Mth.lerp(u, values[i], values[last]);
        return Mth.catmullrom(u, values[Math.max(i - 1, 0)], values[i], values[i + 1], values[i + 2]);
    }
}
