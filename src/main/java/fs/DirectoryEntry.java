package fs;

/**
 * In-memory representation of a directory entry.
 * 
 * <p>Each directory entry occupies 16 bytes on disk:
 * <ul>
 *   <li>TYPE: 1 byte ('F'=free, 'D'=subdirectory, 'U'=user data file)</li>
 *   <li>NAME: 9 bytes (ASCII, left-justified, space-padded)</li>
 *   <li>LINK: 4 bytes (int32, big-endian) - first block of directory/file</li>
 *   <li>SIZE: 2 bytes (int16, big-endian) - bytes used in last block (0-504 for files, 0 for directories)</li>
 * </ul>
 * 
 * <p>Total: 16 bytes per entry. With 31 entries per directory block,
 * entries occupy 496 bytes, leaving 16 bytes for the directory block header.
 */
public record DirectoryEntry(char type, String name, int link, short size) {
    /**
     * Type constant for a free (unused) entry.
     */
    public static final char TYPE_FREE = 'F';
    
    /**
     * Type constant for a subdirectory entry.
     */
    public static final char TYPE_DIRECTORY = 'D';
    
    /**
     * Type constant for a user data file entry.
     */
    public static final char TYPE_USER_FILE = 'U';
    
    /**
     * Creates a free entry (unused slot in directory block).
     * 
     * @return a free entry
     */
    public static DirectoryEntry free() {
        return new DirectoryEntry(TYPE_FREE, "", 0, (short) 0);
    }
    
    /**
     * Checks if this entry is free (unused).
     * 
     * @return true if type is 'F'
     */
    public boolean isFree() {
        return type == TYPE_FREE;
    }
    
    /**
     * Checks if this entry is a directory.
     * 
     * @return true if type is 'D'
     */
    public boolean isDirectory() {
        return type == TYPE_DIRECTORY;
    }
    
    /**
     * Checks if this entry is a user data file.
     * 
     * @return true if type is 'U'
     */
    public boolean isUserFile() {
        return type == TYPE_USER_FILE;
    }
    
    /**
     * Validates that the entry's fields are consistent.
     * 
     * @return true if valid
     */
    public boolean isValid() {
        if (type == TYPE_FREE) {
            return link == 0 && size == 0;
        }
        return type == TYPE_DIRECTORY || type == TYPE_USER_FILE;
    }
}

