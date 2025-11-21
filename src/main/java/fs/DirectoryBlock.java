package fs;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory representation of a directory block.
 * 
 * <p>A directory block contains a header with linking information and
 * exactly 31 directory entries. Directory blocks form a linked list via
 * the FRWD field to support directories larger than 31 entries.
 * 
 * <p>Header fields:
 * <ul>
 *   <li>BACK: previous directory block (0 for root block 0)</li>
 *   <li>FRWD: next directory block (0 if last in chain)</li>
 *   <li>FREE: head of free list (only valid in root block 0)</li>
 * </ul>
 * 
 * <p>The entries list may contain both used and free entries, but
 * maintains exactly 31 entries total to match the disk layout.
 */
public record DirectoryBlock(int back, int frwd, int free, List<DirectoryEntry> entries) {
    private static final int ENTRIES_PER_BLOCK = 31;
    
    /**
     * Creates a new directory block with empty entries.
     * 
     * @param back the previous block index
     * @param frwd the next block index
     * @param free the free list head (only meaningful for root block 0)
     * @return a new directory block
     */
    public static DirectoryBlock create(int back, int frwd, int free) {
        List<DirectoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < ENTRIES_PER_BLOCK; i++) {
            entries.add(DirectoryEntry.free());
        }
        return new DirectoryBlock(back, frwd, free, entries);
    }
    
    /**
     * Finds an entry by name in this directory block.
     * 
     * @param name the name to search for (normalized, uppercase)
     * @return the entry if found, null otherwise
     */
    public DirectoryEntry findEntry(String name) {
        for (DirectoryEntry entry : entries) {
            if (!entry.isFree() && entry.name().equals(name)) {
                return entry;
            }
        }
        return null;
    }
    
    /**
     * Finds a free entry slot in this directory block.
     * 
     * @return the index of a free entry, or -1 if block is full
     */
    public int findFreeEntryIndex() {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).isFree()) {
                return i;
            }
        }
        return -1;
    }
    
    /**
     * Checks if this directory block has any free entry slots.
     * 
     * @return true if there is at least one free entry
     */
    public boolean hasFreeEntry() {
        return findFreeEntryIndex() >= 0;
    }
    
    /**
     * Replaces an entry at the specified index.
     * 
     * @param index the entry index (0-30)
     * @param entry the new entry
     * @return a new DirectoryBlock with the updated entry
     */
    public DirectoryBlock withEntry(int index, DirectoryEntry entry) {
        // Ensure we have exactly 31 entries
        List<DirectoryEntry> newEntries = new ArrayList<>();
        for (int i = 0; i < ENTRIES_PER_BLOCK; i++) {
            if (i < entries.size()) {
                newEntries.add(entries.get(i));
            } else {
                newEntries.add(DirectoryEntry.free());
            }
        }
        
        // Replace the entry at the specified index
        if (index >= 0 && index < ENTRIES_PER_BLOCK) {
            newEntries.set(index, entry);
        }
        
        return new DirectoryBlock(back, frwd, free, newEntries);
    }
    
    /**
     * Marks an entry as free at the specified index.
     * 
     * @param index the entry index to free
     * @return a new DirectoryBlock with the entry freed
     */
    public DirectoryBlock freeEntry(int index) {
        return withEntry(index, DirectoryEntry.free());
    }
}

