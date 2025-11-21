package fs;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import util.Strings;

/**
 * Encodes and decodes directory blocks and data blocks to/from 512-byte disk blocks.
 * 
 * <p>Uses big-endian byte order for all integer fields as specified.
 * 
 * <p>Directory block layout (512 bytes total):
 * <ul>
 *   <li>Offset 0-3: BACK (int32) - previous directory block (0 for root)</li>
 *   <li>Offset 4-7: FRWD (int32) - next directory block (0 if last)</li>
 *   <li>Offset 8-11: FREE (int32) - head of free list (only valid in block 0)</li>
 *   <li>Offset 12-15: FILLER (4 bytes) - unused, set to 0</li>
 *   <li>Offset 16-511: 31 directory entries, each 16 bytes</li>
 * </ul>
 * 
 * <p>Data block layout (512 bytes total):
 * <ul>
 *   <li>Offset 0-3: BACK (int32) - previous data block (0 if first)</li>
 *   <li>Offset 4-7: FRWD (int32) - next data block (0 if last)</li>
 *   <li>Offset 8-511: USER_DATA (504 bytes) - file payload</li>
 * </ul>
 */
public final class BlockCodec {
    private static final int BLOCK_SIZE = 512;
    private static final int ENTRY_SIZE = 16;
    private static final int ENTRIES_PER_BLOCK = 31;
    private static final int HEADER_SIZE = 16;
    private static final ByteOrder BYTE_ORDER = ByteOrder.BIG_ENDIAN;
    
    // Directory block offsets
    private static final int OFFSET_BACK = 0;
    private static final int OFFSET_FRWD = 4;
    private static final int OFFSET_FREE = 8;
    private static final int OFFSET_FILLER = 12;
    private static final int OFFSET_ENTRIES = 16;
    
    // Data block offsets
    private static final int OFFSET_DATA_BACK = 0;
    private static final int OFFSET_DATA_FRWD = 4;
    private static final int OFFSET_USER_DATA = 8;
    private static final int USER_DATA_SIZE = 504;
    
    // Entry offsets (within entry)
    private static final int ENTRY_OFFSET_TYPE = 0;
    private static final int ENTRY_OFFSET_NAME = 1;
    private static final int ENTRY_OFFSET_LINK = 10;
    private static final int ENTRY_OFFSET_SIZE = 14;
    
    private BlockCodec() {
        // Utility class - no instantiation
    }
    
    /**
     * Encodes a directory block to a 512-byte disk block.
     * 
     * @param block the directory block to encode
     * @param includeFree whether to include FREE field (only true for root block 0)
     * @return the encoded 512-byte block
     */
    public static byte[] encodeDirectoryBlock(DirectoryBlock block, boolean includeFree) {
        byte[] data = new byte[BLOCK_SIZE];
        ByteBuffer buf = ByteBuffer.wrap(data).order(BYTE_ORDER);
        
        // Header
        buf.putInt(OFFSET_BACK, block.back());
        buf.putInt(OFFSET_FRWD, block.frwd());
        if (includeFree) {
            buf.putInt(OFFSET_FREE, block.free());
        }
        // FILLER remains zero (already initialized)
        
        // Entries (31 entries × 16 bytes = 496 bytes)
        List<DirectoryEntry> entries = block.entries();
        int entryOffset = OFFSET_ENTRIES;
        for (int i = 0; i < ENTRIES_PER_BLOCK; i++) {
            DirectoryEntry entry = (i < entries.size()) ? entries.get(i) : DirectoryEntry.free();
            encodeEntry(buf, entryOffset, entry);
            entryOffset += ENTRY_SIZE;
        }
        
        return data;
    }
    
