package fs;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import util.Strings;

/**
 * Core file system operations for a simulated UNIX-like file system.
 * 
 * <p>Manages a hierarchical directory structure with user data files.
 * All disk access goes through the Disk interface (DREAD/DWRITE).
 * 
 * <p>Key operations:
 * <ul>
 *   <li>mount: initialize or load existing file system</li>
 *   <li>create: create files or directories</li>
 *   <li>open: open files for reading/writing</li>
 *   <li>close: close the current file handle</li>
 *   <li>delete: remove files or empty directories</li>
 *   <li>read: read bytes from current file</li>
 *   <li>write: write bytes to current file</li>
 *   <li>seek: move file pointer</li>
 *   <li>printReport: output final directory tree and statistics</li>
 * </ul>
 * 
 * <p>Invariants:
 * <ul>
 *   <li>Block 0 is always the root directory</li>
 *   <li>At most one file is open at a time</li>
 *   <li>All directory entries are validated</li>
 *   <li>All file operations respect file boundaries</li>
 * </ul>
 */
public final class FileSystem {
    private static final int ROOT_BLOCK = 0;
    private static final int USER_DATA_SIZE = 504;
    private static final ByteOrder BYTE_ORDER = ByteOrder.BIG_ENDIAN;
    
    private final Disk disk;
    private final FreeList freeList;
    FileHandle currentHandle; // At most one open file at a time (package-private for tests)
    
    /**
     * Constructs a new file system.
     * 
     * @param disk the disk instance
     */
    public FileSystem(Disk disk) {
        this.disk = disk;
        this.freeList = new FreeList(disk);
        this.currentHandle = null;
    }
    
    /**
     * Mounts the file system, initializing it if it's a fresh disk.
     * 
     * <p>If block 0 is zero (fresh disk), initializes the root directory
     * and free list. Otherwise, loads the existing file system structure.
     */
    public void mount() {
        byte[] rootBlock = disk.DREAD(ROOT_BLOCK);
        
        // Check if disk is fresh (all zeros in first 4 bytes)
        boolean isFresh = true;
        for (int i = 0; i < 16; i++) {
            if (rootBlock[i] != 0) {
                isFresh = false;
                break;
            }
        }
        
        if (isFresh) {
            initializeFreshDisk();
        } else {
            loadExistingDisk();
        }
    }
    
    /**
     * Initializes a fresh disk with root directory and free list.
     */
    private void initializeFreshDisk() {
        // Initialize root directory block
        int freeHead = freeList.initialize();
        
        DirectoryBlock root = DirectoryBlock.create(0, 0, freeHead);
        byte[] rootBlockData = BlockCodec.encodeDirectoryBlock(root, true);
        disk.DWRITE(ROOT_BLOCK, rootBlockData);
        
        // Update free list head reference (already set during initialize)
        freeList.setHead(freeHead);
    }
    
    /**
     * Loads existing file system from disk.
     */
    private void loadExistingDisk() {
        byte[] rootBlock = disk.DREAD(ROOT_BLOCK);
        DirectoryBlock root = BlockCodec.decodeDirectoryBlock(rootBlock, true);
        freeList.setHead(root.free());
    }
    
    /**
     * Creates a file or directory.
     * 
     * <p>If the entry already exists, deletes it first, then creates new.
     * For files, opens them for output (same as OPEN O).
     * 
     * @param type 'U' for user file, 'D' for directory
     * @param path the path to create
     */
    public void create(char type, String path) {
        List<String> components = Strings.splitPath(path);
        
        if (type == 'U' || type == 'u') {
            // Create user file
            DirectoryEntry entry = findOrCreateEntry(components, 'U');
            // Entry is already created by findOrCreateEntry, no need to update
            // Open for output (append mode)
            open('O', path);
        } else if (type == 'D' || type == 'd') {
            // Create directory
            if (components.isEmpty()) {
                throw new IllegalArgumentException("Cannot create root directory");
            }
            
            // Check if already exists - delete first
            DirectoryEntry existing = lookupEntry(components);
            if (existing != null && existing.isDirectory()) {
                delete(path);
            }
            
            // Allocate directory block
            int dirBlock = freeList.allocate();
            if (dirBlock == -1) {
                throw new IllegalStateException("Disk full: cannot allocate directory block");
            }
            
            DirectoryBlock newDir = DirectoryBlock.create(0, 0, 0);
            byte[] dirBlockData = BlockCodec.encodeDirectoryBlock(newDir, false);
            disk.DWRITE(dirBlock, dirBlockData);
            
            // Create entry in parent
            String dirName = components.get(components.size() - 1);
            DirectoryEntry entry = new DirectoryEntry('D', Strings.normalizeName(dirName), dirBlock, (short) 0);
            List<String> parentPath = components.subList(0, components.size() - 1);
            addEntryToDirectory(parentPath, entry); // Directory entries don't need to be returned
        } else {
            throw new IllegalArgumentException("Invalid type: " + type + " (must be U or D)");
        }
    }
    
