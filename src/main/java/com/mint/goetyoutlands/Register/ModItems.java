package com.mint.goetyoutlands.Register;

import com.Polarice3.Goety.common.items.ServantSpawnEggItem;
import com.Polarice3.Goety.common.items.curios.SingleStackItem;
import com.Polarice3.Goety.common.items.magic.DarkStaff;
import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.mint.goetyoutlands.common.item.SpellweaverGarb;
import com.mint.goetyoutlands.common.item.SpellweaverStaff;
import com.mint.goetyoutlands.common.item.TenShadowsArmorItem;
import com.mint.goetyoutlands.common.magic.WildenGuardianSpell;
import com.mint.goetyoutlands.common.magic.WildenHuntSpell;
import com.mint.goetyoutlands.common.magic.WildenStalkerSpell;
import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, goety_outlands.MOD_ID);
    public static final DeferredRegister<Item> ARS_ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, goety_outlands.MOD_ID);

    public static final RegistryObject<ForgeSpawnEggItem> OUTLANDS_CHIMERA_SPAWN_EGG =
            ITEMS.register("outlands_chimera_spawn_egg", () -> new ForgeSpawnEggItem(
                    ModEntities.OUTLANDS_CHIMERA, 0x1E202B, 0xD685FF, new Item.Properties()));

    public static final RegistryObject<Item> CHIMERA_CORE =
            ITEMS.register("chimera_core", () -> new Item(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> OUTLANDS_SHARD =
            ITEMS.register("outlands_shard", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> SHADOWBOUND_INGOT =
            ITEMS.register("shadowbound_ingot", () -> new Item(new Item.Properties()));

    public static final RegistryObject<ArmorItem> TEN_SHADOWS_HELMET = tenShadowsArmor(ArmorItem.Type.HELMET);
    public static final RegistryObject<ArmorItem> TEN_SHADOWS_CHESTPLATE = tenShadowsArmor(ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<ArmorItem> TEN_SHADOWS_LEGGINGS = tenShadowsArmor(ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<ArmorItem> TEN_SHADOWS_BOOTS = tenShadowsArmor(ArmorItem.Type.BOOTS);

    public static final RegistryObject<ServantSpawnEggItem> ILLAGER_NECROMANCER_SERVANT_SPAWN_EGG =
            ITEMS.register("illager_necromancer_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.ILLAGER_NECROMANCER_SERVANT, 0x808080, 0x404040, new Item.Properties()));

    public static final RegistryObject<ServantSpawnEggItem> ARCHMAGE_NECROMANCER_SERVANT_SPAWN_EGG =
            ARS_ITEMS.register("archmage_necromancer_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.ARCHMAGE_NECROMANCER_SERVANT, 0x352047, 0xD7AD49, new Item.Properties()));

    public static final RegistryObject<ServantSpawnEggItem> WILDEN_HUNTER_SERVANT_SPAWN_EGG =
            ARS_ITEMS.register("wilden_hunter_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.WILDEN_HUNTER_SERVANT, 0xFDFDFD, 0xCAA97F, new Item.Properties()));

    public static final RegistryObject<ServantSpawnEggItem> WILDEN_STALKER_SERVANT_SPAWN_EGG =
            ARS_ITEMS.register("wilden_stalker_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.WILDEN_STALKER_SERVANT, 0x9B650C, 0xEF1818, new Item.Properties()));

    public static final RegistryObject<ServantSpawnEggItem> WILDEN_GUARDIAN_SERVANT_SPAWN_EGG =
            ARS_ITEMS.register("wilden_guardian_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.WILDEN_GUARDIAN_SERVANT, 0xFFFFFF, 0xFF9E00, new Item.Properties()));

    public static final RegistryObject<ServantSpawnEggItem> WILDEN_CHIMERA_SERVANT_SPAWN_EGG =
            ARS_ITEMS.register("wilden_chimera_servant_spawn_egg", () -> new ServantSpawnEggItem(
                    ModEntities.WILDEN_CHIMERA_SERVANT, 0xC9C7BE, 0x304C40, new Item.Properties()));

    public static final RegistryObject<Item> OTHERWORLDLY_TRIAL_TABLET =
            ARS_ITEMS.register("ritual_otherworldly_trial", () -> com.mint.goetyoutlands.compat.ars.OtherworldlyTrialRitual.createTablet());

    public static final RegistryObject<Item> CHIMERA_SOUL_RELIC =
            ARS_ITEMS.register("chimera_soul_relic", () -> ArsChimeraRelic.create());

    public static final RegistryObject<DarkStaff> SPELLWEAVER_STAFF =
            ARS_ITEMS.register("spellweaver_staff", () -> ArsStaff.create());
    public static final RegistryObject<SingleStackItem> SPELLWEAVER_ROBE =
            ARS_ITEMS.register("spellweaver_robe", SpellweaverGarb::new);
    public static final RegistryObject<SingleStackItem> SPELLWEAVER_CIRCLET =
            ARS_ITEMS.register("spellweaver_circlet", SpellweaverGarb::new);

    public static final RegistryObject<MagicFocus> WILDEN_HUNT_FOCUS =
            ARS_ITEMS.register("wilden_hunt_focus", () -> new MagicFocus(new WildenHuntSpell()));

    public static final RegistryObject<MagicFocus> WILDEN_STALKER_FOCUS =
            ARS_ITEMS.register("wilden_stalker_focus", () -> new MagicFocus(new WildenStalkerSpell()));

    public static final RegistryObject<MagicFocus> WILDEN_GUARDIAN_FOCUS =
            ARS_ITEMS.register("wilden_guardian_focus", () -> new MagicFocus(new WildenGuardianSpell()));

    public static final RegistryObject<MagicFocus> INSCRIBED_FOCUS =
            ARS_ITEMS.register("inscribed_focus", () -> ArsFocus.create());

    private static RegistryObject<ArmorItem> tenShadowsArmor(ArmorItem.Type type) {
        return ITEMS.register("ten_shadows_" + type.getName(),
                () -> new TenShadowsArmorItem(TenShadowsArmorMaterial.INSTANCE, type, new Item.Properties()));
    }

    private static final class ArsChimeraRelic {
        static Item create() { return new com.mint.goetyoutlands.common.item.ChimeraSoulRelic(); }
    }

    private static final class ArsFocus {
        static MagicFocus create() { return new com.mint.goetyoutlands.compat.ars.InscribedFocus(); }
    }

    // Do not resolve the GeckoLib-backed item when Ars is absent.
    private static final class ArsStaff {
        static DarkStaff create() { return new SpellweaverStaff(); }
    }

    private ModItems() { }
}
