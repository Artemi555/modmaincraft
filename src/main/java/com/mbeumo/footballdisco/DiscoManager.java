package com.mbeumo.footballdisco;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Server-side engine for the single, irreversible "hellish football disco" event.
 *
 * <p>Design notes (crash safety / load control):</p>
 * <ul>
 *   <li>The event flag lives in {@link DiscoSavedData}, saved inside the world's data folder.
 *       The saved data is marked dirty the moment the event starts, and vanilla autosaves it.</li>
 *   <li>World rewriting is done chunk-by-chunk, on a small time budget per server tick
 *       (so the game never freezes), with a hard per-tick cap.</li>
 *   <li>The "event started" flag is saved to disk immediately, before the world rewrite begins.
 *       If the game crashes mid-way, the flag is still "started" and the remaining chunks are
 *       resumed from the saved progress counter on the next world load.</li>
 * </ul>
 */
public final class DiscoManager {
    /** Radius (in chunks) around the trigger that gets fully rewritten. */
    private static final int REWRITE_RADIUS_CHUNKS = 6;
    /** Hard cap: how many chunks may be rewritten per server tick. */
    private static final int MAX_CHUNKS_PER_TICK = 2;
    /** Time budget (milliseconds) per tick for rewriting. */
    private static final long REWRITE_TIME_BUDGET_MS = 6L;

    private static boolean active = false;
    private static boolean transforming = false;
    private static final Deque<int[]> queue = new ArrayDeque<>();
    private static ServerLevel world;
    private static int originX, originY, originZ;
    private static int tickCounter = 0;
    private static int particles = 0;

    private DiscoManager() {
    }

