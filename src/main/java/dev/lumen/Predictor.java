package dev.lumen;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.BuiltinRegistries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.util.math.random.RandomSeed;
import net.minecraft.util.math.random.Xoroshiro128PlusPlusRandom;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.gen.feature.OrePlacedFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.util.PlacedFeatureIndexer;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Re-runs vanilla 1.21.11 ore placement for diamonds and ancient debris from the world seed.
 * Placement numbers come from the vanilla data pack.
 */
public class Predictor {
    private enum Height { TRAPEZOID, UNIFORM }

    private record Vein(RegistryKey<PlacedFeature> key, Ore ore, boolean nether, int count, int rarity,
                        Height height, int min, int max, int size, float discard, boolean scattered) { }

    private static final List<Vein> VEINS = List.of(
            new Vein(OrePlacedFeatures.ORE_DIAMOND, Ore.DIAMOND, false, 7, 0, Height.TRAPEZOID, -144, 16, 4, 0.5f, false),
            new Vein(OrePlacedFeatures.ORE_DIAMOND_MEDIUM, Ore.DIAMOND, false, 2, 0, Height.UNIFORM, -64, -4, 8, 0.5f, false),
            new Vein(OrePlacedFeatures.ORE_DIAMOND_LARGE, Ore.DIAMOND, false, 1, 9, Height.TRAPEZOID, -144, 16, 12, 0.7f, false),
            new Vein(OrePlacedFeatures.ORE_DIAMOND_BURIED, Ore.DIAMOND, false, 4, 0, Height.TRAPEZOID, -144, 16, 8, 1.0f, false),
            new Vein(OrePlacedFeatures.ORE_ANCIENT_DEBRIS_LARGE, Ore.DEBRIS, true, 1, 0, Height.TRAPEZOID, 8, 24, 3, 1.0f, true),
            new Vein(OrePlacedFeatures.ORE_DEBRIS_SMALL, Ore.DEBRIS, true, 1, 0, Height.UNIFORM, 8, 119, 2, 1.0f, true));

    /** Where one vein type sits in vanilla's decoration order. */
    private record Slot(Vein vein, PlacedFeature feature, int index, int step) { }

    private record Data(List<Slot> slots, RegistryWrapper.Impl<Biome> biomes) { }

    private CompletableFuture<Data> data;
    private final Map<Long, List<OreScanner.Found>> cache = new HashMap<>();

    public void clear() { cache.clear(); }

    public boolean ready() {
        if (data == null) data = CompletableFuture.supplyAsync(Predictor::load);
        return data.isDone() && !data.isCompletedExceptionally();
    }

    public boolean failed() { return data != null && data.isCompletedExceptionally(); }

    /** Accepts a number, or text hashed the way the create-world screen does it. */
    public static OptionalLong seed() {
        String text = Lumen.config.seed.trim();
        if (text.isEmpty()) return OptionalLong.empty();
        try {
            return OptionalLong.of(Long.parseLong(text));
        } catch (NumberFormatException e) {
            return OptionalLong.of(text.hashCode());
        }
    }

    private static Data load() {
        var lookup = BuiltinRegistries.createWrapperLookup();
        var features = lookup.getOrThrow(RegistryKeys.PLACED_FEATURE);
        var dimensions = lookup.getOrThrow(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.DEFAULT)
                .value().createDimensionsRegistryHolder().dimensions();
        List<Slot> slots = new ArrayList<>();
        for (boolean nether : new boolean[]{false, true}) {
            var source = dimensions.get(nether ? DimensionOptions.NETHER : DimensionOptions.OVERWORLD)
                    .chunkGenerator().getBiomeSource();
            var indexed = PlacedFeatureIndexer.collectIndexedFeatures(List.copyOf(source.getBiomes()),
                    biome -> biome.value().getGenerationSettings().getFeatures(), true);
            for (Vein vein : VEINS) {
                if (vein.nether() != nether) continue;
                PlacedFeature feature = features.getOrThrow(vein.key()).value();
                for (int step = 0; step < indexed.size(); step++) {
                    if (!indexed.get(step).features().contains(feature)) continue;
                    slots.add(new Slot(vein, feature, indexed.get(step).indexMapping().applyAsInt(feature), step));
                    break;
                }
            }
        }
        return new Data(slots, lookup.getOrThrow(RegistryKeys.BIOME));
    }

