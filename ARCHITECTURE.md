# Architecture Documentation

## Overview

This file system simulates a tiny UNIX-like file system with a hierarchical directory structure and user data files. All operations are performed on a memory-backed disk with exactly 100 blocks of 512 bytes each (50 KiB total).

## Design Principles

1. **Separation of Concerns**: Each component has a single, well-defined responsibility
2. **Immutable Data Structures**: DirectoryEntry, DirectoryBlock, DataBlock are records
3. **Explicit Block Management**: All disk access through DREAD/DWRITE only
4. **Fixed Layouts**: Strict adherence to specified block layouts and sizes
5. **Error Handling**: Validation at boundaries, clear error messages

## Data Layout

### Block Structure

**Total**: 100 blocks, each 512 bytes, indexed 0-99

**Block 0**: Root directory (special header with FREE pointer)
**Blocks 1-99**: Available for directories, data files, or free list

### Directory Block Layout (512 bytes)

```
Offset  Size  Field    Description
------  ----  -------  ------------------------------------------
0-3     4     BACK     Previous directory block (0 for root)
4-7     4     FRWD     Next directory block (0 if last)
8-11    4     FREE     Head of free list (block 0 only)
12-15   4     FILLER   Unused (zero)
16-511  496   DIR[31]  31 directory entries (16 bytes each)
```

**Entry Layout (16 bytes per entry, 31 entries = 496 bytes)**:

```
Offset  Size  Field    Description
------  ----  -------  ------------------------------------------
0       1     TYPE     'F'=free, 'D'=directory, 'U'=user file
1-9     9     NAME     ASCII, left-justified, space-padded
10-13   4     LINK     First block of directory/file (big-endian int32)
14-15   2     SIZE     Bytes used in last block (big-endian int16, 0-504)
```

### Data Block Layout (512 bytes)

```
Offset  Size  Field       Description
------  ----  ---------   ------------------------------------------
0-3     4     BACK        Previous data block (0 if first)
4-7     4     FRWD        Next data block (0 if last)
8-511   504   USER_DATA   File payload
```

### Free List

Unused blocks form a linked list via their FRWD pointers. The head is stored in block 0's FREE field. Each free block's FRWD points to the next free block.

**Initialization**: On fresh mount, blocks 1-99 are linked: 1→2→3→...→99→0

**Allocation**: Pop head from free list, zero the block, return index

**Freeing**: Add block to front of free list by updating FREE pointer

## Core Components

### Disk

**Role**: Memory-backed disk simulator providing DREAD/DWRITE interface

**Key Methods**:
- `byte[] DREAD(int blockIndex)` - Read 512-byte block
- `void DWRITE(int blockIndex, byte[] data)` - Write 512-byte block

**Invariants**:
- All block indices validated [0, 99]
- All operations on exactly 512-byte chunks
- Bounds checking enforced

### BlockCodec

**Role**: Serialize/deserialize directory and data blocks

**Key Methods**:
- `encodeDirectoryBlock()` / `decodeDirectoryBlock()`
- `encodeDataBlock()` / `decodeDataBlock()`

**Encoding Details**:
- Big-endian byte order for all integers
- ASCII encoding for character fields
- Space-padding for fixed-width strings

### FreeList

**Role**: Manage free block linked list

**Key Methods**:
- `initialize()` - Build free list from blocks 1-99
- `allocate()` - Pop head, zero block, return index
- `free(int)` - Add block to front of free list
- `freeChain(int)` - Free entire linked list (for data files)

**Algorithm**:
- Free list head stored in root block's FREE field
- Allocation: `head = block[head].FRWD`, zero block[head], return old head
- Freeing: `block[i].FRWD = head`, `head = i`

### FileSystem

**Role**: Core file system operations

**Key Operations**:

1. **mount()**: Initialize or load existing FS
   - Check if block 0 is zero (fresh disk)
   - If fresh: initialize root directory and free list
   - Otherwise: load existing structure

2. **create(char type, String path)**:
   - Split path into components
   - Look up parent directory
   - If entry exists: delete first, then create
   - Allocate directory block (for D) or create entry (for U)
   - For U: open file for output (append mode)

3. **open(char mode, String path)**:
   - Look up file entry
   - Set file pointer: 0 (I/U) or fileLength (O)
   - Create FileHandle with mode, entry, path, pointer

4. **write(int n, String data)**:
   - Pad data to n bytes with spaces if needed
   - Navigate to block containing current pointer
   - Allocate new blocks as needed
   - Write bytes, update SIZE in directory entry

5. **read(int n, Appendable out)**:
   - Navigate to block containing current pointer
   - Read bytes, print printable chars, '.' for non-printables
   - Update pointer, handle EOF

