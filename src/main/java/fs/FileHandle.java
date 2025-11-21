package fs;

/**
 * Represents an open file handle with mode, file pointer, and cached block information.
 * 
 * <p>Maintains the state necessary for reading and writing:
 * <ul>
 *   <li>mode: 'I' (input/read-only), 'O' (output/write-only), 'U' (update/read-write)</li>
 *   <li>pointer: current byte offset in the file (0-based)</li>
 *   <li>directory entry: the entry pointing to this file</li>
 *   <li>file path: the path to this file (for updating directory entries)</li>
 *   <li>cached block: current block index and offset within that block</li>
 * </ul>
 * 
 * <p>The cached block information optimizes seeks and reads/writes by avoiding
 * full chain traversal when the pointer hasn't moved far.
 */
public final class FileHandle {
    private final char mode;
    private final DirectoryEntry entry;
    private final String filePath;
    private int pointer;
    private int currentBlock;
    private int currentBlockOffset; // Offset within current block (0-503)
    
    /**
     * Mode constant for input (read-only).
     */
    public static final char MODE_INPUT = 'I';
    
    /**
     * Mode constant for output (write-only, append).
     */
    public static final char MODE_OUTPUT = 'O';
    
    /**
     * Mode constant for update (read-write).
     */
    public static final char MODE_UPDATE = 'U';
    
    /**
     * Constructs a new file handle.
     * 
     * @param mode the access mode ('I', 'O', or 'U')
     * @param entry the directory entry for this file
     * @param filePath the path to this file
     * @param pointer the initial file pointer position
     */
    public FileHandle(char mode, DirectoryEntry entry, String filePath, int pointer) {
        this.mode = mode;
        this.entry = entry;
        this.filePath = filePath;
        this.pointer = pointer;
        this.currentBlock = entry.link();
        this.currentBlockOffset = 0;
    }
    
    /**
     * Gets the file path.
     * 
     * @return the file path
     */
    public String filePath() {
        return filePath;
    }
    
    /**
     * Gets the access mode.
     * 
     * @return 'I', 'O', or 'U'
     */
    public char mode() {
        return mode;
    }
    
    /**
     * Gets the directory entry.
     * 
     * @return the directory entry
     */
    public DirectoryEntry entry() {
        return entry;
    }
    
    /**
     * Gets the current file pointer position.
     * 
     * @return the byte offset (0-based)
     */
    public int pointer() {
        return pointer;
    }
    
    /**
     * Sets the file pointer position.
     * 
     * @param pointer the new byte offset
     */
    public void setPointer(int pointer) {
        this.pointer = pointer;
        // Reset cache - will be recomputed on next access
        this.currentBlock = entry.link();
        this.currentBlockOffset = 0;
    }
    
    /**
     * Gets the cached current block index.
     * 
     * @return the block index
     */
    public int currentBlock() {
        return currentBlock;
    }
    
    /**
     * Sets the cached current block index.
     * 
     * @param blockIndex the block index
     */
    public void setCurrentBlock(int blockIndex) {
        this.currentBlock = blockIndex;
    }
    
    /**
     * Gets the cached offset within the current block.
     * 
     * @return the offset (0-503)
     */
    public int currentBlockOffset() {
        return currentBlockOffset;
    }
    
    /**
     * Sets the cached offset within the current block.
     * 
     * @param offset the offset (0-503)
     */
    public void setCurrentBlockOffset(int offset) {
        this.currentBlockOffset = offset;
    }
    
    /**
     * Checks if this handle is in read mode.
     * 
     * @return true if mode is 'I' or 'U'
     */
    public boolean canRead() {
        return mode == MODE_INPUT || mode == MODE_UPDATE;
    }
    
    /**
     * Checks if this handle is in write mode.
     * 
     * @return true if mode is 'O' or 'U'
     */
    public boolean canWrite() {
        return mode == MODE_OUTPUT || mode == MODE_UPDATE;
    }
}

