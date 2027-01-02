package com.mbeumo.footballdisco;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-side engine for the single, irreversible "hellish football disco" event (v1.1.0).
 *
 * <p>When the Mbeumo portrait is clicked with an empty hand the following happens, once and
 * forever:</p>
 * <ul>
 *   <li>time freezes at midnight and the weather is locked to clear (the sky stays dark);</li>
 *   <li>a permanent boss bar with {@code createWorldFog = true} is pushed to every player:
 *       vanilla then skips the whole sky pass (no sun, no moon, no stars, no clouds) and
 *       tightens the fog - the sky is literally black;</li>
 *   <li>world rules become "hellish": fast random ticks, lava source conversion, global fire spread;</li>
 *   <li>surrounding chunks are rewritten one by one (2 per tick, 6 ms budget) into a red/gold
 *       disco floor with fire and lava; lava is nudged to flow far faster than vanilla's 30 ticks;</li>
 *   <li>a giant dancing Brian Mbeumo is spawned above the trigger;</li>
 *   <li>a Manchester United style crest is painted flat on the ground around the trigger;</li>
 *   <li>every client is told to black out sky/fog via {@link DiscoNetwork} as well.</li>
 * </ul>
 *
 * <p>The "started" flag lives in {@link DiscoSavedData} and survives restarts. Everything is done
 * on a strict per-tick budget so the game never freezes.</p>
 */
public final class DiscoManager {
    /** Radius (in chunks) around the trigger that gets fully rewritten: 13 x 13 chunks. */
    private static final int REWRITE_RADIUS_CHUNKS = 6;
    /** Hard cap: how many chunks may be rewritten per server tick. */
    private static final int MAX_CHUNKS_PER_TICK = 2;
    /** Time budget (milliseconds) per tick for rewriting chunks. */
    private static final long REWRITE_TIME_BUDGET_MS = 6L;
    /** How many lava positions are nudged per tick. */
    private static final int LAVA_STEPS_PER_TICK = 64;
    /** Time budget (milliseconds) per tick for nudging lava. */
    private static final long LAVA_TIME_BUDGET_MS = 2L;
    /** Upper bound for the lava work queue so it can never grow without limit. */
    private static final int MAX_LAVA_QUEUE = 4096;

    private static boolean active = false;
    private static boolean transforming = false;
    /** Compact queue: each entry packs chunkX and chunkZ into one long. */
    private static final Deque<Long> queue = new ArrayDeque<>();
    private static ServerLevel world;
    private static int originX, originY, originZ;

    private static int tickCounter = 0;
    private static int particles = 0;

    /** Positions of lava that should spread faster than vanilla allows. */
    private static final Deque<BlockPos> lavaQueue = new ArrayDeque<>();
    private static final Set<Long> lavaQueued = new HashSet<>();

    /** Blocks of the rotating disco ball, ordered around its equator/latitudes. */
    private static final List<DiscoBallBlock> discoBallBlocks = new ArrayList<>();
    private static int discoBallAngle = 0;
    private static int discoBallPhaseTicks = 0;
    /** Client-visible flag: the ball is spinning right now. */
    private static boolean discoBallSpinning = false;

    /** The permanent "hellish disco" boss bar. Vanilla turns this into pitch-black sky + fog. */
    private static ServerBossEvent bossBar;

    private DiscoManager() {
    }