    /** Predicted ores that started in this chunk. Computed once, so later mining cannot shift them. */
    public List<OreScanner.Found> chunk(ClientWorld world, long seed, int cx, int cz) {
        long key = ((long) cx << 32) | (cz & 0xffffffffL);
        List<OreScanner.Found> done = cache.get(key);
        if (done != null) return done;
        // Wait until neighbours are loaded, because veins cross chunk borders.
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (world.getChunkManager().getWorldChunk(cx + dx, cz + dz, false) == null) return List.of();

        boolean nether = world.getRegistryKey() == World.NETHER;
        if (!nether && world.getRegistryKey() != World.OVERWORLD) return List.of();

        Data d = data.join();
        ChunkRandom random = new ChunkRandom(new Xoroshiro128PlusPlusRandom(RandomSeed.getSeed()));
        int minX = cx << 4, minZ = cz << 4;
        long population = random.setPopulationSeed(seed, minX, minZ);
        Set<BlockPos> found = new LinkedHashSet<>();
        List<OreScanner.Found> out = new ArrayList<>();
        for (Slot slot : d.slots()) {
            Vein v = slot.vein();
            if (v.nether() != nether) continue;
            random.setDecoratorSeed(population, slot.index(), slot.step());
            if (v.rarity() > 0 && !(random.nextFloat() < 1f / v.rarity())) continue;
            found.clear();
            for (int n = 0; n < v.count(); n++) {
                int x = random.nextInt(16) + minX;
                int z = random.nextInt(16) + minZ;
                BlockPos origin = new BlockPos(x, height(random, v), z);
                if (!allowed(world, d, slot, origin)) continue;
                if (v.scattered()) scattered(world, random, origin, v, found);
                else vein(world, random, origin, v, found);
            }
            for (BlockPos p : found) out.add(new OreScanner.Found(p, v.ore(), false, false));
        }
        cache.put(key, out);
        return out;
    }

    private static boolean allowed(ClientWorld world, Data d, Slot slot, BlockPos pos) {
        var key = world.getBiome(pos).getKey();
        if (key.isEmpty()) return false;
        var biome = d.biomes().getOptional(key.get());
        return biome.isPresent() && biome.get().value().getGenerationSettings().isFeatureAllowed(slot.feature());
    }

    private static int between(ChunkRandom random, int min, int max) {
        return random.nextInt(max - min + 1) + min;
    }

    private static int height(ChunkRandom random, Vein v) {
        if (v.height() == Height.UNIFORM) return between(random, v.min(), v.max());
        int range = v.max() - v.min();
        int low = range / 2;
        int high = range - low;
        return v.min() + between(random, 0, high) + between(random, 0, low);
    }

    private static boolean replaceable(BlockState state, boolean nether) {
        if (Ore.of(state.getBlock()) != null) return true; // it was stone before the ore
        if (nether) return state.isIn(BlockTags.BASE_STONE_NETHER);
        return state.isIn(BlockTags.STONE_ORE_REPLACEABLES) || state.isIn(BlockTags.DEEPSLATE_ORE_REPLACEABLES);
    }

    private static boolean place(ClientWorld world, ChunkRandom random, BlockPos pos, Vein v) {
        if (!replaceable(world.getBlockState(pos), v.nether())) return false;
        if (v.discard() <= 0) return true;
        if (v.discard() < 1 && random.nextFloat() >= v.discard()) return true;
        for (Direction side : Direction.values()) {
            if (world.getBlockState(pos.offset(side)).isAir()) return false;
        }
        return true;
    }

    private static int spread(ChunkRandom random, int amount) {
        return Math.round((random.nextFloat() - random.nextFloat()) * amount);
    }

    private static void scattered(ClientWorld world, ChunkRandom random, BlockPos origin, Vein v, Set<BlockPos> out) {
        int count = random.nextInt(v.size() + 1);
        for (int i = 0; i < count; i++) {
            int reach = Math.min(i, 7);
            int dx = spread(random, reach);
            int dy = spread(random, reach);
            int dz = spread(random, reach);
            BlockPos pos = origin.add(dx, dy, dz);
            if (place(world, random, pos, v)) out.add(pos);
        }
    }

