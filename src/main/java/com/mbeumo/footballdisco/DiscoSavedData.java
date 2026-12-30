package com.mbeumo.footballdisco;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * Persistent record of the irreversible event. Stored as {@code data/footballdisco_disco.dat}
 * in the world folder; survives game restarts.
 */
public final class DiscoSavedData extends SavedData {
    public static final Codec<DiscoSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("disco_started", false).forGetter(d -> d.discoStarted),
            Codec.INT.optionalFieldOf("origin_x", 0).forGetter(d -> d.originX),
            Codec.INT.optionalFieldOf("origin_y", 0).forGetter(d -> d.originY),
            Codec.INT.optionalFieldOf("origin_z", 0).forGetter(d -> d.originZ),
            Codec.INT.optionalFieldOf("pending_chunks", 0).forGetter(d -> d.pendingChunks)
    ).apply(instance, DiscoSavedData::new));

    public static final SavedDataType<DiscoSavedData> TYPE = new SavedDataType<>(
            "footballdisco_disco", DiscoSavedData::new, CODEC, DataFixTypes.SAVED_DATA_RAIDS);

    private boolean discoStarted;
    private int originX;
    private int originY;
    private int originZ;
    private int pendingChunks;

    public DiscoSavedData() {
    }

    private DiscoSavedData(boolean discoStarted, int originX, int originY, int originZ, int pendingChunks) {
        this.discoStarted = discoStarted;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.pendingChunks = pendingChunks;
    }

    public static DiscoSavedData get(ServerLevel level) {
        DimensionDataStorage storage = level.getDataStorage();
        return storage.computeIfAbsent(TYPE);
    }

    public boolean isDiscoStarted() {
        return this.discoStarted;
    }

    public void setDiscoStarted(boolean value) {
        this.discoStarted = value;
        this.setDirty();
    }

    public int getOriginX() {
        return this.originX;
    }

    public int getOriginY() {
        return this.originY;
    }

    public int getOriginZ() {
        return this.originZ;
    }

    public void setOrigin(int x, int y, int z) {
        this.originX = x;
        this.originY = y;
        this.originZ = z;
        this.setDirty();
    }

    public BlockPos getOrigin() {
        return new BlockPos(this.originX, this.originY, this.originZ);
    }

    public int getPendingChunks() {
        return this.pendingChunks;
    }

    public void setPendingChunks(int value) {
        this.pendingChunks = value;
        this.setDirty();
    }
}
