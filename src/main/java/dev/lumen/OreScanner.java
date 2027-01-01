package dev.lumen;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.*;

/** Finds ores in received chunks. Work is spread over ticks and cached per chunk. */
public class OreScanner {
    private static final long BUDGET_NANOS = 2_000_000; // 2 ms per tick

    public record Found(BlockPos pos, Ore ore, boolean exposed, boolean deep) { }

    private final Map<Long, List<Found>> cache = new HashMap<>();
    private final LinkedHashSet<Long> queue = new LinkedHashSet<>();
    private List<Found> visible = List.of();
    private ClientWorld lastWorld;
    private int ticks;
    private final Predictor predictor = new Predictor();
    private List<Found> predicted = List.of();
    private String lastSeed = "";

    public List<Found> predicted() { return predicted; }

    public Predictor predictor() { return predictor; }

    public List<Found> visible() { return visible; }

    public void reset() {
        cache.clear();
        queue.clear();
        visible = List.of();
        predicted = List.of();
        predictor.clear();
        lastWorld = null;
    }

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    /** Called when the server sends new data for a chunk. */
    public void dirty(int chunkX, int chunkZ) { queue.add(key(chunkX, chunkZ)); }

    public void tick(MinecraftClient client) {
        if (client.world != lastWorld) {
            reset();
            lastWorld = client.world;
        }
        if (!Lumen.config.xray) {
            visible = List.of();
            predicted = List.of();
            return;
        }
        ticks++;
        int px = client.player.getBlockX() >> 4, pz = client.player.getBlockZ() >> 4;
        int range = Math.max(1, Math.min(Lumen.config.range, client.options.getViewDistance().getValue()));

        if (ticks % 20 == 1) {
            // Forget far chunks, then queue new ones nearest first.
            cache.keySet().removeIf(k -> Math.abs((int) (k >> 32) - px) > range + 2
                    || Math.abs((int) (long) k - pz) > range + 2);
            for (int r = 0; r <= range; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        long k = key(px + dx, pz + dz);
                        if (!cache.containsKey(k)) queue.add(k);
                    }
                }
            }
        }

        long deadline = System.nanoTime() + BUDGET_NANOS;
        Iterator<Long> it = queue.iterator();
        while (it.hasNext() && System.nanoTime() < deadline) {
            long k = it.next();
            it.remove();
            int cx = (int) (k >> 32), cz = (int) k;
            if (Math.abs(cx - px) > range || Math.abs(cz - pz) > range) continue;
            scan(client.world, cx, cz);
        }

        if (!Lumen.config.seed.equals(lastSeed)) {
            lastSeed = Lumen.config.seed;
            predictor.clear();
            predicted = List.of();
        }
        if (ticks % 5 == 0) {
            rebuild(client, px, pz, range);
            predict(client, px, pz, range);
        }
    }

    private void scan(ClientWorld world, int cx, int cz) {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz, false);
        if (chunk == null) {
            cache.remove(key(cx, cz));
            return;
        }
        List<Found> found = new ArrayList<>();
        BlockPos.Mutable neighbor = new BlockPos.Mutable();
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            if (section.isEmpty() || !section.hasAny(s -> Ore.of(s.getBlock()) != null)) continue;
            int baseY = world.sectionIndexToCoord(i) << 4;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        var block = section.getBlockState(x, y, z).getBlock();
                        Ore ore = Ore.of(block);
                        if (ore == null) continue;
                        BlockPos pos = new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z);
                        boolean exposed = false;
                        for (Direction side : Direction.values()) {
                            neighbor.set(pos, side);
                            if (!world.getBlockState(neighbor).isOpaqueFullCube()) {
                                exposed = true;
                                break;
                            }
                        }
                        found.add(new Found(pos, ore, exposed, Ore.isDeepslate(block)));
                    }
        }
        cache.put(key(cx, cz), found);
    }

    private void predict(MinecraftClient client, int px, int pz, int range) {
        Config c = Lumen.config;
        var seed = Predictor.seed();
        if (!c.predict || seed.isEmpty() || !predictor.ready()) {
            predicted = List.of();
            return;
        }
        // Nearest chunks first, with a small time budget per pass.
        long deadline = System.nanoTime() + BUDGET_NANOS;
        List<Found> all = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (Found f : visible) seen.add(f.pos());
        for (int r = 0; r <= range; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r || System.nanoTime() > deadline) continue;
                    for (Found f : predictor.chunk(client.world, seed.getAsLong(), px + dx, pz + dz)) {
                        var block = client.world.getBlockState(f.pos()).getBlock();
                        boolean deep = f.ore().hasDeepslate() && (Ore.isDeepslate(block)
                                || block == Blocks.DEEPSLATE || block == Blocks.TUFF);
                        if (c.wants(f.ore(), deep, f.pos().getY()) && !seen.contains(f.pos())
                                && stillPossible(client.world, f.pos())) {
                            all.add(f);
                        }
                    }
                }
            }
        }
        double x = client.player.getX(), y = client.player.getY(), z = client.player.getZ();
        all.sort(Comparator.comparingDouble(f -> f.pos().getSquaredDistance(x, y, z)));
        predicted = new ArrayList<>(all.subList(0, Math.min(all.size(), c.maxBoxes)));
    }

    /** False once the real block is visibly something else, for example after mining it. */
    private static boolean stillPossible(ClientWorld world, BlockPos pos) {
        var state = world.getBlockState(pos);
        if (state.isAir()) return false;
        if (Ore.of(state.getBlock()) != null) return true;
        for (Direction side : Direction.values()) {
            if (world.getBlockState(pos.offset(side)).isAir()) return false;
        }
        return true;
    }

    /** Picks the nearest matching ores, so drawing stays cheap. */
    private void rebuild(MinecraftClient client, int px, int pz, int range) {
        Config c = Lumen.config;
        List<Found> all = new ArrayList<>();
        cache.forEach((k, list) -> {
            if (Math.abs((int) (k >> 32) - px) > range || Math.abs((int) (long) k - pz) > range) return;
            for (Found f : list) {
                if (c.wants(f.ore(), f.deep(), f.pos().getY()) && (!c.exposedOnly || f.exposed())) all.add(f);
            }
        });
        double x = client.player.getX(), y = client.player.getY(), z = client.player.getZ();
        all.sort(Comparator.comparingDouble(f -> f.pos().getSquaredDistance(x, y, z)));
        visible = new ArrayList<>(all.subList(0, Math.min(all.size(), c.maxBoxes)));
    }
}