6. **seek(int base, int offset)**:
   - Calculate new pointer from base (-1/0/+1) and offset
   - Clamp to [0, fileLength]
   - Update handle pointer

7. **delete(String path)**:
   - Look up entry
   - Free all blocks (data chain or directory chain)
   - Mark directory entry as free (TYPE='F')

### FileHandle

**Role**: Track open file state

**Fields**:
- `mode`: 'I', 'O', or 'U'
- `entry`: Directory entry reference
- `filePath`: Full path (for updating directory entries)
- `pointer`: Current byte offset in file
- `currentBlock`: Cached block index (optimization)
- `currentBlockOffset`: Cached offset within block

### CommandProcessor

**Role**: Parse and execute CLI commands

**Command Parsing**:
- Tokenize input by whitespace
- Handle quoted strings for WRITE command
- Route to appropriate FileSystem method

**Output Formatting**:
- Echo READ output exactly (with non-printable handling)
- Print error messages for EOF, disk full, etc.
- Final report: tree, lengths, block counts

## Algorithms

### Path Lookup

```pseudo
function lookupEntry(pathComponents):
  currentBlock = ROOT_BLOCK (0)
  for each component in pathComponents[0..n-2]:
    entry = findEntryInDirectory(currentBlock, component)
    if entry == null or !entry.isDirectory():
      return null
    currentBlock = entry.link()
  
  return findEntryInDirectory(currentBlock, pathComponents[n-1])
end
```

### Directory Growth

When all 31 entries in a directory block are used:
1. Allocate new directory block
2. Set current block's FRWD to new block
3. Initialize new block with BACK pointing to current
4. Add entry to new block

### File Writing

```pseudo
function writeToFile(handle, data):
  pointer = handle.pointer()
  firstBlock = handle.entry().link()
  
  if firstBlock == 0:
    firstBlock = allocateBlock()
    updateEntry(handle.filePath, firstBlock)
  
  // Navigate to block containing pointer
  currentBlock = firstBlock
  currentOffset = 0
  
  while currentOffset + BLOCK_SIZE <= pointer:
    block = readBlock(currentBlock)
    currentOffset += (block.frwd == 0) ? entry.size : BLOCK_SIZE
    currentBlock = block.frwd
    
  // Write data, allocating blocks as needed
  bytesWritten = 0
  while bytesWritten < data.length:
    block = readBlock(currentBlock)
    blockOffset = pointer - currentOffset
    bytesInBlock = min(data.length - bytesWritten, BLOCK_SIZE - blockOffset)
    
    write bytes to block[blockOffset..blockOffset+bytesInBlock]
    writeBlock(currentBlock, block)
    
    if block.frwd == 0 and needMoreBlocks:
      newBlock = allocateBlock()
      block.frwd = newBlock
      writeBlock(currentBlock, block)
      currentBlock = newBlock
      currentOffset += BLOCK_SIZE
    else:
      currentBlock = block.frwd
      currentOffset += BLOCK_SIZE
    
    bytesWritten += bytesInBlock
  
  // Update SIZE in directory entry if last block modified
  updateEntry(handle.filePath, newSize)
end
```

### File Length Calculation

```pseudo
function calculateFileLength(entry):
  if entry.link == 0:
    return 0
  
  length = 0
  currentBlock = entry.link
  
  while currentBlock != 0:
    block = readBlock(currentBlock)
    if block.frwd == 0:
      length += entry.size  // Last block
    else:
      length += USER_DATA_SIZE  // 504 bytes
    currentBlock = block.frwd
  
  return length
end
```

## Error Handling

- **Invalid block index**: IllegalArgumentException
- **Block size mismatch**: IllegalArgumentException
- **File not found**: IllegalArgumentException
- **Directory not empty**: IllegalStateException
- **Disk full**: IllegalStateException (with partial write message)
- **EOF**: Message "EOF reached after X bytes read"
- **No file open**: IllegalStateException

## Performance Considerations

- **Caching**: FileHandle caches current block to avoid repeated chain traversal
- **Block Allocation**: O(1) via free list head
- **Path Lookup**: O(depth × entries) where depth is directory nesting
- **File Read/Write**: O(blocks) - must traverse linked list

## Testing Strategy

1. **Unit Tests**: Each component tested in isolation
   - Disk: DREAD/DWRITE correctness, bounds checking
   - BlockCodec: Round-trip encoding/decoding
   - FreeList: Allocation, freeing, exhaustion
   - FileSystem: CRUD operations, I/O, seeks

2. **Integration Tests**: End-to-end command sequences
   - Create/read/write/delete workflows
   - Hierarchical path operations
   - Final report correctness

## Future Improvements

1. Persistent storage (save/load disk image)
2. Directory traversal optimization (cache frequently accessed paths)
3. Block pre-allocation for sequential writes
4. More robust error recovery
5. Transaction logging for atomicity

