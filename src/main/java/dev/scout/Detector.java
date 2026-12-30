package dev.scout;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.*;

/** Collects signals per chunk and rates them. */
public class Detector {
    private static final long LIVE_MS = 120_000;
    private static final long SCAN_BUDGET_NANOS = 3_000_000; // 3 ms per tick

    public static class Info {
        public final int x, z;
        public double live;          // score from live signals
        public int trace;            // score from the last chunk scan
        public long liveTime, confirmedTime;
        public final Set<String> reasons = new LinkedHashSet<>();
        final Map<String, Long> liveSigns = new HashMap<>();
        final Set<String> traceSigns = new HashSet<>();
        boolean strongTrace;
        long strongLiveTime;

        /** Enough independent clues, or one very strong one. */
        public boolean flagged() {
            if (rating().equals("CONFIRMED")) return true;
            if (score() < Scout.config.susScore) return false;
            long now = System.currentTimeMillis();
            if (strongTrace || now - strongLiveTime < LIVE_MS) return true;
            Set<String> signs = new HashSet<>(traceSigns);
            liveSigns.forEach((sign, time) -> { if (now - time < LIVE_MS) signs.add(sign); });
            return signs.size() >= Scout.config.minSigns;
        }

        Info(int x, int z) { this.x = x; this.z = z; }

        public double score() {
            double age = System.currentTimeMillis() - liveTime;
            return trace + live * Math.max(0, 1 - age / LIVE_MS);
        }

        public String rating() {
            if (System.currentTimeMillis() - confirmedTime < LIVE_MS) return "CONFIRMED";
            return score() > 0 ? "SIGNS" : "NOTHING";
        }
    }

    public final Map<Long, Info> chunks = new HashMap<>();
    private final ArrayDeque<int[]> scanQueue = new ArrayDeque<>();
    private final Set<UUID> seenPlayers = new HashSet<>();
    private ClientWorld lastWorld;
    private final Map<BlockPos, Long> ownActions = new HashMap<>();

    /** Remember where you mined or used a block so it is not blamed on someone else. */
    public void ownAction(BlockPos pos) {
        ownActions.put(pos.toImmutable(), System.currentTimeMillis());
    }

    private boolean causedByYou(double x, double y, double z) {
        long now = System.currentTimeMillis();
        ownActions.values().removeIf(time -> now - time > 10_000);
        return ownActions.keySet().stream()
                .anyMatch(p -> p.getSquaredDistance(x, y, z) < 36);
    }
    private int ticks;

    public boolean scanning() { return !scanQueue.isEmpty(); }

    public void reset() {
        chunks.clear();
        flaggedCache = List.of();
        flaggedTime = 0;
        scanQueue.clear();
        seenPlayers.clear();
        ownActions.clear();
        lastWorld = null;
    }

    private Info info(int cx, int cz) {
        long key = ((long) cx << 32) | (cz & 0xffffffffL);
        return chunks.computeIfAbsent(key, k -> new Info(cx, cz));
    }