    /**
     * Opens a file for reading, writing, or update.
     * 
     * @param mode 'I' (input/read), 'O' (output/append), or 'U' (update/read-write)
     * @param path the file path
     */
    public void open(char mode, String path) {
        List<String> components = Strings.splitPath(path);
        DirectoryEntry entry = lookupEntry(components);
        
        if (entry == null || !entry.isUserFile()) {
            throw new IllegalArgumentException("File not found: " + path);
        }
        
        int fileLength = calculateFileLength(entry);
        
        int pointer;
        if (mode == 'I' || mode == 'i') {
            pointer = 0; // Start of file
        } else if (mode == 'O' || mode == 'o') {
            pointer = fileLength; // Append mode
        } else if (mode == 'U' || mode == 'u') {
            pointer = 0; // Start of file
        } else {
            throw new IllegalArgumentException("Invalid mode: " + mode + " (must be I, O, or U)");
        }
        
        currentHandle = new FileHandle(Character.toUpperCase(mode), entry, path, pointer);
    }
    
    /**
     * Closes the current open file handle.
     */
    public void close() {
        if (currentHandle == null) {
            throw new IllegalStateException("No file is currently open");
        }
        currentHandle = null;
    }
    
    /**
     * Deletes a file or directory.
     * 
     * <p>For directories, requires them to be empty (only free entries).
     * Frees all blocks used by the entry back to the free list.
     * 
     * @param path the path to delete
     */
    public void delete(String path) {
        List<String> components = Strings.splitPath(path);
        
        if (components.isEmpty()) {
            throw new IllegalArgumentException("Cannot delete root directory");
        }
        
        DirectoryEntry entry = lookupEntry(components);
        if (entry == null) {
            throw new IllegalArgumentException("Entry not found: " + path);
        }
        
        // If it's the currently open file, close it first
        if (currentHandle != null && currentHandle.entry().equals(entry)) {
            currentHandle = null;
        }
        
        // Free blocks
        if (entry.isUserFile()) {
            freeList.freeChain(entry.link());
        } else if (entry.isDirectory()) {
            // Check if directory is empty
            if (!isDirectoryEmpty(entry.link())) {
                throw new IllegalStateException("Directory not empty: " + path);
            }
            freeDirectoryChain(entry.link());
        }
        
        // Remove entry from parent directory
        String entryName = components.get(components.size() - 1);
        List<String> parentPath = components.subList(0, components.size() - 1);
        removeEntryFromDirectory(parentPath, entryName);
    }
    
    /**
     * Reads up to n bytes from the current file.
     * 
     * <p>Reads from the current file pointer. Non-printable characters are
     * displayed as '.' for safety.
     * 
     * @param n the maximum number of bytes to read
     * @param out the output buffer
     * @return the number of bytes actually read
     * @throws IOException if output fails
     */
    public int read(int n, Appendable out) throws IOException {
        if (currentHandle == null) {
            throw new IllegalStateException("No file is currently open");
        }
        if (!currentHandle.canRead()) {
            throw new IllegalStateException("File not open for reading");
        }
        
        DirectoryEntry entry = currentHandle.entry();
        int fileLength = calculateFileLength(entry);
        int pointer = currentHandle.pointer();
        
        // Clamp to available bytes
        int bytesToRead = Math.min(n, fileLength - pointer);
        if (bytesToRead <= 0) {
            out.append("EOF reached after 0 bytes read");
            return 0;
        }
        
        // Read bytes
        int read = readFromFile(entry, pointer, bytesToRead, out);
        
        // Update pointer
        currentHandle.setPointer(pointer + read);
        
        // Check if reached EOF
        if (read < n && pointer + read >= fileLength) {
            out.append("\nEOF reached after ").append(String.valueOf(read)).append(" bytes read");
        }
        
        return read;
    }
    
    /**
     * Writes n bytes to the current file.
     * 
     * <p>If data is shorter than n, pads with spaces. If disk becomes full,
     * writes as much as possible and emits a message.
     * 
     * @param n the number of bytes to write
     * @param data the data to write (single-quoted string)
     * @return the number of bytes actually written
     */
    public int write(int n, String data) {
        if (currentHandle == null) {
            throw new IllegalStateException("No file is currently open");
        }
        if (!currentHandle.canWrite()) {
            throw new IllegalStateException("File not open for writing");
        }
        
        // Pad data to n bytes with spaces if needed
        String paddedData = data;
        if (paddedData.length() < n) {
            paddedData = paddedData + " ".repeat(n - paddedData.length());
        } else if (paddedData.length() > n) {
            paddedData = paddedData.substring(0, n);
        }
        
        byte[] bytes = paddedData.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        int pointer = currentHandle.pointer();
        
        // Write bytes
        int written = writeToFile(currentHandle, bytes);
        
        // Update pointer
        currentHandle.setPointer(pointer + written);
        
        return written;
    }
    