    /** Called from the trigger block after the player clicked it with an empty hand. */
    public static void requestStart(ServerPlayer player) {
        if (player == null) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        boolean started = start(server, level, player.blockPosition());
        if (!started && !active) {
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

    /** Called when a world loads: restores persisted state (flag, rules, boss bar, giant). */
    public static void onWorldLoad(MinecraftServer server, ServerLevel level) {
        DiscoSavedData data = DiscoSavedData.get(level);
        if (!data.isDiscoStarted()) {
            active = false;
            transforming = false;
            world = null;
            queue.clear();
            lavaQueue.clear();
            lavaQueued.clear();
            return;
        }
        active = true;
        world = level;
        originX = data.getOriginX();
        originY = data.getOriginY();
        originZ = data.getOriginZ();
        if (data.getPendingChunks() > 0) {
            rebuildingQueue(originX, originZ);
            transforming = !queue.isEmpty();
        } else {
            transforming = false;
        }
        BlockPos origin = new BlockPos(originX, originY, originZ);
        makeBlocksFlammable();
        applyHellRules(level, server);
        ensureGiant(level, originX, originY, originZ);
        ensureBossBar(level);
        // Re-collect the disco ball cells so it keeps spinning after a restart.
        if (discoBallBlocks.isEmpty()) {
            rebuildDiscoBallIndex(level);
        }
    }

    /** Re-discovers the disco ball cells in an already generated world (after a reload). */
    private static void rebuildDiscoBallIndex(ServerLevel level) {
        if (!level.hasChunkAt(new BlockPos(originX, 64, originZ))) {
            return; // origin chunk is not loaded yet - the ball keeps its old cells
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, originX, originZ);
        int cy = Math.min(level.getMaxY() + 1 - 12, ground + 24);
        int r = 5;
        boolean found = false;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(originX + dx, cy + dy, originZ + dz);
                    if (!level.hasChunkAt(pos)) {
                        continue;
                    }
                    Block block = level.getBlockState(pos).getBlock();
                    if (block == Blocks.SHROOMLIGHT || block == Blocks.GLASS) {
                        double a = Math.atan2(dz, dx);
                        discoBallBlocks.add(new DiscoBallBlock(pos, dx, dy, dz,
                                ((int) Math.floor((a / (Math.PI * 2.0)) * 24.0 + 0.5)) & 23));
                        found = true;
                    }
                }
            }
        }
        discoBallSpinning = found;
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
        lavaQueue.clear();
        lavaQueued.clear();
        data.setPendingChunks(queue.size());
        data.setDirty();