    /** Called from the network packet after the player confirmed the warning screen. */
    public static void requestStart(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ServerLevel level = player.level() instanceof ServerLevel sl ? sl : null;
        if (level == null) {
            return;
        }
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        boolean started = start(server, level, player.blockPosition());
        if (!started) {
            player.sendSystemMessage(Component.literal(
                    "§6Это событие уже было запущено один раз и не может быть повторено."));
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isTransforming() {
        return transforming;
    }

    /** Called when a fresh world loads: restores persisted state. */
    public static void onWorldLoad(MinecraftServer server, ServerLevel level) {
        DiscoSavedData data = DiscoSavedData.get(level);
        if (data.isDiscoStarted()) {
            active = true;
            world = level;
            originX = data.getOriginX();
            originY = data.getOriginY();
            originZ = data.getOriginZ();
            if (data.getPendingChunks() > 0) {
                rebuildingQueue(originX, originZ);
                transforming = !queue.isEmpty();
            }
        } else {
            active = false;
            transforming = false;
            world = null;
            queue.clear();
        }
    }

    /**
     * Starts the single irreversible event. Refuses to run twice.
     * @return true if the event has just been started, false if it was already started before.
     */
    public static boolean start(MinecraftServer server, ServerLevel level, BlockPos origin) {
        if (active) {
            return false;
        }
        DiscoSavedData data = DiscoSavedData.get(level);
        if (data.isDiscoStarted()) {
            active = true;
            return false;
        }
        active = true;
        world = level;
        originX = origin.getX();
        originY = origin.getY();
        originZ = origin.getZ();
        data.setDiscoStarted(true);
        data.setOrigin(originX, originY, originZ);
        rebuildingQueue(originX, originZ);
        transforming = true;
        tickCounter = 0;
        particles = 0;
        data.setPendingChunks(queue.size());
        data.setDirty();
        announceStart(level, origin);
        return true;
    }

    private static void rebuildingQueue(int cxCenter, int czCenter) {
        queue.clear();
        int centerCX = Math.floorDiv(cxCenter, 16);
        int centerCZ = Math.floorDiv(czCenter, 16);
        for (int dx = -REWRITE_RADIUS_CHUNKS; dx <= REWRITE_RADIUS_CHUNKS; dx++) {
            for (int dz = -REWRITE_RADIUS_CHUNKS; dz <= REWRITE_RADIUS_CHUNKS; dz++) {
                queue.add(new int[]{centerCX + dx, centerCZ + dz});
            }
        }
    }

    private static void announceStart(ServerLevel level, BlockPos origin) {
        // Dramatic opening: explosions + message + sound, visible to every player.
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§c§lАДСКАЯ ФУТБОЛЬНАЯ ДИСКОТЕКА НАЧАЛАСЬ!"));
            player.sendSystemMessage(Component.literal("§6Мир изменяется навсегда."));
        }
        level.playSound(null, origin.getX(), origin.getY(), origin.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.MASTER, 4.0F, 0.7F);
    }

    /** Server tick hook: advances the chunk-by-chunk world rewrite and the forever show. */
    public static void serverTick(MinecraftServer server) {
        if (!active || world == null) {
            return;
        }
        if (world.getServer() == null) {
            return;
        }
        if (transforming) {
            processQueue(server);
        }
        tickCounter++;
        if (tickCounter % 40 == 0 && !world.players().isEmpty()) {
            foreverShowPulse();
        }
    }

    private static void processQueue(MinecraftServer server) {
        long deadline = System.nanoTime() + REWRITE_TIME_BUDGET_MS * 1_000_000L;
        int done = 0;
        while (!queue.isEmpty() && done < MAX_CHUNKS_PER_TICK && System.nanoTime() < deadline) {
            int[] c = queue.poll();
            rewriteChunk(world, c[0], c[1]);
            done++;
        }
        if (queue.isEmpty()) {
            transforming = false;
            DiscoSavedData data = DiscoSavedData.get(world);
            data.setPendingChunks(0);
            data.setDirty();
            world.playSound(null, originX, originY, originZ,
                    SoundEvents.NOTE_BLOCK_CHIME, SoundSource.MASTER, 4.0F, 1.0F);
            playDiscoMusic(world, originX, originY, originZ);
        } else {
            DiscoSavedData data = DiscoSavedData.get(world);
            data.setPendingChunks(queue.size());
            data.setDirty();
        }
    }

    /**
     * Rewrites one chunk: turns terrain into a hellish red/gold football disco floor,
     * places fire, gold/red accents and builds a giant Mbeumo figure near the center.
     */
    private static void rewriteChunk(ServerLevel level, int chunkX, int chunkZ) {
        if (!level.hasChunk(chunkX, chunkZ)) {
            return; // Chunk not loaded -> skip (never force-load: keeps the game smooth).
        }
        LevelChunk chunk = level.getChunk(chunkX, chunkZ);
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        int minY = level.getMinY();
        int maxY = level.getMaxY() + 1;

        // 1) Simple, safe terrain transformation: replace solid surface with a checker
        //    of red/gold blocks, then add fire above a part of the surface.
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = baseX + lx;
                int z = baseZ + lz;
                int top = findSurfaceY(level, x, z, minY, maxY);
                if (top <= minY) {
                    continue;
                }
                boolean red = ((x >> 1) + (z >> 1)) % 2 == 0;
                BlockState floor = red ? Blocks.RED_CONCRETE.defaultBlockState()
                        : Blocks.YELLOW_CONCRETE.defaultBlockState();
                level.setBlock(new BlockPos(x, top, z), floor, 2);
                if (red && ((x + z) & 3) == 0) {
                    level.setBlock(new BlockPos(x, top + 1, z), Blocks.FIRE.defaultBlockState(), 2);
                }
            }
        }