    /**
     * Seeks to a new position in the current file.
     * 
     * @param base -1 (BOF), 0 (current), or +1 (EOF)
     * @param offset signed byte displacement from base
     */
    public void seek(int base, int offset) {
        if (currentHandle == null) {
            throw new IllegalStateException("No file is currently open");
        }
        
        DirectoryEntry entry = currentHandle.entry();
        int fileLength = calculateFileLength(entry);
        int currentPointer = currentHandle.pointer();
        
        int newPointer;
        if (base == -1) {
            // BOF
            newPointer = 0 + offset;
        } else if (base == 0) {
            // Current
            newPointer = currentPointer + offset;
        } else if (base == +1) {
            // EOF
            newPointer = fileLength + offset;
        } else {
            throw new IllegalArgumentException("Invalid base: " + base + " (must be -1, 0, or +1)");
        }
        
        // Clamp to [0, fileLength]
        newPointer = Math.max(0, Math.min(newPointer, fileLength));
        
        currentHandle.setPointer(newPointer);
    }
    
    /**
     * Prints the final report: directory tree, file lengths, and block counts.
     * 
     * @param out the output stream
     * @throws IOException if output fails
     */
    public void printReport(Appendable out) throws IOException {
        out.append("Directory tree:\n");
        printDirectoryTree(ROOT_BLOCK, "", out);
        
        out.append("\nFile lengths:\n");
        printFileLengths(ROOT_BLOCK, "", out);
        
        // Count blocks
        int freeBlocks = freeList.count() + (freeList.getHead() == 0 ? 0 : 1); // +1 if head != 0
        int directoryBlocks = countDirectoryBlocks(ROOT_BLOCK);
        int userDataBlocks = countUserDataBlocks(ROOT_BLOCK);
        
        out.append("\nFree blocks: ").append(String.valueOf(freeBlocks)).append("\n");
        out.append("Directory blocks: ").append(String.valueOf(directoryBlocks)).append("\n");
        out.append("User data blocks: ").append(String.valueOf(userDataBlocks)).append("\n");
    }
    
    // ========== Helper Methods ==========
    
    /**
     * Looks up an entry by path.
     */
    private DirectoryEntry lookupEntry(List<String> components) {
        if (components.isEmpty()) {
            return null; // Root has no entry
        }
        
        int currentBlock = ROOT_BLOCK;
        
        for (int i = 0; i < components.size() - 1; i++) {
            String component = components.get(i);
            DirectoryEntry entry = findEntryInDirectory(currentBlock, component);
            if (entry == null || !entry.isDirectory()) {
                return null;
            }
            currentBlock = entry.link();
        }
        
        // Last component
        String lastComponent = components.get(components.size() - 1);
        return findEntryInDirectory(currentBlock, lastComponent);
    }
    
    /**
     * Finds an entry in a directory (including spill blocks).
     */
    private DirectoryEntry findEntryInDirectory(int dirBlock, String name) {
        String normalizedName = Strings.normalizeName(name);
        int currentBlock = dirBlock;
        
        // CRITICAL BUG FIX: Block 0 (root) is valid, but while (currentBlock != 0) skips it!
        // Use do-while or handle block 0 specially
        do {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            // Check if entries list is valid
            if (dir.entries() != null && !dir.entries().isEmpty()) {
                DirectoryEntry entry = dir.findEntry(normalizedName);
                if (entry != null) {
                    return entry;
                }
            }
            
            // Check next directory block (0 means end of chain)
            currentBlock = dir.frwd();
        } while (currentBlock != 0);
        
        return null;
    }
    
