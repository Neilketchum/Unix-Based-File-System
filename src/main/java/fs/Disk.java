package fs;

/**
 * Memory-backed disk simulator with 100 blocks of 512 bytes each (50 KiB total).
 * 
 * <p>This class provides the only interface for reading and writing disk blocks.
 * All file system operations must use DREAD and DWRITE to access the disk.
 * 
 * <p>The disk is initialized as a contiguous byte array. Block indices range
 * from 0 to 99. Each block is exactly 512 bytes.
 * 
 * <p>Invariants:
 * <ul>
 *   <li>disk contains exactly 51200 bytes (100 blocks × 512 bytes)</li>
 *   <li>all block indices are validated to be in range [0, 99]</li>
 *   <li>all reads/writes operate on exactly 512-byte chunks</li>
 * </ul>
 */
public final class Disk {
    private static final int TOTAL_BLOCKS = 100;
    private static final int BLOCK_SIZE = 512;
    private static final int TOTAL_SIZE = TOTAL_BLOCKS * BLOCK_SIZE;
    
    private final byte[] disk;
    
    /**
     * Constructs a new, zero-initialized disk.
     */
    public Disk() {
        this.disk = new byte[TOTAL_SIZE];
    }
    
    /**
     * Reads a block from disk.
     * 
     * @param blockIndex the block index (0-99)
     * @return a new byte array containing the block's data (512 bytes)
     * @throws IllegalArgumentException if blockIndex is out of range
     */
    public byte[] DREAD(int blockIndex) {
        validateBlockIndex(blockIndex);
        byte[] block = new byte[BLOCK_SIZE];
        System.arraycopy(disk, blockIndex * BLOCK_SIZE, block, 0, BLOCK_SIZE);
        return block;
    }
    
    /**
     * Writes a block to disk.
     * 
     * @param blockIndex the block index (0-99)
     * @param data the data to write (must be exactly 512 bytes)
     * @throws IllegalArgumentException if blockIndex is out of range or data length is not 512
     */
    public void DWRITE(int blockIndex, byte[] data) {
        validateBlockIndex(blockIndex);
        if (data.length != BLOCK_SIZE) {
            throw new IllegalArgumentException(
                "Block data must be exactly " + BLOCK_SIZE + " bytes, got " + data.length);
        }
        System.arraycopy(data, 0, disk, blockIndex * BLOCK_SIZE, BLOCK_SIZE);
    }
    
    /**
     * Validates that a block index is in the valid range.
     * 
     * @param blockIndex the block index to validate
     * @throws IllegalArgumentException if blockIndex is out of range
     */
    private void validateBlockIndex(int blockIndex) {
        if (blockIndex < 0 || blockIndex >= TOTAL_BLOCKS) {
            throw new IllegalArgumentException(
                "Block index must be in range [0, " + (TOTAL_BLOCKS - 1) + "], got " + blockIndex);
        }
    }
    
    /**
     * Returns the total number of blocks on the disk.
     * 
     * @return the total block count (100)
     */
    public int getTotalBlocks() {
        return TOTAL_BLOCKS;
    }
    
    /**
     * Returns the size of each block in bytes.
     * 
     * @return the block size (512)
     */
    public int getBlockSize() {
        return BLOCK_SIZE;
    }
}

