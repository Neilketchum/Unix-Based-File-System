package fs;

/**
 * Manages the free block linked list.
 * 
 * <p>The free list is maintained as a linked list of unused blocks.
 * Each free block uses its FRWD field to point to the next free block.
 * The head of the free list is stored in the root directory block's FREE field.
 * 
 * <p>Invariants:
 * <ul>
 *   <li>The free list head is always valid (0-99) or 0 if empty</li>
 *   <li>Allocated blocks are zero-initialized before use</li>
 *   <li>Freed blocks are linked to the front of the free list</li>
 * </ul>
 */
public final class FreeList {
    private final Disk disk;
    private int head; // Head of free list (stored in root block 0)
    
    /**
     * Constructs a free list manager.
     * 
     * @param disk the disk instance
     */
    public FreeList(Disk disk) {
        this.disk = disk;
        this.head = 0;
    }
    
    /**
     * Initializes the free list on a fresh disk.
     * 
     * <p>Reserves block 0 for the root directory and puts blocks 1-99
     * into the free list. Each free block's FRWD points to the next free block.
     * 
     * @return the block index of the head of the free list (1)
     */
    public int initialize() {
        // Block 0 is reserved for root directory
        // Blocks 1-99 go into free list
        if (getTotalBlocks() <= 1) {
            head = 0;
            return head;
        }
        
        // Link blocks 1 through 98 (each points to next)
        for (int i = 1; i < getTotalBlocks() - 1; i++) {
            byte[] block = new byte[512];
            // Set FRWD to next block (i+1)
            block[4] = (byte) ((i + 1) >>> 24);
            block[5] = (byte) ((i + 1) >>> 16);
            block[6] = (byte) ((i + 1) >>> 8);
            block[7] = (byte) (i + 1);
            // BACK doesn't matter for free blocks, but set to 0
            disk.DWRITE(i, block);
        }
        
        // Last free block (99) has FRWD = 0
        byte[] lastBlock = new byte[512];
        lastBlock[4] = 0;
        lastBlock[5] = 0;
        lastBlock[6] = 0;
        lastBlock[7] = 0;
        disk.DWRITE(getTotalBlocks() - 1, lastBlock);
        
        // Head is block 1
        head = 1;
        return head;
    }
    
    /**
     * Sets the head of the free list (used when loading from disk).
     * 
     * @param head the new head block index
     */
    public void setHead(int head) {
        this.head = head;
    }
    
    /**
     * Gets the current head of the free list.
     * 
     * @return the head block index (0 if empty)
     */
    public int getHead() {
        return head;
    }
    
    /**
     * Allocates a block from the free list.
     * 
     * <p>Removes the head block from the free list and returns it.
     * The block is zero-initialized before being returned.
     * 
     * @return the allocated block index, or -1 if no blocks available
     */
    public int allocate() {
        if (head == 0) {
            return -1; // No free blocks
        }
        
        // Pop head
        int allocated = head;
        byte[] headBlock = disk.DREAD(head);
        
        // Extract FRWD (next free block)
        int nextHead = (headBlock[4] & 0xFF) << 24 |
                      (headBlock[5] & 0xFF) << 16 |
                      (headBlock[6] & 0xFF) << 8 |
                      (headBlock[7] & 0xFF);
        
        head = nextHead;
        
        // Zero-initialize the allocated block
        disk.DWRITE(allocated, new byte[512]);
        
        return allocated;
    }
    
    /**
     * Frees a block by adding it to the front of the free list.
     * 
     * <p>Sets the block's FRWD to the current head, then makes this block
     * the new head.
     * 
     * @param blockIndex the block index to free
     */
    public void free(int blockIndex) {
        if (blockIndex == 0) {
            return; // Cannot free block 0 (root directory)
        }
        
        // Prepare block: set FRWD to current head, BACK to 0
        byte[] block = new byte[512];
        block[4] = (byte) (head >>> 24);
        block[5] = (byte) (head >>> 16);
        block[6] = (byte) (head >>> 8);
        block[7] = (byte) head;
        // BACK stays 0
        disk.DWRITE(blockIndex, block);
        
        // Update head
        head = blockIndex;
    }
    
    /**
     * Frees a chain of blocks (for data file chains).
     * 
     * <p>First collects all block indices in the chain, then frees them
     * in reverse order to maintain free list consistency.
     * 
     * @param firstBlock the first block index in the chain (or 0 if empty)
     */
    public void freeChain(int firstBlock) {
        if (firstBlock == 0) {
            return;
        }
        
        // Collect all block indices in the chain
        java.util.ArrayList<Integer> blocks = new java.util.ArrayList<>();
        int current = firstBlock;
        while (current != 0 && blocks.size() < getTotalBlocks()) {
            blocks.add(current);
            byte[] block = disk.DREAD(current);
            // Extract FRWD (next block)
            int next = (block[4] & 0xFF) << 24 |
                      (block[5] & 0xFF) << 16 |
                      (block[6] & 0xFF) << 8 |
                      (block[7] & 0xFF);
            current = next;
            if (next == firstBlock) {
                // Cycle detection
                break;
            }
        }
        
        // Free all blocks (order doesn't matter for correctness,
        // but freeing in reverse order is more efficient)
        for (int i = blocks.size() - 1; i >= 0; i--) {
            free(blocks.get(i));
        }
    }
    
    /**
     * Counts the number of free blocks in the free list.
     * 
     * @return the count of free blocks
     */
    public int count() {
        int count = 0;
        int current = head;
        while (current != 0) {
            count++;
            byte[] block = disk.DREAD(current);
            int next = (block[4] & 0xFF) << 24 |
                      (block[5] & 0xFF) << 16 |
                      (block[6] & 0xFF) << 8 |
                      (block[7] & 0xFF);
            if (next == current || count > getTotalBlocks()) {
                // Cycle detection (shouldn't happen)
                break;
            }
            current = next;
        }
        return count;
    }
    
    /**
     * Gets the total number of blocks on the disk.
     * 
     * @return the total block count (100)
     */
    private int getTotalBlocks() {
        return disk.getTotalBlocks();
    }
}