    /**
     * Finds or creates an entry in a directory.
     */
    private DirectoryEntry findOrCreateEntry(List<String> components, char type) {
        if (components.isEmpty()) {
            throw new IllegalArgumentException("Empty path");
        }
        
        // Check if exists - delete first if it does
        DirectoryEntry existing = lookupEntry(components);
        if (existing != null) {
            delete(String.join("/", components));
        }
        
        // Create entry in parent
        String entryName = components.get(components.size() - 1);
        List<String> parentPath = components.subList(0, components.size() - 1);
        
        DirectoryEntry entry = new DirectoryEntry(type, Strings.normalizeName(entryName), 0, (short) 0);
        
        // Write entry to directory - this will verify it exists and return block/slot info
        addEntryToDirectory(parentPath, entry);
        
        // CRITICAL: Use findEntryInDirectory directly - same logic as lookupEntry() but simpler
        // This avoids any path traversal issues
        int dirBlock;
        if (parentPath.isEmpty()) {
            dirBlock = ROOT_BLOCK;
        } else {
            DirectoryEntry parentEntry = lookupEntry(parentPath);
            if (parentEntry == null || !parentEntry.isDirectory()) {
                throw new IllegalStateException("Parent directory not found: " + String.join("/", parentPath));
            }
            dirBlock = parentEntry.link();
        }
        
        String normalizedName = Strings.normalizeName(entry.name());
        DirectoryEntry lookedUpEntry = findEntryInDirectory(dirBlock, normalizedName);
        
        if (lookedUpEntry == null) {
            // Entry not found - this shouldn't happen if verification passed
            throw new IllegalStateException("Entry '" + entry.name() + "' not found in directory block " + dirBlock + 
                                          " after write. This indicates a bug in entry lookup.");
        }
        
        // Verify the entry type matches
        if (lookedUpEntry.type() != type) {
            throw new IllegalStateException("Entry type mismatch: expected " + type + ", got " + lookedUpEntry.type());
        }
        
        return lookedUpEntry;
    }
    
    /**
     * Adds an entry to a directory (allocating spill blocks if needed).
     * Returns the block index and slot index where the entry was written.
     */
    private int[] addEntryToDirectory(List<String> parentPath, DirectoryEntry entry) {
        int dirBlock;
        if (parentPath.isEmpty()) {
            dirBlock = ROOT_BLOCK;
        } else {
            DirectoryEntry parentEntry = lookupEntry(parentPath);
            if (parentEntry == null || !parentEntry.isDirectory()) {
                throw new IllegalArgumentException("Parent directory not found");
            }
            dirBlock = parentEntry.link();
        }
        
        // Find a free slot or allocate new directory block
        int slotBlock = dirBlock;
        int slotIndex = -1;
        int allocatedBlock = -1; // Track if we allocated a new block
        
        // Find last directory block in chain
        int lastBlock = dirBlock;
        while (true) {
            byte[] blockData = disk.DREAD(lastBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, lastBlock == ROOT_BLOCK);
            
            slotIndex = dir.findFreeEntryIndex();
            if (slotIndex >= 0) {
                slotBlock = lastBlock;
                break;
            }
            
            if (dir.frwd() == 0) {
                // Need to allocate new directory block
                allocatedBlock = freeList.allocate();
                if (allocatedBlock == -1) {
                    throw new IllegalStateException("Disk full: cannot allocate directory block");
                }
                
                // Update root block's FREE field - this will be done again when we write the entry
                // but we do it here to ensure consistency if we don't end up writing to root
                if (dirBlock == ROOT_BLOCK) {
                    byte[] rootData = disk.DREAD(ROOT_BLOCK);
                    DirectoryBlock root = BlockCodec.decodeDirectoryBlock(rootData, true);
                    DirectoryBlock updatedRoot = new DirectoryBlock(root.back(), root.frwd(), freeList.getHead(), root.entries());
                    disk.DWRITE(ROOT_BLOCK, BlockCodec.encodeDirectoryBlock(updatedRoot, true));
                }
                
                // Link new block
                DirectoryBlock lastDir = BlockCodec.decodeDirectoryBlock(disk.DREAD(lastBlock), lastBlock == ROOT_BLOCK);
                DirectoryBlock updatedLast = new DirectoryBlock(lastDir.back(), allocatedBlock, lastDir.free(), lastDir.entries());
                disk.DWRITE(lastBlock, BlockCodec.encodeDirectoryBlock(updatedLast, lastBlock == ROOT_BLOCK));
                
                // Initialize new block
                DirectoryBlock newDir = DirectoryBlock.create(lastBlock, 0, 0);
                disk.DWRITE(allocatedBlock, BlockCodec.encodeDirectoryBlock(newDir, false));
                
                slotBlock = allocatedBlock;
                slotIndex = 0; // First entry in new block
                break;
            }
            
            lastBlock = dir.frwd();
        }
        
        // Update entry in slot
        byte[] blockData = disk.DREAD(slotBlock);
        DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, slotBlock == ROOT_BLOCK);
        
        // Verify we have 31 entries before modifying
        if (dir.entries().size() != 31) {
            throw new IllegalStateException("Directory block has " + dir.entries().size() + " entries, expected 31");
        }
        
        DirectoryBlock updated = dir.withEntry(slotIndex, entry);
        
        // Verify entry is in the updated block
        if (updated.entries().size() != 31) {
            throw new IllegalStateException("Updated directory block has " + updated.entries().size() + " entries, expected 31");
        }
        
        // Verify the entry at slotIndex matches what we're trying to write
        DirectoryEntry slotEntry = updated.entries().get(slotIndex);
        if (!slotEntry.name().equals(entry.name()) || slotEntry.type() != entry.type()) {
            throw new IllegalStateException("Entry mismatch at index " + slotIndex + ": expected " + entry + ", got " + slotEntry);
        }
        
