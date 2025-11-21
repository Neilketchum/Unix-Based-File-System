package fs;

/**
 * In-memory representation of a data block.
 * 
 * <p>A data block contains:
 * <ul>
 *   <li>BACK: previous data block index (0 if first in chain)</li>
 *   <li>FRWD: next data block index (0 if last in chain)</li>
 *   <li>USER_DATA: 504 bytes of payload</li>
 * </ul>
 * 
 * <p>Data blocks form a linked list via BACK and FRWD pointers.
 * All blocks in a file are full (504 bytes used) except the last block,
 * whose actual used byte count is stored in the directory entry's SIZE field.
 */
public record DataBlock(int back, int frwd, byte[] userData) {
    private static final int USER_DATA_SIZE = 504;
    
    /**
     * Creates a new, zero-initialized data block.
     * 
     * @param back the previous block index
     * @param frwd the next block index
     * @return a new data block
     */
    public static DataBlock create(int back, int frwd) {
        return new DataBlock(back, frwd, new byte[USER_DATA_SIZE]);
    }
    
    /**
     * Creates a data block with the specified user data.
     * 
     * @param back the previous block index
     * @param frwd the next block index
     * @param userData the user data (will be copied to size 504)
     * @return a new data block
     */
    public static DataBlock create(int back, int frwd, byte[] userData) {
        byte[] data = new byte[USER_DATA_SIZE];
        if (userData != null) {
            System.arraycopy(userData, 0, data, 0, 
                           Math.min(userData.length, USER_DATA_SIZE));
        }
        return new DataBlock(back, frwd, data);
    }
    
    /**
     * Returns the maximum user data size.
     * 
     * @return 504 bytes
     */
    public static int getUserDataSize() {
        return USER_DATA_SIZE;
    }
    
    /**
     * Checks if this is the first block in a chain.
     * 
     * @return true if back is 0
     */
    public boolean isFirst() {
        return back == 0;
    }
    
    /**
     * Checks if this is the last block in a chain.
     * 
     * @return true if frwd is 0
     */
    public boolean isLast() {
        return frwd == 0;
    }
}

