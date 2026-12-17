package com.mint.goetyoutlands;

import net.minecraftforge.common.ForgeConfigSpec;

public class Config
{
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final String NECROMANCERS_KEY = "config.goety_outlands.necromancers";
    public static final NecromancerSettings ILLAGER_NECROMANCER;
    public static final NecromancerSettings ARCHMAGE_NECROMANCER;
    static {
        BUILDER.translation(NECROMANCERS_KEY).push("necromancers");
        ILLAGER_NECROMANCER = new NecromancerSettings("illager", 220.0D, 4.0D, 2);
        ARCHMAGE_NECROMANCER = new NecromancerSettings("archmage", 220.0D, 5.0D, 2);
        BUILDER.pop();
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    public static final class NecromancerSettings {
        public final String translationKey;
        public final ForgeConfigSpec.DoubleValue baseHealth;
        public final ForgeConfigSpec.DoubleValue baseAttackDamage;
        public final ForgeConfigSpec.IntValue summonLimit;

        private NecromancerSettings(String group, double health, double damage, int limit) {
            translationKey = NECROMANCERS_KEY + "." + group;
            BUILDER.translation(translationKey).push(group);
            baseHealth = BUILDER.comment("Level 0 max health. Levels 1 and 2 use 1.25x and 2.5x this value. Default: " + health)
                    .translation(NECROMANCERS_KEY + ".baseHealth").defineInRange("baseHealth", health, 1.0D, 1024.0D);
            baseAttackDamage = BUILDER.comment("Base damage per normal projectile, before rank and other bonuses. Default: " + damage)
                    .translation(NECROMANCERS_KEY + ".baseAttackDamage").defineInRange("baseAttackDamage", damage, 1.0D, 2048.0D);
            summonLimit = BUILDER.comment("Maximum servants of this type per player. Lowering this does not remove existing servants. Default: " + limit)
                    .translation(NECROMANCERS_KEY + ".summonLimit").defineInRange("summonLimit", limit, 1, Integer.MAX_VALUE);
            BUILDER.pop();
        }

        public double maxHealthForLevel(int rank) {
            return baseHealth.get() * Math.max(1.0D, rank * 1.25D);
        }
    }
}