        // Preserve FREE field in root block - ALWAYS use current head from freeList
        // This is critical because the FREE field might have changed due to block allocations
        if (slotBlock == ROOT_BLOCK) {
            int freeField = freeList.getHead(); // Get fresh value
            // Create new DirectoryBlock with same entries but updated FREE field
            // Make sure we preserve the entries list correctly - create a deep copy
            List<DirectoryEntry> entriesCopy = new java.util.ArrayList<>();
            for (DirectoryEntry e : updated.entries()) {
                entriesCopy.add(e); // Entries are immutable records, so shallow copy is fine
            }
            updated = new DirectoryBlock(updated.back(), updated.frwd(), freeField, entriesCopy);
            
            // Verify entry is still in the updated block before encoding
            DirectoryEntry checkEntry = updated.entries().get(slotIndex);
            if (checkEntry.isFree() || !checkEntry.name().equals(entry.name())) {
                throw new IllegalStateException("CRITICAL: Entry lost when updating FREE field at index " + slotIndex);
            }
        }
        
        byte[] encodedBlock = BlockCodec.encodeDirectoryBlock(updated, slotBlock == ROOT_BLOCK);
        disk.DWRITE(slotBlock, encodedBlock);
        
        // Verify entry was written correctly - read back immediately
        // CRITICAL: Use findEntry() to verify, same as lookupEntry() will use
        byte[] verifyData = disk.DREAD(slotBlock);
        DirectoryBlock verifyBlock = BlockCodec.decodeDirectoryBlock(verifyData, slotBlock == ROOT_BLOCK);
        
        // Use findEntry() for verification - this is what lookupEntry() will use
        DirectoryEntry verifyEntry = verifyBlock.findEntry(entry.name());
        if (verifyEntry == null || verifyEntry.type() != entry.type()) {
            // Entry not found after write - this is a critical bug
            // Check what entries are actually in the block
            StringBuilder entryList = new StringBuilder();
            for (int i = 0; i < Math.min(verifyBlock.entries().size(), 5); i++) {
                DirectoryEntry e = verifyBlock.entries().get(i);
                entryList.append(i).append(":").append(e.type()).append(":").append(e.name()).append(" ");
            }
            throw new IllegalStateException("CRITICAL: Entry '" + entry.name() + "' not found by findEntry() after write to block " + slotBlock + 
                                          " at index " + slotIndex + ". Block has " + verifyBlock.entries().size() + " entries. " +
                                          "First entries: " + entryList);
        }
        
        // Find which index the entry is at for return
        int foundIndex = -1;
        for (int i = 0; i < verifyBlock.entries().size(); i++) {
            DirectoryEntry e = verifyBlock.entries().get(i);
            if (!e.isFree() && e.name().equals(entry.name()) && e.type() == entry.type()) {
                foundIndex = i;
                break;
            }
        }
        
