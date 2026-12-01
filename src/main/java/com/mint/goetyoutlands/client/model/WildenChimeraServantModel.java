package com.mint.goetyoutlands.client.model;

import com.hollingsworth.arsnouveau.client.renderer.entity.WildenChimeraModel;
import com.mint.goetyoutlands.common.entity.WildenChimeraServant;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public final class WildenChimeraServantModel extends GeoModel<WildenChimeraServant> {
    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "textures/entity/wilden_chimera.png");
    @Override public ResourceLocation getModelResource(WildenChimeraServant mob) { return WildenChimeraModel.NORMAL_MODEL; }
    @Override public ResourceLocation getTextureResource(WildenChimeraServant mob) { return SKIN; }
    @Override public ResourceLocation getAnimationResource(WildenChimeraServant mob) { return WildenChimeraModel.ANIMATIONS; }

    @Override public void setCustomAnimations(WildenChimeraServant mob, long id, AnimationState<WildenChimeraServant> state) {
        super.setCustomAnimations(mob, id, state);
        var head = getAnimationProcessor().getBone("head");
        var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        boolean wings = mob.hasPart(WildenChimeraServant.WINGS), spread = wings && mob.wingsSpread();
        if (head != null && look != null && !spread) {
            head.setRotY(look.netHeadYaw() * .012453292F);
            head.setRotX(look.headPitch() * .037453292F);
        }
        show("wings_folded", wings && !spread);
        show("wings_extended_right", spread); show("wings_extended_left", spread);
        show("wings_extended_right2", spread); show("wings_extended_left2", spread);
        boolean spikes = mob.hasPart(WildenChimeraServant.SPIKES);
        show("spikes_extended", spikes && mob.spikesSpread()); show("spikes_retracted", spikes && !mob.spikesSpread());
        show("fins", spikes); show("horns", mob.hasPart(WildenChimeraServant.HORNS));
    }
    private void show(String name, boolean visible) {
        var bone = getAnimationProcessor().getBone(name);
        if (bone != null) bone.setHidden(!visible);
    }
}
