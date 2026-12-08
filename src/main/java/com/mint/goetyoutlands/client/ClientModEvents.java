package com.mint.goetyoutlands.client;

import com.Polarice3.Goety.client.particles.AdditiveSpellParticle;
import com.Polarice3.Goety.client.particles.SummonTrailParticle;
import com.Polarice3.Goety.client.render.BlackguardRenderer;
import com.Polarice3.Goety.client.render.model.BlackguardModel;
import com.Polarice3.Goety.client.render.VanguardRenderer;
import com.Polarice3.Goety.client.render.model.VanguardModel;
import com.Polarice3.Goety.client.render.CuriosRenderer;
import com.Polarice3.Goety.client.render.WearRenderer;
import com.mint.goetyoutlands.Register.ModEntities;
import com.mint.goetyoutlands.Register.ModItems;
import com.mint.goetyoutlands.Register.ModParticles;
import com.mint.goetyoutlands.Register.goety_outlandsTab;
import com.mint.goetyoutlands.client.model.ArcaneBlackguardModel;
import com.mint.goetyoutlands.client.model.SpellweaverGarbsModel;
import com.mint.goetyoutlands.client.model.TenShadowsArmorModel;
import com.mint.goetyoutlands.client.renderer.TenShadowsArmorRenderer;
import com.mint.goetyoutlands.client.renderer.TenShadowsAfterimages;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import com.mint.goetyoutlands.client.renderer.OminousSoulBoltRenderer;
import com.mint.goetyoutlands.client.renderer.OutlandsChimeraRenderer;
import com.mint.goetyoutlands.client.renderer.OutlandsChimeraParticle;
import com.mint.goetyoutlands.client.renderer.SpellweaverStaffView;
import com.mint.goetyoutlands.client.model.ArchmageNecromancerModel;
import com.mint.goetyoutlands.client.model.IllagerNecromancerModel;
import com.mint.goetyoutlands.client.renderer.ArchmageNecromancerRenderer;
import com.mint.goetyoutlands.client.renderer.IllagerNecromancerRenderer;
import com.mint.goetyoutlands.client.renderer.WildenHunterServantRenderer;
import com.mint.goetyoutlands.client.renderer.WildenChimeraServantRenderer;
import com.hollingsworth.arsnouveau.client.renderer.entity.ChimeraProjectileRenderer;
import com.mint.goetyoutlands.client.renderer.WildenGuardianServantRenderer;
import com.mint.goetyoutlands.client.renderer.WildenStalkerServantRenderer;
import com.mint.goetyoutlands.client.screen.NecromancerConfigScreen;
import com.mint.goetyoutlands.common.entity.ArchmageNecromancerServant;
import com.mint.goetyoutlands.common.entity.RunicBlackguardServant;
import com.mint.goetyoutlands.common.entity.RunicVanguardServant;
import com.mint.goetyoutlands.common.entity.IllagerNecromancerServant;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;