        return new int[]{slotBlock, foundIndex >= 0 ? foundIndex : slotIndex};
    }
    
    /**
     * Removes an entry from a directory.
     */
    private void removeEntryFromDirectory(List<String> parentPath, String entryName) {
        int dirBlock;
        if (parentPath.isEmpty()) {
            dirBlock = ROOT_BLOCK;
        } else {
            DirectoryEntry parentEntry = lookupEntry(parentPath);
            if (parentEntry == null || !parentEntry.isDirectory()) {
                throw new IllegalArgumentException("Parent directory not found");
            }
            dirBlock = parentEntry.link();
        }
        
        String normalizedName = Strings.normalizeName(entryName);
        int currentBlock = dirBlock;
        
        // FIX: Use do-while to handle block 0 (root)
        do {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (int i = 0; i < dir.entries().size(); i++) {
                DirectoryEntry e = dir.entries().get(i);
                if (!e.isFree() && e.name().equals(normalizedName)) {
                    // Preserve FREE field in root block
                    DirectoryBlock updated = dir.freeEntry(i);
                    if (currentBlock == ROOT_BLOCK) {
                        int freeField = freeList.getHead();
                        updated = new DirectoryBlock(updated.back(), updated.frwd(), freeField, updated.entries());
                    }
                    disk.DWRITE(currentBlock, BlockCodec.encodeDirectoryBlock(updated, currentBlock == ROOT_BLOCK));
                    return;
                }
            }
            
            currentBlock = dir.frwd();
        } while (currentBlock != 0);
        
        throw new IllegalArgumentException("Entry not found in directory: " + entryName);
    }
    
    /**
     * Checks if a directory is empty (only free entries).
     */
    private boolean isDirectoryEmpty(int dirBlock) {
        int currentBlock = dirBlock;
        
        while (currentBlock != 0) {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, false);
            
            for (DirectoryEntry entry : dir.entries()) {
                if (!entry.isFree()) {
                    return false;
                }
            }
            
            currentBlock = dir.frwd();
        }
        
        return true;
    }
    
    /**
     * Frees a directory chain (all directory spill blocks).
     */
    private void freeDirectoryChain(int dirBlock) {
        freeList.freeChain(dirBlock);
    }
    
    /**
     * Calculates the total length of a file in bytes.
     */
    private int calculateFileLength(DirectoryEntry entry) {
        if (!entry.isUserFile() || entry.link() == 0) {
            return 0;
        }
        
        int length = 0;
        int currentBlock = entry.link();
        
        while (currentBlock != 0) {
            byte[] blockData = disk.DREAD(currentBlock);
            DataBlock block = BlockCodec.decodeDataBlock(blockData);
            
            if (block.frwd() == 0) {
                // Last block - use SIZE from entry
                length += entry.size();
            } else {
                length += USER_DATA_SIZE;
            }
            
            currentBlock = block.frwd();
        }
        
        return length;
    }
    
    /**
     * Reads bytes from a file starting at the given offset.
     */
    private int readFromFile(DirectoryEntry entry, int offset, int length, Appendable out) throws IOException {
        if (entry.link() == 0) {
            return 0;
        }
        
        int bytesRead = 0;
        int currentBlock = entry.link();
        int currentOffset = 0;
        
        // Navigate to starting block
        while (currentBlock != 0 && currentOffset + USER_DATA_SIZE <= offset) {
            byte[] blockData = disk.DREAD(currentBlock);
            DataBlock block = BlockCodec.decodeDataBlock(blockData);
            currentOffset += USER_DATA_SIZE;
            currentBlock = block.frwd();
        }
        
        // Read from current block
        while (currentBlock != 0 && bytesRead < length) {
            byte[] blockData = disk.DREAD(currentBlock);
            DataBlock block = BlockCodec.decodeDataBlock(blockData);
            
            int blockStart = currentOffset;
            int blockEnd;
            if (block.frwd() == 0) {
                blockEnd = blockStart + entry.size(); // Last block
            } else {
                blockEnd = blockStart + USER_DATA_SIZE;
            }
            
            int blockOffset = offset + bytesRead - blockStart;
            int bytesInBlock = Math.min(length - bytesRead, blockEnd - (offset + bytesRead));
            
            if (bytesInBlock > 0) {
                byte[] userData = block.userData();
                for (int i = 0; i < bytesInBlock; i++) {
                    byte b = userData[blockOffset + i];
                    // Print non-printable as '.'
                    if (b >= 32 && b < 127) {
                        out.append((char) b);
                    } else {
                        out.append('.');
                    }
                }
                bytesRead += bytesInBlock;
            }
            
            currentOffset = blockEnd;
            currentBlock = block.frwd();
        }
        
        return bytesRead;
    }
    
    /**
     * Writes bytes to a file starting at the current pointer.
     */
    private int writeToFile(FileHandle handle, byte[] data) {
        DirectoryEntry entry = handle.entry();
        String filePath = handle.filePath();
        int pointer = handle.pointer();
        int bytesWritten = 0;
        
        // Ensure first block exists
        int firstBlock = entry.link();
        if (firstBlock == 0) {
            // Allocate first block
            firstBlock = freeList.allocate();
            if (firstBlock == -1) {
                return 0; // Disk full
            }
            
            DataBlock newBlock = DataBlock.create(0, 0);
            disk.DWRITE(firstBlock, BlockCodec.encodeDataBlock(newBlock));
            
            // Update entry
            DirectoryEntry updatedEntry = new DirectoryEntry('U', entry.name(), firstBlock, (short) 0);
            updateEntryByPath(filePath, updatedEntry);
            // Update handle entry reference
            entry = updatedEntry;
        }
        
        // Navigate to block containing pointer
        int currentBlock = firstBlock;
        int currentOffset = 0;
        short finalSize = entry.size();
        
        // Find the block containing the pointer (or append position)
        while (currentBlock != 0 && currentOffset + USER_DATA_SIZE <= pointer) {
            byte[] blockData = disk.DREAD(currentBlock);
            DataBlock block = BlockCodec.decodeDataBlock(blockData);
            int blockSize = (block.frwd() == 0) ? entry.size() : USER_DATA_SIZE;
            currentOffset += blockSize;
            if (block.frwd() == 0 && pointer > currentOffset) {
                // Need to extend beyond last block
                break;
            }
            currentBlock = block.frwd();
            if (currentBlock == 0 && pointer > currentOffset) {
                // Need to allocate new block
                int newBlock = freeList.allocate();
                if (newBlock == -1) {
                    return bytesWritten; // Disk full
                }
                
                byte[] lastBlockData = disk.DREAD(firstBlock);
                DataBlock lastBlock = BlockCodec.decodeDataBlock(lastBlockData);
                int lastBlockIndex = firstBlock;
                
                // Find last block in chain
                while (lastBlock.frwd() != 0) {
                    lastBlockIndex = lastBlock.frwd();
                    lastBlockData = disk.DREAD(lastBlockIndex);
                    lastBlock = BlockCodec.decodeDataBlock(lastBlockData);
                }
                
                // Link new block
                DataBlock updatedLast = new DataBlock(lastBlock.back(), newBlock, lastBlock.userData());
                disk.DWRITE(lastBlockIndex, BlockCodec.encodeDataBlock(updatedLast));
                
                DataBlock newDataBlock = DataBlock.create(lastBlockIndex, 0);
                disk.DWRITE(newBlock, BlockCodec.encodeDataBlock(newDataBlock));
                
                currentBlock = newBlock;
                break;
            }
        }
        
        // If we're past the end, allocate blocks as needed
        while (bytesWritten < data.length) {
            // Get or allocate current block
            if (currentBlock == 0) {
                // Need to allocate
                if (firstBlock == 0) {
                    firstBlock = freeList.allocate();
                    if (firstBlock == -1) {
                        return bytesWritten;
                    }
                    DataBlock newBlock = DataBlock.create(0, 0);
                    disk.DWRITE(firstBlock, BlockCodec.encodeDataBlock(newBlock));
                    currentBlock = firstBlock;
                    DirectoryEntry updatedEntry = new DirectoryEntry('U', entry.name(), firstBlock, (short) 0);
                    updateEntryByPath(filePath, updatedEntry);
                    entry = updatedEntry;
                } else {
                    // Find last block and allocate new one
                    int lastBlock = firstBlock;
                    byte[] blockData = disk.DREAD(lastBlock);
                    DataBlock block = BlockCodec.decodeDataBlock(blockData);
                    while (block.frwd() != 0) {
                        lastBlock = block.frwd();
                        blockData = disk.DREAD(lastBlock);
                        block = BlockCodec.decodeDataBlock(blockData);
                    }
                    
                    int newBlock = freeList.allocate();
                    if (newBlock == -1) {
                        return bytesWritten;
                    }
                    
                    DataBlock updatedLast = new DataBlock(block.back(), newBlock, block.userData());
                    disk.DWRITE(lastBlock, BlockCodec.encodeDataBlock(updatedLast));
                    
                    DataBlock newDataBlock = DataBlock.create(lastBlock, 0);
                    disk.DWRITE(newBlock, BlockCodec.encodeDataBlock(newDataBlock));
                    
                    currentBlock = newBlock;
                }
            }
            
            // Write to current block
            byte[] blockData = disk.DREAD(currentBlock);
            DataBlock block = BlockCodec.decodeDataBlock(blockData);
            
            int blockOffset = pointer - currentOffset;
            if (blockOffset < 0) {
                blockOffset = 0;
            }
            if (blockOffset >= USER_DATA_SIZE) {
                // Move to next block
                currentOffset += USER_DATA_SIZE;
                currentBlock = block.frwd();
                continue;
            }
            
            byte[] userData = block.userData().clone();
            int bytesInBlock = Math.min(data.length - bytesWritten, USER_DATA_SIZE - blockOffset);
            
            System.arraycopy(data, bytesWritten, userData, blockOffset, bytesInBlock);
            bytesWritten += bytesInBlock;
            pointer += bytesInBlock;
            
            DataBlock updatedBlock = new DataBlock(block.back(), block.frwd(), userData);
            disk.DWRITE(currentBlock, BlockCodec.encodeDataBlock(updatedBlock));
            
            // Update SIZE if this is the last block
            if (block.frwd() == 0) {
                finalSize = (short) Math.max(finalSize, blockOffset + bytesInBlock);
                DirectoryEntry updatedEntry = new DirectoryEntry('U', entry.name(), firstBlock, finalSize);
                updateEntryByPath(filePath, updatedEntry);
                entry = updatedEntry;
            }
            
            // Move to next block if needed
            if (bytesWritten < data.length) {
                currentOffset += USER_DATA_SIZE;
                currentBlock = block.frwd();
                if (currentBlock == 0) {
                    // Will allocate in next iteration
                    currentBlock = 0;
                }
            }
        }
        
        return bytesWritten;
    }
    
    /**
     * Updates an entry in the directory structure by path.
     */
    private void updateEntryByPath(String path, DirectoryEntry newEntry) {
        List<String> components = util.Strings.splitPath(path);
        if (components.isEmpty()) {
            throw new IllegalArgumentException("Cannot update root entry");
        }
        
        String entryName = components.get(components.size() - 1);
        List<String> parentPath = components.subList(0, components.size() - 1);
        
        // Find and update the entry in place
        int dirBlock;
        if (parentPath.isEmpty()) {
            dirBlock = ROOT_BLOCK;
        } else {
            DirectoryEntry parentEntry = lookupEntry(parentPath);
            if (parentEntry == null || !parentEntry.isDirectory()) {
                throw new IllegalArgumentException("Parent directory not found");
            }
            dirBlock = parentEntry.link();
        }
        
        String normalizedName = Strings.normalizeName(entryName);
        int currentBlock = dirBlock;
        
        // FIX: Use do-while to handle block 0 (root)
        do {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (int i = 0; i < dir.entries().size(); i++) {
                DirectoryEntry e = dir.entries().get(i);
                if (!e.isFree() && e.name().equals(normalizedName)) {
                    DirectoryBlock updated = dir.withEntry(i, newEntry);
                    
                    // Preserve FREE field in root block
                    if (currentBlock == ROOT_BLOCK) {
                        int freeField = freeList.getHead();
                        updated = new DirectoryBlock(updated.back(), updated.frwd(), freeField, updated.entries());
                    }
                    
                    disk.DWRITE(currentBlock, BlockCodec.encodeDirectoryBlock(updated, currentBlock == ROOT_BLOCK));
                    return;
                }
            }
            
            currentBlock = dir.frwd();
        } while (currentBlock != 0);
        
        throw new IllegalArgumentException("Entry not found for update: " + path);
    }
    
    /**
     * Updates an entry in the directory structure.
     */
    private void updateEntry(List<String> components, DirectoryEntry entry) {
        updateEntryByPath(String.join("/", components), entry);
    }
    
    /**
     * Prints the directory tree recursively.
     */
    private void printDirectoryTree(int dirBlock, String indent, Appendable out) throws IOException {
        int currentBlock = dirBlock;
        
        while (currentBlock != 0) {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (DirectoryEntry entry : dir.entries()) {
                if (!entry.isFree()) {
                    out.append(indent);
                    if (!indent.isEmpty()) {
                        out.append("  ");
                    }
                    out.append(entry.name());
                    out.append(" [").append(String.valueOf(entry.type())).append("] ");
                    out.append(String.valueOf(entry.link())).append("\n");
                    
                    if (entry.isDirectory()) {
                        printDirectoryTree(entry.link(), indent + "  ", out);
                    }
                }
            }
            
            currentBlock = dir.frwd();
        }
    }
    
    /**
     * Prints file lengths recursively.
     */
    private void printFileLengths(int dirBlock, String prefix, Appendable out) throws IOException {
        int currentBlock = dirBlock;
        
        while (currentBlock != 0) {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (DirectoryEntry entry : dir.entries()) {
                if (!entry.isFree()) {
                    String path = prefix.isEmpty() ? entry.name() : prefix + "/" + entry.name();
                    
                    if (entry.isUserFile()) {
                        int length = calculateFileLength(entry);
                        out.append(path).append(": ").append(String.valueOf(length)).append(" bytes\n");
                    } else if (entry.isDirectory()) {
                        printFileLengths(entry.link(), path, out);
                    }
                }
            }
            
            currentBlock = dir.frwd();
        }
    }
    
    /**
     * Counts all directory blocks (including spill blocks).
     */
    private int countDirectoryBlocks(int dirBlock) {
        int count = 0;
        int currentBlock = dirBlock;
        
        while (currentBlock != 0) {
            count++;
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (DirectoryEntry entry : dir.entries()) {
                if (entry.isDirectory()) {
                    count += countDirectoryBlocks(entry.link());
                }
            }
            
            currentBlock = dir.frwd();
        }
        
        return count;
    }
    
    /**
     * Counts all user data blocks recursively.
     */
    private int countUserDataBlocks(int dirBlock) {
        int count = 0;
        int currentBlock = dirBlock;
        
        while (currentBlock != 0) {
            byte[] blockData = disk.DREAD(currentBlock);
            DirectoryBlock dir = BlockCodec.decodeDirectoryBlock(blockData, currentBlock == ROOT_BLOCK);
            
            for (DirectoryEntry entry : dir.entries()) {
                if (entry.isUserFile() && entry.link() != 0) {
                    // Count blocks in file chain
                    int fileBlock = entry.link();
                    while (fileBlock != 0) {
                        count++;
                        byte[] fileBlockData = disk.DREAD(fileBlock);
                        DataBlock dataBlock = BlockCodec.decodeDataBlock(fileBlockData);
                        fileBlock = dataBlock.frwd();
                    }
                } else if (entry.isDirectory()) {
                    count += countUserDataBlocks(entry.link());
                }
            }
            
            currentBlock = dir.frwd();
        }
        
        return count;
    }
}