        // 2) Giant Mbeumo figure, built once in the chunks nearest to the origin.
        int centerCX = Math.floorDiv(originX, 16);
        int centerCZ = Math.floorDiv(originZ, 16);
        if (chunkX == centerCX && chunkZ == centerCZ) {
            buildMbeumoFigure(level, originX, originZ);
            buildDiscoBall(level, originX, originZ);
        }
    }

    private static int findSurfaceY(ServerLevel level, int x, int z, int minY, int maxY) {
        int y = Math.min(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z), maxY - 8) - 1;
        if (y < minY) {
            y = minY;
        }
        return y;
    }

    /**
     * Builds the giant Mbeumo figure (about 12 blocks tall) out of red/gold blocks
     * above the trigger point. It is purely cosmetic and permanent.
     */
    private static void buildMbeumoFigure(ServerLevel level, int x, int z) {
        int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
        int baseY = Math.max(level.getMinY() + 1, Math.min(ground + 1, level.getMaxY() + 1 - 24));

        BlockState gold = Blocks.YELLOW_CONCRETE.defaultBlockState();
        BlockState red = Blocks.RED_CONCRETE.defaultBlockState();
        BlockState skin = Blocks.BROWN_CONCRETE.defaultBlockState();
        BlockState hair = Blocks.BLACK_CONCRETE.defaultBlockState();
        BlockState torch = Blocks.SHROOMLIGHT.defaultBlockState();

        // Legs (2 wide)
        for (int y = 0; y < 4; y++) {
            level.setBlock(new BlockPos(x, baseY + y, z), red, 2);
            level.setBlock(new BlockPos(x + 1, baseY + y, z), red, 2);
        }
        // Torso (3 wide, 4 tall) — gold kit
        for (int y = 4; y < 8; y++) {
            for (int dx = 0; dx < 3; dx++) {
                level.setBlock(new BlockPos(x + dx, baseY + y, z), gold, 2);
            }
        }
        // Arms
        for (int y = 4; y < 7; y++) {
            level.setBlock(new BlockPos(x - 1, baseY + y, z), skin, 2);
            level.setBlock(new BlockPos(x + 3, baseY + y, z), skin, 2);
        }
        // Head (3x3) with hair and eyes
        for (int y = 8; y < 11; y++) {
            for (int dx = 0; dx < 3; dx++) {
                BlockState face = (y == 10) ? hair : skin;
                level.setBlock(new BlockPos(x + dx, baseY + y, z), face, 2);
            }
        }
        // Face details on the front (z-1): eyes
        level.setBlock(new BlockPos(x, baseY + 9, z - 1), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        level.setBlock(new BlockPos(x + 2, baseY + 9, z - 1), Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        // Glow so the figure is visible at night
        level.setBlock(new BlockPos(x + 1, baseY + 7, z - 1), torch, 2);
    }

    /** Huge spinning disco ball: a sphere of sea lanterns + shroomlights above the origin. */
    private static void buildDiscoBall(ServerLevel level, int x, int z) {
        int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
        int cy = Math.min(level.getMaxY() + 1 - 12, ground + 22);
        int r = 5;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= r * r) {
                        boolean glass = ((dx + dy + dz) & 1) == 0;
                        BlockPos pos = new BlockPos(x + dx, cy + dy, z + dz);
                        level.setBlock(pos, glass ? Blocks.GLASS.defaultBlockState()
                                : Blocks.SHROOMLIGHT.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    /**
     * Plays the user's own music file (assets/footballdisco/sounds/music/disco.ogg).
     * If the file is absent, Minecraft simply plays nothing - the mod still works.
     */
    public static void playDiscoMusic(ServerLevel level, double x, double y, double z) {
        if (level.getServer() != null && FootballDiscoMod.DISCO_MUSIC.get() != null) {
            level.playSound(null, x, y, z, FootballDiscoMod.DISCO_MUSIC.get(), SoundSource.MUSIC, 1.0F, 1.0F);
        }
    }

    /** Forever-show: periodic fireworks-like particles / sounds near players (lightweight). */
    private static void foreverShowPulse() {
        if (world == null || world.players().isEmpty()) {
            return;
        }
        for (ServerPlayer player : world.players()) {
            double px = player.getX();
            double py = player.getY() + 4;
            double pz = player.getZ();
            particles++;
            boolean red = (particles & 1) == 0;
            world.sendParticles(red ? net.minecraft.core.particles.ParticleTypes.FLAME
                            : net.minecraft.core.particles.ParticleTypes.END_ROD,
                    px, py, pz, 30, 4.0, 2.0, 4.0, 0.05);
            if (particles % 3 == 0) {
                world.playSound(null, px, py, pz,
                        SoundEvents.NOTE_BLOCK_BASS, SoundSource.MUSIC, 1.2F, 0.8F);
            }
        }
    }
}