import javax.annotation.Nullable;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = goety_outlands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private static final ResourceLocation ILLAGER_JAR_MODEL =
            ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "item/soul_jar_illager");
    private static final ResourceLocation ARCHMAGE_JAR_MODEL =
            ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "item/soul_jar_archmage");
    private static final ResourceLocation CIRCLET_ICON_MODEL =
            ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "item/spellweaver_circlet");
    private static final ModelResourceLocation GOETY_JAR_MODEL = new ModelResourceLocation("goety", "soul_jar", "inventory");

    @SubscribeEvent
    public static void registerConfigScreen(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ModList.get().getModContainerById(goety_outlands.MOD_ID).orElseThrow()
                .registerExtensionPoint(ConfigScreenFactory.class, () -> new ConfigScreenFactory(NecromancerConfigScreen::new)));
    }

    @SubscribeEvent
    public static void registerFocusModelProperty(FMLClientSetupEvent event) {
        if (!goety_outlands.hasArsNouveau()) return;
        event.enqueueWork(() -> ItemProperties.register(ModItems.INSCRIBED_FOCUS.get(),
                ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "scribed"),
                (stack, level, entity, seed) -> hasInscribedRecipe(stack) ? 1.0F : 0.0F));
    }

    private static boolean hasInscribedRecipe(ItemStack stack) {
        // The focus has one Ars spell slot. Read its saved glyphs without rebuilding a Spell each frame.
        CompoundTag caster = stack.getTagElement("ars_nouveau:caster");
        return caster != null && caster.get("spells") instanceof CompoundTag spells
                && spells.get("spell0") instanceof CompoundTag spell && spell.get("recipe") instanceof CompoundTag recipe
                && recipe.getInt("size") > 0 && !recipe.getString("part0").isEmpty();
    }

    @SubscribeEvent
    public static void registerGarbs(FMLClientSetupEvent event) {
        if (!goety_outlands.hasArsNouveau()) return;
        event.enqueueWork(() -> {
            CuriosRendererRegistry.register(ModItems.SPELLWEAVER_ROBE.get(), () -> new WearRenderer(
                    ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "textures/models/curios/spellweaver_robe.png"),
                    new HumanoidModel<>(CuriosRenderer.bakeLayer(SpellweaverGarbsModel.ROBE))));
            CuriosRendererRegistry.register(ModItems.SPELLWEAVER_CIRCLET.get(), () -> new WearRenderer(
                    ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "textures/models/curios/spellweaver_circlet.png"),
                    new HumanoidModel<>(CuriosRenderer.bakeLayer(SpellweaverGarbsModel.CIRCLET))));
        });
    }

    @SubscribeEvent
    public static void registerJarModel(ModelEvent.RegisterAdditional event) {
        event.register(ILLAGER_JAR_MODEL);
        if (goety_outlands.hasArsNouveau()) event.register(ARCHMAGE_JAR_MODEL);
        else event.register(CIRCLET_ICON_MODEL);
    }

    @SubscribeEvent
    public static void applyStaffModel(ModelEvent.ModifyBakingResult event) {
        if (goety_outlands.hasArsNouveau()) SpellweaverStaffView.wrap(event);
    }

    @SubscribeEvent
    public static void applyJarModel(ModelEvent.ModifyBakingResult event) {
        BakedModel illager = event.getModels().get(ILLAGER_JAR_MODEL);
        BakedModel archmage = goety_outlands.hasArsNouveau() ? event.getModels().get(ARCHMAGE_JAR_MODEL) : null;
        BakedModel circletIcon = goety_outlands.hasArsNouveau() ? null : event.getModels().get(CIRCLET_ICON_MODEL);
        BakedModel original = event.getModels().get(GOETY_JAR_MODEL);
        if (original == null) return;
        ItemOverrides overrides = new ItemOverrides() {
            @Override
            @Nullable
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                      @Nullable LivingEntity holder, int seed) {
                // Without Ars only the tab's cached icon stack gets this model, never a player's jar.
                if (circletIcon != null && stack == goety_outlandsTab.ITEMS.get().getIconItem()) return circletIcon;
                if (illager != null && IllagerNecromancerServant.isIllagerSoulJar(stack)) return illager;
                if (archmage != null && ArchmageNecromancerServant.isArchmageSoulJar(stack)) return archmage;
                return original.getOverrides().resolve(original, stack, level, holder, seed);
            }
        };
        event.getModels().put(GOETY_JAR_MODEL, new BakedModelWrapper<>(original) {
            @Override
            public ItemOverrides getOverrides() {
                return overrides;
            }
        });
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(IllagerNecromancerModel.LAYER_LOCATION, IllagerNecromancerModel::createBodyLayer);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            event.registerLayerDefinition(TenShadowsArmorModel.layer(type), () -> TenShadowsArmorModel.createLayer(type));
        }
        if (goety_outlands.hasArsNouveau()) {
            event.registerLayerDefinition(ArchmageNecromancerModel.LAYER_LOCATION, ArchmageNecromancerModel::createBodyLayer);
            event.registerLayerDefinition(ArcaneBlackguardModel.LAYER_LOCATION, ArcaneBlackguardModel::createBodyLayer);
            event.registerLayerDefinition(SpellweaverGarbsModel.ROBE, SpellweaverGarbsModel::robeLayer);
            event.registerLayerDefinition(SpellweaverGarbsModel.CIRCLET, SpellweaverGarbsModel::circletLayer);
        }
    }

    @SubscribeEvent
    public static void bakeTenShadowsArmor(EntityRenderersEvent.AddLayers event) {
        TenShadowsArmorRenderer.INSTANCE.bake(event.getEntityModels());
        TenShadowsAfterimages.addPlayerLayers(event);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHADOW_EMERGENCE.get(), com.mint.goetyoutlands.client.renderer.shadow.ShadowEmergeRenderer::new);
        event.registerEntityRenderer(ModEntities.OUTLANDS_CHIMERA.get(), OutlandsChimeraRenderer::new);
        event.registerEntityRenderer(ModEntities.OUTLANDS_CHIMERA_BOLT.get(), OutlandsChimeraRenderer.Bolt::new);
        event.registerEntityRenderer(ModEntities.OUTLANDS_CHIMERA_MISSILE.get(), OutlandsChimeraRenderer.Missile::new);
        event.registerEntityRenderer(ModEntities.ILLAGER_NECROMANCER_SERVANT.get(), IllagerNecromancerRenderer::new);
        if (goety_outlands.hasArsNouveau()) {
            event.registerEntityRenderer(ModEntities.ARCHMAGE_NECROMANCER_SERVANT.get(), ArchmageNecromancerRenderer::new);
            event.registerEntityRenderer(ModEntities.RUNIC_BLACKGUARD_SERVANT.get(), RunicPreviewRenderer::new);
            event.registerEntityRenderer(ModEntities.RUNIC_VANGUARD_SERVANT.get(), RunicVanguardRenderer::new);
            WildenRendering.register(event);
        }
        event.registerEntityRenderer(ModEntities.OMINOUS_SOUL_BOLT.get(), OminousSoulBoltRenderer::new);
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.MECH_ARM_WAVE.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.ARM));
        event.registerSpriteSet(ModParticles.MECH_QUAD_WAVE.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.QUAD));
        event.registerSpriteSet(ModParticles.MECH_CHIP.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.CHIP));
        event.registerSpriteSet(ModParticles.MECH_ENERGY_IMPACT.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.ENERGY));
        event.registerSpriteSet(ModParticles.MECH_MISSILE_RING.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.MISSILE_RING));
        event.registerSpriteSet(ModParticles.MECH_MISSILE_SHARDS.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.MISSILE_SHARDS));
        event.registerSpriteSet(ModParticles.MECH_MISSILE_FLASH.get(), s -> OutlandsChimeraParticle.provider(s, OutlandsChimeraParticle.Kind.MISSILE_FLASH));
        event.registerSpriteSet(ModParticles.SOUL_BOLT_TRAIL.get(), SummonTrailParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_BOLT_IMPACT.get(), AdditiveSpellParticle.AlphaProvider::new);
    }

    // All attunements share the exported rig and rush clip; only their textures differ.
    private static final class RunicPreviewRenderer extends BlackguardRenderer<RunicBlackguardServant> {
        private static final ResourceLocation[] TEXTURES = new ResourceLocation[5];
        private static final RenderType[] GLOWS = new RenderType[5];

        static {
            String[] suffixes = {"", "_water", "_fire", "_earth", "_air"};
            for (int i = 0; i < suffixes.length; i++) {
                String path = "textures/entity/ars_blackguard" + suffixes[i];
                TEXTURES[i] = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, path + ".png");
                GLOWS[i] = RenderType.entityTranslucentEmissive(ResourceLocation.fromNamespaceAndPath(
                        goety_outlands.MOD_ID, path + "_glow.png"));
            }
        }

        RunicPreviewRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new ArcaneBlackguardModel(context.bakeLayer(ArcaneBlackguardModel.LAYER_LOCATION));
            addLayer(new RenderLayer<RunicBlackguardServant, BlackguardModel<RunicBlackguardServant>>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, RunicBlackguardServant mob,
                                   float stride, float amount, float partialTicks, float age, float yaw, float pitch) {
                    if (!isBodyVisible(mob)) return;
                    // Reuse the parent's sampled pose, including broken-shield visibility.
                    getParentModel().renderToBuffer(pose, buffers.getBuffer(GLOWS[attunementIndex(mob)]), LightTexture.FULL_BRIGHT,
                            OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
                }
            });
        }

        private static int attunementIndex(RunicBlackguardServant mob) {
            if (mob.isWaterAttuned()) return 1;
            if (mob.isFireAttuned()) return 2;
            if (mob.isEarthAttuned()) return 3;
            if (mob.isAirAttuned()) return 4;
            return 0;
        }

        @Override
        public ResourceLocation getTextureLocation(RunicBlackguardServant mob) {
            return TEXTURES[attunementIndex(mob)];
        }
    }

    // The five Blockbench exports share Goety's Vanguard geometry, UVs and pivots.
    private static final class RunicVanguardRenderer extends VanguardRenderer<RunicVanguardServant> {
        private record Skin(ResourceLocation base, RenderType glow) {
            static Skin of(String suffix) {
                String path = "textures/entity/ars_vanguard" + suffix;
                return new Skin(ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, path + ".png"),
                        RenderType.entityTranslucentEmissive(ResourceLocation.fromNamespaceAndPath(
                                goety_outlands.MOD_ID, path + "_glow.png")));
            }
        }

        private static final java.util.Map<String, Skin> SKINS = java.util.Map.of(
                "none", Skin.of(""), "water", Skin.of("_water"), "fire", Skin.of("_fire"),
                "earth", Skin.of("_earth"), "air", Skin.of("_air"));

        private static final RenderType ECHO = RenderType.entityTranslucentEmissive(
                ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png"), false);
        private final ModelPart body, shoulders, arm, glaive, bits;
        private PoseStack.Pose entityFrame;

        RunicVanguardRenderer(EntityRendererProvider.Context context) {
            super(context);
            body = model.root().getChild("body");
            shoulders = body.getChild("shoulders");
            arm = shoulders.getChild("left_arm");
            glaive = arm.getChild("glaive");
            bits = glaive.getChild("bits");
            addLayer(new RenderLayer<RunicVanguardServant, VanguardModel<RunicVanguardServant>>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, RunicVanguardServant mob,
                                   float stride, float amount, float partialTicks, float age, float yaw, float pitch) {
                    if (!isBodyVisible(mob)) return;
                    getParentModel().renderToBuffer(pose, buffers.getBuffer(SKINS.get(mob.getAttunement()).glow()),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
                    if (mob.getThrust() != null && entityFrame != null && mob.isAlive())
                        renderThrust(mob, mob.getThrust(), partialTicks, pose, buffers);
                }
            });
        }

        @Override
        public void render(RunicVanguardServant mob, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            PoseStack.Pose previous = entityFrame;
            entityFrame = pose.last(); // Before the living renderer rotates and flips the model space.
            try { super.render(mob, yaw, partial, pose, buffers, light); }
            finally { entityFrame = previous; }
        }

        private void renderThrust(RunicVanguardServant mob, RunicVanguardServant.Thrust thrust, float partial,
                                  PoseStack pose, MultiBufferSource buffers) {
            float age = (mob.level().getGameTime() - thrust.start()) + partial;
            float glow = thrust.reach() < 0 ? Math.min(1, Math.max(0, age / RunicVanguardServant.IMPACT_TICK))
                    : Math.min(1, 1 - (age - RunicVanguardServant.IMPACT_TICK) / 8);
            if (glow <= 0) return;
            pose.pushPose();
            try {
                model.root().translateAndRotate(pose); body.translateAndRotate(pose);
                shoulders.translateAndRotate(pose); arm.translateAndRotate(pose);
                glaive.translateAndRotate(pose); bits.translateAndRotate(pose);
                // The forward corner of the new blade, measured on the exported Goety rig.
                Vector3f tip = new Matrix4f(entityFrame.pose()).invert().mul(pose.last().pose())
                        .transformPosition(new Vector3f(0.5F / 16, -17F / 16, -1));
                pose.last().pose().set(entityFrame.pose());
                pose.last().normal().set(entityFrame.normal());
                VertexConsumer out = buffers.getBuffer(ECHO);
                Vector3f right = entityRenderDispatcher.cameraOrientation().transform(new Vector3f(1, 0, 0));
                Vector3f up = entityRenderDispatcher.cameraOrientation().transform(new Vector3f(0, 1, 0));
                float radius = 0.015F + glow * 0.075F;
                quad(pose, out, new Vector3f(tip).fma(-radius, right), new Vector3f(tip).fma(radius, up),
                        new Vector3f(tip).fma(radius, right), new Vector3f(tip).fma(-radius, up), glow * 0.85F);
                if (thrust.reach() <= 0) return;
                Vec3 dir = thrust.direction();
                Vec3 origin = thrust.origin().subtract(mob.getPosition(partial));
                Vector3f end = origin.add(dir.scale(thrust.reach())).toVector3f();
                Vector3f delta = new Vector3f(end).sub(tip);
                if (delta.dot(dir.toVector3f()) <= 0) return; // A new obstruction may be closer than the real blade.
                Vector3f normal = new Vector3f(right).cross(up);
                Vector3f edge = new Vector3f(delta).cross(normal);
                if (edge.lengthSquared() < 1.0e-6F) edge.set(right);
                edge.normalize(0.012F);
                quad(pose, out, new Vector3f(tip).sub(edge), new Vector3f(tip).add(edge),
                        new Vector3f(end).add(edge), new Vector3f(end).sub(edge), glow * 0.40F);
                if (thrust.reach() < 2.75) return; // Not enough space for a second full-size glaive.
                pose.translate(end.x, end.y, end.z);
                pose.mulPose(Axis.YP.rotation((float)Math.atan2(dir.x, dir.z)));
                pose.mulPose(Axis.XP.rotation((float)(-Math.asin(dir.y) - Math.PI * 0.75)));
                // bits.render applies its (-0.5, -4, -4) pivot before drawing the blade.
                pose.translate(0, 21.0 / 16, 20.0 / 16);
                bits.render(pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0.81F, 0.64F, 1, 0.58F * glow);
            } finally { pose.popPose(); }
        }

        private static void quad(PoseStack pose, VertexConsumer out, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float alpha) {
            vertex(pose, out, a, alpha); vertex(pose, out, b, alpha); vertex(pose, out, c, alpha); vertex(pose, out, d, alpha);
        }

        private static void vertex(PoseStack pose, VertexConsumer out, Vector3f p, float alpha) {
            out.vertex(pose.last().pose(), p.x, p.y, p.z).color(0.86F, 0.72F, 1, alpha).uv(0.5F, 0.5F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(pose.last().normal(), 0, 1, 0).endVertex();
        }

        @Override
        public ResourceLocation getTextureLocation(RunicVanguardServant mob) {
            return SKINS.get(mob.getAttunement()).base();
        }
    }

    // Keep the Ars/GeckoLib renderer factory out of the always-loaded event subscriber.
    private static final class WildenRendering {
        private static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.WILDEN_CHIMERA_SERVANT.get(), WildenChimeraServantRenderer::new);
            event.registerEntityRenderer(ModEntities.WILDEN_CHIMERA_SPIKE.get(), ChimeraProjectileRenderer::new);
            event.registerEntityRenderer(ModEntities.WILDEN_HUNTER_SERVANT.get(), WildenHunterServantRenderer::new);
            event.registerEntityRenderer(ModEntities.WILDEN_STALKER_SERVANT.get(), WildenStalkerServantRenderer::new);
            event.registerEntityRenderer(ModEntities.WILDEN_GUARDIAN_SERVANT.get(), WildenGuardianServantRenderer::new);
            event.registerEntityRenderer(ModEntities.WILDEN_GUARDIAN_SPIKE.get(), ChimeraProjectileRenderer::new);
        }
    }

    private ClientModEvents() { }
}