    /** A live signal from a packet or entity. */
    public void signal(String type, double x, double y, double z, double weight) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !Scout.config.enabled) return;
        if (y >= Scout.config.yLimit) return;
        // Ignore things you caused yourself.
        if (client.player.squaredDistanceTo(x, y, z) < 64 || causedByYou(x, y, z)) return;

        if (Scout.config.logger) log(type, x, y, z);
        if (!Scout.config.underDetector) return;

        Info i = info((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        boolean wasFlagged = i.flagged();
        double age = System.currentTimeMillis() - i.liveTime;
        double old = i.live * Math.max(0, 1 - age / LIVE_MS);
        double cap = type.equals("block update") ? Math.max(old, 3) : 20;
        i.live = Math.min(cap, old + weight);
        i.liveTime = System.currentTimeMillis();
        i.reasons.add(type);
        // A block update usually comes with another event, so it is not its own sign.
        String sign = type.equals("breaking") ? "breaking"
                : type.matches("sound block\\.(chest|barrel|ender_chest|shulker_box)\\..*") ? "container"
                : type.startsWith("sound ") ? "sound" : null;
        if (sign != null) i.liveSigns.put(sign, i.liveTime);
        if (type.equals("breaking")) i.strongLiveTime = i.liveTime;
        if (!wasFlagged && i.flagged()) {
            alert("LIKELY activity below Y=" + Scout.config.yLimit + " near "
                    + (int) x + " " + (int) y + " " + (int) z + " (" + type + ")");
        }
    }

    private void alert(String text) {
        if (Scout.config.alerts) Scout.message(text, true);
    }

    public void tick(MinecraftClient client) {
        if (client.world != lastWorld) {
            reset();
            lastWorld = client.world;
        }
        if (!Scout.config.enabled) {
            scanQueue.clear();
            return;
        }
        if (++ticks % 10 == 0) checkPlayers(client);
        long deadline = System.nanoTime() + SCAN_BUDGET_NANOS;
        while (!scanQueue.isEmpty() && System.nanoTime() < deadline) {
            int[] c = scanQueue.poll();
            scanChunk(client.world, c[0], c[1]);
        }
    }

    private void checkPlayers(MinecraftClient client) {
        Set<UUID> now = new HashSet<>();
        for (PlayerEntity p : client.world.getPlayers()) {
            String name = p.getName().getString();
            if (p == client.player || Scout.config.isFriend(name)) continue;
            now.add(p.getUuid());
            String at = (int) p.getX() + " " + (int) p.getY() + " " + (int) p.getZ();
            if (seenPlayers.add(p.getUuid())) alert("Player " + name + " at " + at);
            if (p.getY() < Scout.config.yLimit) {
                Info i = info(p.getBlockX() >> 4, p.getBlockZ() >> 4);
                boolean fresh = !i.rating().equals("CONFIRMED");
                i.confirmedTime = i.liveTime = System.currentTimeMillis();
                i.live = 20;
                i.reasons.add("player " + name);
                if (fresh) {
                    alert("CONFIRMED " + name + " below Y=" + Scout.config.yLimit + " at " + at);
                    if (Scout.config.logger) log("player " + name, p.getX(), p.getY(), p.getZ());
                }
            }
        }
        seenPlayers.retainAll(now);
    }

    /** Queues every loaded chunk for a trace scan. */
    public void startScan(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        scanQueue.clear();
        chunks.values().forEach(i -> {
            i.trace = 0;
            i.traceSigns.clear();
            i.strongTrace = false;
        });
        if (!Scout.config.traceFinder) return;
        int px = client.player.getBlockX() >> 4, pz = client.player.getBlockZ() >> 4;
        int r = client.options.getViewDistance().getValue();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (client.world.getChunkManager().getWorldChunk(px + dx, pz + dz, false) != null) {
                    scanQueue.add(new int[]{px + dx, pz + dz});
                }
            }
        }
        for (Entity e : client.world.getEntities()) {
            String what = null;
            if (e instanceof ItemEntity) what = "dropped item";
            else if (e instanceof ItemFrameEntity) what = "item frame";
            else if (e instanceof AbstractBoatEntity) what = "boat";
            else if (e instanceof TameableEntity t && t.isTamed()) what = "pet";
            if (what == null) continue;
            Info i = info(e.getBlockX() >> 4, e.getBlockZ() >> 4);
            i.reasons.add(what);
            if (i.traceSigns.add("entities")) i.trace += 2;
        }
    }

    private static int weight(BlockState state) {
        Block b = state.getBlock();
        if (b instanceof ShulkerBoxBlock || b == Blocks.ENDER_CHEST || b == Blocks.BEACON) return 10;
        if (b instanceof BedBlock || b == Blocks.ENCHANTING_TABLE || b == Blocks.ANVIL) return 5;
        if (b == Blocks.CRAFTING_TABLE || b == Blocks.FURNACE || b == Blocks.BLAST_FURNACE
                || b == Blocks.HOPPER || b == Blocks.NETHER_PORTAL) return 3;
        if (b == Blocks.CHEST || b == Blocks.BARREL || b == Blocks.LADDER) return 2;
        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) return 1;
        return 0;
    }

    private static boolean structureMarker(BlockState s) {
        return s.isOf(Blocks.SPAWNER) || s.isOf(Blocks.TRIAL_SPAWNER) || s.isOf(Blocks.VAULT)
                || s.isOf(Blocks.RAIL) || s.isOf(Blocks.BELL) || s.isOf(Blocks.DIRT_PATH);
    }

    /** Anti-xray fakes are usually fully buried, so require an open neighbour. */
    private boolean exposed(ClientWorld world, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.offset(side);
            if (world.getChunkManager().getWorldChunk(next.getX() >> 4, next.getZ() >> 4, false) == null) continue;
            if (!world.getBlockState(next).isOpaqueFullCube()) return true;
        }
        return false;
    }

    private void scanChunk(ClientWorld world, int cx, int cz) {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz, false);
        if (chunk == null) return;

        // Count each kind of block once per chunk, so one village wall does not max the score.
        Map<Block, Integer> found = new HashMap<>();
        ChunkSection[] sections = chunk.getSectionArray();
        boolean structure = false;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int index = 0; index < sections.length; index++) {
            ChunkSection section = sections[index];
            if (!section.isEmpty() && section.hasAny(Detector::structureMarker)) structure = true;
            if (section.isEmpty() || !section.hasAny(s -> weight(s) > 0)) continue;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        BlockState s = section.getBlockState(x, y, z);
                        int w = weight(s);
                        if (w > 0 && exposed(world, pos.set((cx << 4) + x,
                                (world.sectionIndexToCoord(index) << 4) + y, (cz << 4) + z))) {
                            found.put(s.getBlock(), w);
                        }
                    }
        }
        // Villages, mineshafts, dungeons and trial chambers have their own chests and torches.
        // Keep only things those do not generate.
        if (structure) found.values().removeIf(w -> w < 10);
        int score = found.values().stream().mapToInt(Integer::intValue).sum();
        List<String> why = new ArrayList<>();
        found.keySet().forEach(b -> why.add(b.getName().getString()));

        boolean blocks = score > 0, strong = found.containsValue(10);
        boolean shaft = hasShaft(world, cx, cz);
        if (shaft) {
            score += 5;
            why.add("1x1 shaft");
        }
        if (score > 0) {
            Info i = info(cx, cz);
            i.trace += score;
            if (blocks) i.traceSigns.add("blocks");
            if (shaft) i.traceSigns.add("shaft");
            i.strongTrace |= strong;
            i.reasons.addAll(why);
        }
    }

    /** A straight 1x1 hole at least 12 blocks deep, walled on all four sides. */
    private boolean hasShaft(ClientWorld world, int cx, int cz) {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz, false);
        if (chunk == null) return false;
        ChunkSection[] sections = chunk.getSectionArray();
        int bottom = world.getBottomY();
        int top = Math.min(128, bottom + sections.length * 16);
        int[] run = new int[256];
        for (int y = bottom; y < top; y++) {
            ChunkSection section = sections[(y - bottom) >> 4];
            if (section.isEmpty()) { // all air, so there are no walls
                Arrays.fill(run, 0);
                y += 15 - ((y - bottom) & 15);
                continue;
            }
            int ly = (y - bottom) & 15;
            for (int x = 1; x < 15; x++) {
                for (int z = 1; z < 15; z++) {
                    int column = x * 16 + z;
                    boolean hole = section.getBlockState(x, ly, z).isAir()
                            && !section.getBlockState(x + 1, ly, z).isAir()
                            && !section.getBlockState(x - 1, ly, z).isAir()
                            && !section.getBlockState(x, ly, z + 1).isAir()
                            && !section.getBlockState(x, ly, z - 1).isAir();
                    run[column] = hole ? run[column] + 1 : 0;
                    if (run[column] >= 12) return true;
                }
            }
        }
        return false;
    }

    private List<Info> flaggedCache = List.of();
    private long flaggedTime;

    public List<Info> top(int n) {
        long now = System.currentTimeMillis();
        if (now - flaggedTime > 500) {
            flaggedTime = now;
            flaggedCache = chunks.values().stream()
                    .filter(Info::flagged)
                    .sorted(Comparator.comparingDouble(Info::score).reversed())
                    .limit(30)
                    .toList();
        }
        return flaggedCache.subList(0, Math.min(n, flaggedCache.size()));
    }

    private void log(String type, double x, double y, double z) {
        MinecraftClient client = MinecraftClient.getInstance();
        String line = String.format(Locale.ROOT, "%s,%s,%.0f,%.0f,%.0f,%.0f%n",
                LocalDateTime.now(), type.replace(',', ' '), x, y, z,
                Math.sqrt(client.player.squaredDistanceTo(x, y, z)));
        try {
            Files.writeString(FabricLoader.getInstance().getGameDir().resolve("scout-signals.csv"), line,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Scout.config.logger = false;
            Scout.message("Logger turned off: " + e.getMessage(), false);
        }
    }
}