    /**
     * Decodes a 512-byte disk block into a directory block.
     * 
     * @param data the 512-byte block to decode
     * @param includeFree whether to read FREE field (only true for root block 0)
     * @return the decoded directory block
     */
    public static DirectoryBlock decodeDirectoryBlock(byte[] data, boolean includeFree) {
        if (data.length != BLOCK_SIZE) {
            throw new IllegalArgumentException("Block must be exactly " + BLOCK_SIZE + " bytes");
        }
        
        ByteBuffer buf = ByteBuffer.wrap(data).order(BYTE_ORDER);
        
        // Header
        int back = buf.getInt(OFFSET_BACK);
        int frwd = buf.getInt(OFFSET_FRWD);
        int free = includeFree ? buf.getInt(OFFSET_FREE) : 0;
        
        // Entries - always decode all 31 entries
        List<DirectoryEntry> entries = new ArrayList<>();
        int entryOffset = OFFSET_ENTRIES;
        for (int i = 0; i < ENTRIES_PER_BLOCK; i++) {
            DirectoryEntry entry = decodeEntry(buf, entryOffset);
            entries.add(entry); // Always add all entries (both free and non-free)
            entryOffset += ENTRY_SIZE;
        }
        
        // Ensure we have exactly 31 entries
        if (entries.size() != ENTRIES_PER_BLOCK) {
            throw new IllegalStateException("Decoded " + entries.size() + " entries, expected " + ENTRIES_PER_BLOCK);
        }
        
        return new DirectoryBlock(back, frwd, free, entries);
    }
    
    /**
     * Encodes a data block to a 512-byte disk block.
     * 
     * @param block the data block to encode
     * @return the encoded 512-byte block
     */
    public static byte[] encodeDataBlock(DataBlock block) {
        byte[] data = new byte[BLOCK_SIZE];
        ByteBuffer buf = ByteBuffer.wrap(data).order(BYTE_ORDER);
        
        buf.putInt(OFFSET_DATA_BACK, block.back());
        buf.putInt(OFFSET_DATA_FRWD, block.frwd());
        
        byte[] userData = block.userData();
        System.arraycopy(userData, 0, data, OFFSET_USER_DATA, 
                         Math.min(userData.length, USER_DATA_SIZE));
        // Rest remains zero-initialized
        
        return data;
    }
    
    /**
     * Decodes a 512-byte disk block into a data block.
     * 
     * @param data the 512-byte block to decode
     * @return the decoded data block
     */
    public static DataBlock decodeDataBlock(byte[] data) {
        if (data.length != BLOCK_SIZE) {
            throw new IllegalArgumentException("Block must be exactly " + BLOCK_SIZE + " bytes");
        }
        
        ByteBuffer buf = ByteBuffer.wrap(data).order(BYTE_ORDER);
        
        int back = buf.getInt(OFFSET_DATA_BACK);
        int frwd = buf.getInt(OFFSET_DATA_FRWD);
        
        byte[] userData = new byte[USER_DATA_SIZE];
        System.arraycopy(data, OFFSET_USER_DATA, userData, 0, USER_DATA_SIZE);
        
        return new DataBlock(back, frwd, userData);
    }
    
    /**
     * Encodes a directory entry into the buffer at the specified offset.
     * 
     * @param buf the byte buffer
     * @param offset the starting offset for the entry (16 bytes)
     * @param entry the entry to encode
     */
    private static void encodeEntry(ByteBuffer buf, int offset, DirectoryEntry entry) {
        buf.put(offset + ENTRY_OFFSET_TYPE, (byte) entry.type());
        byte[] nameBytes = Strings.encodeFixedWidth(entry.name(), 9);
        System.arraycopy(nameBytes, 0, buf.array(), offset + ENTRY_OFFSET_NAME, 9);
        buf.putInt(offset + ENTRY_OFFSET_LINK, entry.link());
        buf.putShort(offset + ENTRY_OFFSET_SIZE, entry.size());
    }
    
    /**
     * Decodes a directory entry from the buffer at the specified offset.
     * 
     * @param buf the byte buffer
     * @param offset the starting offset for the entry (16 bytes)
     * @return the decoded entry
     */
    private static DirectoryEntry decodeEntry(ByteBuffer buf, int offset) {
        char type = (char) buf.get(offset + ENTRY_OFFSET_TYPE);
        String name = Strings.decodeFixedWidth(buf.array(), 
                                              offset + ENTRY_OFFSET_NAME, 9);
        int link = buf.getInt(offset + ENTRY_OFFSET_LINK);
        short size = buf.getShort(offset + ENTRY_OFFSET_SIZE);
        return new DirectoryEntry(type, name, link, size);
    }
}