    private static void vein(ClientWorld world, ChunkRandom random, BlockPos origin, Vein v, Set<BlockPos> out) {
        int size = v.size();
        float angle = random.nextFloat() * (float) Math.PI;
        float reach = size / 8.0f;
        int pad = MathHelper.ceil((size / 16.0f * 2.0f + 1.0f) / 2.0f);
        double startX = origin.getX() + Math.sin(angle) * reach;
        double endX = origin.getX() - Math.sin(angle) * reach;
        double startZ = origin.getZ() + Math.cos(angle) * reach;
        double endZ = origin.getZ() - Math.cos(angle) * reach;
        double startY = origin.getY() + random.nextInt(3) - 2;
        double endY = origin.getY() + random.nextInt(3) - 2;
        int boxX = origin.getX() - MathHelper.ceil(reach) - pad;
        int boxY = origin.getY() - 2 - pad;
        int boxZ = origin.getZ() - MathHelper.ceil(reach) - pad;
        int width = 2 * (MathHelper.ceil(reach) + pad);
        int tall = 2 * (2 + pad);

        double[] spheres = new double[size * 4];
        for (int i = 0; i < size; i++) {
            float t = i / (float) size;
            double radius = random.nextDouble() * size / 16.0;
            spheres[i * 4] = MathHelper.lerp((double) t, startX, endX);
            spheres[i * 4 + 1] = MathHelper.lerp((double) t, startY, endY);
            spheres[i * 4 + 2] = MathHelper.lerp((double) t, startZ, endZ);
            spheres[i * 4 + 3] = ((MathHelper.sin((float) Math.PI * t) + 1.0f) * radius + 1.0) / 2.0;
        }
        // Drop spheres that sit entirely inside another one.
        for (int i = 0; i < size - 1; i++) {
            if (spheres[i * 4 + 3] <= 0) continue;
            for (int j = i + 1; j < size; j++) {
                if (spheres[j * 4 + 3] <= 0) continue;
                double dx = spheres[i * 4] - spheres[j * 4];
                double dy = spheres[i * 4 + 1] - spheres[j * 4 + 1];
                double dz = spheres[i * 4 + 2] - spheres[j * 4 + 2];
                double dr = spheres[i * 4 + 3] - spheres[j * 4 + 3];
                if (dr * dr > dx * dx + dy * dy + dz * dz) {
                    if (dr > 0) spheres[j * 4 + 3] = -1;
                    else spheres[i * 4 + 3] = -1;
                }
            }
        }

        BitSet visited = new BitSet(width * tall * width);
        for (int i = 0; i < size; i++) {
            double r = spheres[i * 4 + 3];
            if (r < 0) continue;
            double sx = spheres[i * 4], sy = spheres[i * 4 + 1], sz = spheres[i * 4 + 2];
            int x0 = Math.max(MathHelper.floor(sx - r), boxX);
            int y0 = Math.max(MathHelper.floor(sy - r), boxY);
            int z0 = Math.max(MathHelper.floor(sz - r), boxZ);
            int x1 = Math.max(MathHelper.floor(sx + r), x0);
            int y1 = Math.max(MathHelper.floor(sy + r), y0);
            int z1 = Math.max(MathHelper.floor(sz + r), z0);
            for (int x = x0; x <= x1; x++) {
                double ux = (x + 0.5 - sx) / r;
                if (ux * ux >= 1) continue;
                for (int y = y0; y <= y1; y++) {
                    double uy = (y + 0.5 - sy) / r;
                    if (ux * ux + uy * uy >= 1) continue;
                    for (int z = z0; z <= z1; z++) {
                        double uz = (z + 0.5 - sz) / r;
                        if (ux * ux + uy * uy + uz * uz >= 1 || world.isOutOfHeightLimit(y)) continue;
                        int bit = x - boxX + (y - boxY) * width + (z - boxZ) * width * tall;
                        if (visited.get(bit)) continue;
                        visited.set(bit);
                        BlockPos pos = new BlockPos(x, y, z);
                        if (place(world, random, pos, v)) out.add(pos);
                    }
                }
            }
        }
    }
}
