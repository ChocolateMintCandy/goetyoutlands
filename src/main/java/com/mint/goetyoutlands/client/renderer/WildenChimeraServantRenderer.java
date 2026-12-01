package com.mint.goetyoutlands.client.renderer;

import com.hollingsworth.arsnouveau.client.renderer.entity.GenericRenderer;
import com.mint.goetyoutlands.client.model.WildenChimeraServantModel;
import com.mint.goetyoutlands.common.entity.WildenChimeraServant;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class WildenChimeraServantRenderer extends GenericRenderer<WildenChimeraServant> {
    public WildenChimeraServantRenderer(EntityRendererProvider.Context context) { super(context, new WildenChimeraServantModel()); }
}
