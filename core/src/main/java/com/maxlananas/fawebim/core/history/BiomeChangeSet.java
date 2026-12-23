package com.maxlananas.fawebim.core.history;

import com.maxlananas.fawebim.core.world.PackedBlockArray;

/**
 * The recorded biome changes of one chunk section.
 *
 * <p>Minecraft keeps one biome per block since 26.4, so a section holds up to
 * 4096 changes where the 4x4x4 cells before it held 64. Nearly all of them say
 * the same two biomes, so what a block had and what it was given are packed the
 * way the blocks of a section are: a full section costs under three kilobytes
 * instead of the forty-eight three plain arrays would take, which is what a
 * {@code //setbiome} over whole columns is made of.</p>
 *
 * <p>A block written twice keeps the biome it had first and the one it was
 * given last.</p>
 */
public final class BiomeChangeSet {

    private final PackedBlockArray before = new PackedBlockArray(1);
    private final PackedBlockArray after = new PackedBlockArray(1);
    private int size;
    private final int chunkX;
    private final int chunkZ;
    private final int sectionY;

    public BiomeChangeSet(int chunkX, int chunkZ, int sectionY) {
        // sectionY is the section index, as in ChangeSet.
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.sectionY = sectionY;
    }

    public int chunkX() {
        return chunkX;
    }

    public int chunkZ() {
        return chunkZ;
    }

    public int sectionY() {
        return sectionY;
    }

    /** The bytes this set keeps: its two packed arrays, as {@link ChangeSet#bytes()}. */
    public long bytes() {
        return before.bytes() + after.bytes();
    }

    /** How many blocks have a change here. */
    public int size() {
        return size;
    }

    /** Records a change; returns true for the first one of a block. */
    public boolean add(int x, int y, int z, int previous, int current) {
        int index = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
        after.put(index, current);
        if (before.isWritten(index)) {
            return false;
        }
        before.put(index, previous);
        size++;
        return true;
    }

    /** Receives one block and a biome; returning true counts it. */
    @FunctionalInterface
    public interface Visitor {

        boolean visit(int x, int y, int z, int biomeId);
    }

    /**
     * Hands over every changed block with the biome it had, or the one it was
     * given.
     *
     * @return how many visits reported true
     */
    public int forEach(boolean previous, Visitor visitor) {
        PackedBlockArray values = previous ? before : after;
        int baseX = chunkX << 4;
        int baseY = sectionY << 4;
        int baseZ = chunkZ << 4;
        int[] counted = {0};
        values.forEachWritten(index -> {
            if (visitor.visit(baseX + (index & 15), baseY + (index >> 8), baseZ + (index >> 4 & 15),
                    values.get(index))) {
                counted[0]++;
            }
        });
        return counted[0];
    }

    /** The changed blocks as {@code y << 8 | z << 4 | x}, in that order, as the snapshot file writes them. */
    public int[] cells() {
        int[] cells = new int[size];
        int[] at = {0};
        before.forEachWritten(index -> cells[at[0]++] = index);
        return cells;
    }

    /** The biomes the blocks of {@link #cells()} had. */
    public int[] before() {
        return column(before);
    }

    /** The biomes the blocks of {@link #cells()} were given. */
    public int[] after() {
        return column(after);
    }

    private int[] column(PackedBlockArray values) {
        int[] column = new int[size];
        int[] at = {0};
        values.forEachWritten(index -> column[at[0]++] = values.get(index));
        return column;
    }
}