        makeBlocksFlammable();
        applyHellRules(level, server);
        ensureGiant(level, originX, originY, originZ);
        ensureBossBar(level);
        DiscoNetwork.broadcast(true);
        announceStart(level, origin);
        return true;
    }

    /**
     * Locks the world into permanent midnight with clear weather and switches on the
     * "hellish" rules (fast random ticks, lava source conversion, global fire spread).
     */
    private static void applyHellRules(ServerLevel level, MinecraftServer server) {
        GameRules rules = level.getGameRules();
        rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.ADVANCE_WEATHER, false, server);
        rules.set(GameRules.RANDOM_TICK_SPEED, 30, server);
        rules.set(GameRules.LAVA_SOURCE_CONVERSION, true, server);
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, server);
        rules.set(GameRules.MOB_GRIEFING, true, server);

        // Permanent midnight: 18000 ticks is the darkest point of the night.
        level.setDayTime(18000L);
        level.setWeatherParameters(0, 0, false, false);
        server.forceTimeSynchronization();
    }

    /** Concrete and our portraits are not flammable in vanilla; here they burn like wood. */
    private static void makeBlocksFlammable() {
        if (Blocks.FIRE instanceof FireBlock fire) {
            fire.setFlammable(Blocks.RED_CONCRETE, 30, 100);
            fire.setFlammable(Blocks.YELLOW_CONCRETE, 30, 100);
            fire.setFlammable(Blocks.BLACK_CONCRETE, 30, 100);
            fire.setFlammable(Blocks.WHITE_CONCRETE, 30, 100);
            for (var holder : FootballDiscoMod.allBlocks()) {
                Block block = holder.get();
                if (block != null) {
                    fire.setFlammable(block, 30, 100);
                }
            }
        }
    }

    private static void rebuildingQueue(int cxCenter, int czCenter) {
        queue.clear();
        int centerCX = Math.floorDiv(cxCenter, 16);
        int centerCZ = Math.floorDiv(czCenter, 16);
        for (int dx = -REWRITE_RADIUS_CHUNKS; dx <= REWRITE_RADIUS_CHUNKS; dx++) {
            for (int dz = -REWRITE_RADIUS_CHUNKS; dz <= REWRITE_RADIUS_CHUNKS; dz++) {
                queue.add(packChunk(centerCX + dx, centerCZ + dz));
            }
        }
    }

    private static long packChunk(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    private static int unpackX(long packed) {
        return (int) (packed >> 32);
    }

    private static int unpackZ(long packed) {
        return (int) packed;
    }

    private static void announceStart(ServerLevel level, BlockPos origin) {
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§c§lАДСКАЯ ФУТБОЛЬНАЯ ДИСКОТЕКА НАЧАЛАСЬ!"));
            player.sendSystemMessage(Component.literal("§6Мир изменяется навсегда."));
        }
        level.playSound(null, origin.getX(), origin.getY(), origin.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.MASTER, 4.0F, 0.7F);
    }

    /** Server tick hook: advances the chunk-by-chunk rewrite, the lava and the show. */
    public static void serverTick(MinecraftServer server) {
        if (!active || world == null) {
            return;
        }
        if (world.getServer() == null) {
            return;
        }
        if (bossBar != null) {
            keepBossBarSynced();
        }
        if (transforming) {
            processQueue();
        }
        if (!lavaQueue.isEmpty()) {
            accelerateLava(world);
        }
        tickCounter++;
        spinDiscoBall(world);
        if (tickCounter % 20 == 0 && !world.players().isEmpty()) {
            foreverShowPulse();
        }
    }

    /** Pushes the boss bar (and the client flag) to players who joined after the event started. */
    private static void keepBossBarSynced() {
        if (bossBar == null || world == null) {
            return;
        }
        for (ServerPlayer player : world.players()) {
            if (!bossBar.getPlayers().contains(player)) {
                bossBar.addPlayer(player);
                DiscoNetwork.sendTo(player, true);
            }
        }
        // Remove players that left this level.
        for (ServerPlayer tracked : new java.util.ArrayList<>(bossBar.getPlayers())) {
            if (!world.players().contains(tracked)) {
                bossBar.removePlayer(tracked);
            }
        }
    }

    private static void processQueue() {
        long deadline = System.nanoTime() + REWRITE_TIME_BUDGET_MS * 1_000_000L;
        int done = 0;
        while (!queue.isEmpty() && done < MAX_CHUNKS_PER_TICK && System.nanoTime() < deadline) {
            long packed = queue.poll();
            rewriteChunk(world, unpackX(packed), unpackZ(packed));
            done++;
        }
        DiscoSavedData data = DiscoSavedData.get(world);
        if (queue.isEmpty()) {
            transforming = false;
            data.setPendingChunks(0);
            data.setDirty();
            world.playSound(null, originX, originY, originZ,
                    SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.MASTER, 4.0F, 1.0F);
            playDiscoMusic(world, originX, originY, originZ);
        } else {
            data.setPendingChunks(queue.size());
            data.setDirty();
        }
    }

    /**
     * Rewrites one chunk: turns the surface into a hellish red/gold football disco floor,
     * places fire and lava pools and (in the centre chunk) the crest and the disco ball.
     */
    private static void rewriteChunk(ServerLevel level, int chunkX, int chunkZ) {
        if (!level.hasChunk(chunkX, chunkZ)) {
            return; // Chunk not loaded -> skip (never force-load: keeps the game smooth).
        }
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        int minY = level.getMinY();
        int maxY = level.getMaxY() + 1;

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

                // Clear two blocks above the floor so the checkerboard is actually visible.
                BlockPos above1 = new BlockPos(x, top + 1, z);
                BlockPos above2 = new BlockPos(x, top + 2, z);
                if (!level.getBlockState(above1).isAir()) {
                    level.setBlock(above1, Blocks.AIR.defaultBlockState(), 2);
                }
                if (!level.getBlockState(above2).isAir()) {
                    level.setBlock(above2, Blocks.AIR.defaultBlockState(), 2);
                }

                if (red && ((x + z) & 3) == 0) {
                    level.setBlock(above1, Blocks.FIRE.defaultBlockState(), 2);
                }

                // Scatter lava pools: roughly 1 in 64 columns gets a source block.
                if (((x * 31 + z * 17) & 63) == 0) {
                    BlockPos lavaPos = new BlockPos(x, top + 1, z);
                    level.setBlock(lavaPos, Blocks.LAVA.defaultBlockState(), 2);
                    enqueueLava(lavaPos);
                }
            }
        }

        // Central decorations, built once when the trigger chunk is processed.
        int centerCX = Math.floorDiv(originX, 16);
        int centerCZ = Math.floorDiv(originZ, 16);
        if (chunkX == centerCX && chunkZ == centerCZ) {
            buildCrest(level, originX, originZ);
            buildDiscoBall(level, originX, originZ);
        }
    }

    private static int findSurfaceY(ServerLevel level, int x, int z, int minY, int maxY) {
        int y = Math.min(level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), maxY - 8) - 1;
        if (y < minY) {
            y = minY;
        }
        return y;
    }

    // ---------------------------------------------------------------------------------------
    // Lava acceleration
    // ---------------------------------------------------------------------------------------

    private static void enqueueLava(BlockPos pos) {
        if (lavaQueue.size() >= MAX_LAVA_QUEUE) {
            return;
        }
        long key = pos.asLong();
        if (lavaQueued.add(key)) {
            lavaQueue.add(pos.immutable());
        }
    }

    /**
     * Vanilla lava only spreads every 30 ticks. While the disco is running we tick the lava
     * blocks around the leading edge ourselves ({@link FluidState#tick}) instead of waiting for
     * vanilla's scheduled tick, so the lava visibly races across the world. Work is bounded per
     * tick ({@code LAVA_STEPS_PER_TICK} + {@code LAVA_TIME_BUDGET_MS} + {@code MAX_LAVA_QUEUE})
     * so it can never lag the server.
     */
    private static void accelerateLava(ServerLevel level) {
        long deadline = System.nanoTime() + LAVA_TIME_BUDGET_MS * 1_000_000L;
        int steps = 0;
        int n = lavaQueue.size();
        while (steps < LAVA_STEPS_PER_TICK && steps < n && System.nanoTime() < deadline && !lavaQueue.isEmpty()) {
            BlockPos pos = lavaQueue.poll();
            lavaQueued.remove(pos.asLong());
            steps++;
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            boolean isLava = fluid.is(FluidTags.LAVA);
            boolean hasLavaNeighbour = false;

            for (Direction dir : Direction.values()) {
                BlockPos np = pos.relative(dir);
                if (!level.hasChunkAt(np)) {
                    continue;
                }
                BlockState ns = level.getBlockState(np);
                FluidState nf = ns.getFluidState();
                if (nf.is(FluidTags.LAVA)) {
                    hasLavaNeighbour = true;
                }
                if (nf.isEmpty() && (ns.isAir() || ns.canBeReplaced())) {
                    if (isLava) {
                        // An empty neighbour of lava: keep it hot so it gets filled quickly.
                        enqueueLava(np);
                    }
                } else if (nf.is(FluidTags.WATER) && isLava) {
                    enqueueLava(np); // water turns to stone, then the next block becomes reachable
                }
            }

            if (isLava) {
                // Tick this lava block right now instead of waiting the vanilla 30 ticks.
                // scheduleTick() would be a no-op here: Level.scheduleTick de-duplicates by
                // position + fluid type, so a tick that is already queued cannot be shortened.
                // Calling FluidState.tick() directly bypasses that queue and makes the lava
                // spread immediately (bounded by LAVA_STEPS_PER_TICK + LAVA_TIME_BUDGET_MS).
                fluid.tick(level, pos, state);
                enqueueLava(pos); // still spreading: keep nudging it
            } else if (hasLavaNeighbour) {
                enqueueLava(pos); // not lava yet but adjacent to it: come back later
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Decorations
    // ---------------------------------------------------------------------------------------

    /**
     * Manchester United style crest, painted flat on the ground around the trigger:
     * a red shield with a yellow/black devil face (17 x 15 blocks).
     */
    private static final String[] CREST = {
            ".....RRRRRRR.....",
            "...RRRRRRRRRRR...",
            "..RRRRRRRRRRRRR..",
            ".RRRKKKRRRKKKRRR.",
            ".RRKKYYYRYYYKKRR.",
            "RRRKKYYYRYYYKKRRR",
            "RRRRRKKKYKKKRRRRR",
            "RRRRRRRYYYRRRRRRR",
            "RRRRRRRYYYRRRRRRR",
            "RRRRRRKKYKKRRRRRR",
            "RRRYYRKKYKKYRYYRR",
            ".RRYYRKKYKKYRYYR.",
            "..RRRRKKYKKRRRR..",
            "...RRRRRRRRRRR...",
            "....RRRRRRRRR...."
    };

    private static void buildCrest(ServerLevel level, int cx, int cz) {
        BlockState red = Blocks.RED_CONCRETE.defaultBlockState();
        BlockState yellow = Blocks.YELLOW_CONCRETE.defaultBlockState();
        BlockState black = Blocks.BLACK_CONCRETE.defaultBlockState();
        int halfW = CREST[0].length() / 2;
        int halfH = CREST.length / 2;
        for (int row = 0; row < CREST.length; row++) {
            String line = CREST[row];
            for (int col = 0; col < line.length(); col++) {
                char c = line.charAt(col);
                if (c == '.') {
                    continue;
                }
                BlockState state = c == 'R' ? red : (c == 'Y' ? yellow : black);
                int x = cx + col - halfW;
                int z = cz + row - halfH;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                BlockPos pos = new BlockPos(x, y, z);
                if (level.hasChunkAt(pos)) {
                    level.setBlock(pos, state, 2);
                }
            }
        }
    }

    /**
     * Huge disco ball: a sphere of glass + shroomlights above the origin. The sphere is
     * recorded so that {@link #spinDiscoBall(ServerLevel)} can rotate its lights around the
     * vertical axis, which makes the ball look like it is turning.
     */
    private static void buildDiscoBall(ServerLevel level, int x, int z) {
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int cy = Math.min(level.getMaxY() + 1 - 12, ground + 24);
        int r = 5;
        discoBallBlocks.clear();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= r * r) {
                        boolean glass = ((dx + dy + dz) & 1) == 0;
                        BlockPos pos = new BlockPos(x + dx, cy + dy, z + dz);
                        if (level.hasChunkAt(pos)) {
                            level.setBlock(pos, glass ? Blocks.GLASS.defaultBlockState()
                                    : Blocks.SHROOMLIGHT.defaultBlockState(), 2);
                        }
                        // Every cell of the sphere takes part in the rotation pattern: as the
                        // phase moves, a vertical band of light travels around the globe.
                        double a = Math.atan2(dz, dx);
                        discoBallBlocks.add(new DiscoBallBlock(pos, dx, dy, dz,
                                ((int) Math.floor((a / (Math.PI * 2.0)) * 24.0 + 0.5)) & 23));
                    }
                }
            }
        }
        discoBallSpinning = true;
    }

    /** One lit cube of the disco ball; {@code angleIndex} is its angle slot around the ball. */
    private record DiscoBallBlock(BlockPos pos, int dx, int dy, int dz, int angleIndex) {
    }

    /**
     * Rotates the light pattern of the disco ball: every 4 ticks the "phase" of the globe
     * moves one step, so cells switch between glass and shroomlight and the ball reads as
     * spinning. Bounded to a handful of block updates per tick.
     */
    private static void spinDiscoBall(ServerLevel level) {
        if (!discoBallSpinning || discoBallBlocks.isEmpty()) {
            return;
        }
        if (++discoBallPhaseTicks < 4) {
            return;
        }
        discoBallPhaseTicks = 0;
        discoBallAngle = (discoBallAngle + 1) & 23;
        int changed = 0;
        for (DiscoBallBlock cell : new ArrayList<>(discoBallBlocks)) {
            // A 3-cell-wide band of light travels around the globe as the phase changes,
            // with a second fainter band on the opposite side for extra sparkle.
            int d = (cell.angleIndex() - discoBallAngle + 24) % 24;
            boolean lit = d < 3 || (d >= 12 && d < 14);
            BlockPos p = cell.pos();
            if (!level.hasChunkAt(p)) {
                continue;
            }
            BlockState want = lit ? Blocks.SHROOMLIGHT.defaultBlockState()
                    : Blocks.GLASS.defaultBlockState();
            if (!level.getBlockState(p).is(want.getBlock())) {
                level.setBlock(p, want, 2);
                if (++changed >= 24) {
                    break;
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // The giant dancer
    // ---------------------------------------------------------------------------------------

    /** Spawns the giant Brian Mbeumo if it is not already present in this level. */
    public static void ensureGiant(ServerLevel level, int x, int y, int z) {
        EntityType<GiantMbeumo> type = ModEntities.GIANT_MBEUMO.get();
        if (type == null) {
            return;
        }
        var existing = level.getEntities(type, e -> e.isAlive());
        if (!existing.isEmpty()) {
            return;
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        GiantMbeumo giant = type.create(level, EntitySpawnReason.EVENT);
        if (giant == null) {
            return;
        }
        giant.snapTo(x + 0.5D, ground + 1.0D, z + 0.5D, 180.0F, 0.0F);
        giant.setDancing(true);
        giant.setPersistenceRequired();
        giant.setInvulnerable(true);
        level.addFreshEntity(giant);
        level.playSound(null, x, ground + 4, z, SoundEvents.WARDEN_ROAR, SoundSource.MASTER, 3.0F, 0.6F);
    }

    // ---------------------------------------------------------------------------------------
    // The boss bar that turns the sky black
    // ---------------------------------------------------------------------------------------

    /**
     * Creates the permanent boss bar. With {@code createWorldFog = true} vanilla skips the
     * entire sky pass ({@code shouldRenderSky = false}) and shrinks the fog to 10..96 blocks,
     * which is the closest thing to "black sky" available without a data pack or mixin.
     */
    private static void ensureBossBar(ServerLevel level) {
        if (bossBar == null) {
            bossBar = new ServerBossEvent(
                    Component.literal("§c§lАДСКАЯ ФУТБОЛЬНАЯ ДИСКОТЕКА"),
                    BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.NOTCHED_10);
            bossBar.setProgress(1.0F);
            bossBar.setCreateWorldFog(true);
        }
        for (ServerPlayer player : level.players()) {
            bossBar.addPlayer(player);
        }
    }

    // ---------------------------------------------------------------------------------------
    // Music and ambient show
    // ---------------------------------------------------------------------------------------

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
            world.sendParticles(red ? ParticleTypes.FLAME : ParticleTypes.END_ROD,
                    px, py, pz, 30, 4.0, 2.0, 4.0, 0.05);
            if (particles % 3 == 0) {
                world.playSound(null, px, py, pz,
                        SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.MUSIC, 1.2F, 0.8F);
            }
        }
        // Musical notes rising around the giant dancer, so the star of the show stays lively.
        world.sendParticles(ParticleTypes.NOTE, originX + 0.5, originY + 16.0, originZ + 0.5,
                12, 6.0, 4.0, 6.0, 0.0);
        world.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, originX + 0.5, originY + 10.0, originZ + 0.5,
                8, 5.0, 3.0, 5.0, 0.02);
    }
}
