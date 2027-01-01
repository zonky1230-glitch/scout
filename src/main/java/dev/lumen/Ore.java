package dev.lumen;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

import java.util.HashMap;
import java.util.Map;

public enum Ore {
    DIAMOND("Diamond", 0x33E6E0, true, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
    DEBRIS("Ancient debris", 0xC2703D, true, Blocks.ANCIENT_DEBRIS),
    EMERALD("Emerald", 0x2BE36B, false, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
    GOLD("Gold", 0xFFD23F, false, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE),
    IRON("Iron", 0xE0B394, false, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
    REDSTONE("Redstone", 0xFF3B3B, false, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
    LAPIS("Lapis", 0x3D6BFF, false, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
    COPPER("Copper", 0xE9804D, false, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
    COAL("Coal", 0x8A8F98, false, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
    QUARTZ("Quartz", 0xF2EDE4, false, Blocks.NETHER_QUARTZ_ORE);

    public final String label;
    public final int defaultColor;
    public final boolean defaultOn;
    private final Block[] blocks;

    Ore(String label, int color, boolean on, Block... blocks) {
        this.label = label;
        this.defaultColor = color;
        this.defaultOn = on;
        this.blocks = blocks;
    }

    private static final Map<Block, Ore> BY_BLOCK = new HashMap<>();

    static {
        for (Ore ore : values()) for (Block b : ore.blocks) BY_BLOCK.put(b, ore);
    }

    public static Ore of(Block block) { return BY_BLOCK.get(block); }

    public static boolean isDeepslate(Block block) {
        return block == Blocks.DEEPSLATE_DIAMOND_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE
                || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.DEEPSLATE_IRON_ORE
                || block == Blocks.DEEPSLATE_REDSTONE_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE
                || block == Blocks.DEEPSLATE_COPPER_ORE || block == Blocks.DEEPSLATE_COAL_ORE;
    }

    public boolean hasDeepslate() { return this != DEBRIS && this != QUARTZ; }
}
