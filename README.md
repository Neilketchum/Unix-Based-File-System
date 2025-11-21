# Tiny UNIX-like File System

A complete simulated UNIX-like file system implemented in Java 21, featuring a memory-backed disk with 100 blocks of 512 bytes each (50 KiB total). This project demonstrates core file system concepts including hierarchical directories, linked-list file allocation, free block management, and CLI-based file operations.

## Problem Description

### What We Are Building

We are implementing a **simulated file system** that mimics how real operating systems manage files and directories on disk. Unlike real file systems that use physical storage, this implementation uses **memory-backed storage** (RAM) to simulate a disk drive.

### Key Requirements

1. **Fixed Disk Structure**: 
   - Exactly 100 blocks, each 512 bytes
   - Block 0 is the root directory (special)
   - Blocks 1-99 can be directories, files, or free space

2. **Directory Structure**:
   - Hierarchical (folders inside folders)
   - Path support (e.g., `SUB1/SUB2/SAMPLE`)
   - Each directory block holds 31 entries
   - Directories can "spill" into multiple blocks when full

3. **File Operations**:
   - Create files and directories
   - Read and write file data
   - Delete files and directories
   - Seek to different positions in files

4. **Storage Management**:
   - Free blocks tracked via linked list
   - Files stored as linked lists of blocks
   - Efficient allocation and deallocation

5. **CLI Interface**:
   - Command-line interface to interact with the file system
   - Commands like CREATE, OPEN, WRITE, READ, DELETE, SEEK

## Architecture Overview

### Design Principles

1. **Separation of Concerns**: Each class has one clear responsibility
   - `Disk`: Simulates physical disk (memory-backed)
   - `FileSystem`: Core file system operations
   - `FreeList`: Manages free block allocation
   - `BlockCodec`: Encodes/decodes data structures to/from bytes
   - `CommandProcessor`: Parses and executes CLI commands

2. **Immutable Data Structures**: Directory entries and blocks are records (immutable)
   - Ensures data integrity
   - Prevents accidental modifications

3. **Explicit Block Management**: All disk access through `DREAD()` and `DWRITE()` only
   - Enforces disk abstraction
   - Makes testing easier

4. **Fixed Layouts**: Strict byte-level layouts for blocks and entries
   - Matches real file system structures
   - Enables precise encoding/decoding

### Data Layout

#### Block Structure

- **Total**: 100 blocks, each 512 bytes (50 KB total)
- **Block 0**: Root directory (special - contains FREE pointer)
- **Blocks 1-99**: Available for directories, files, or free list

#### Directory Block (512 bytes)

```
Offset  Size  Field    Description
------  ----  -------  ------------------------------------------
0-3     4     BACK     Previous directory block (0 for root)
4-7     4     FRWD     Next directory block (0 if last)
8-11    4     FREE     Head of free list (block 0 only)
12-15   4     FILLER   Unused (zero)
16-511  496   DIR[31]  31 directory entries (16 bytes each)
```

#### Directory Entry (16 bytes)

```
Offset  Size  Field    Description
------  ----  -------  ------------------------------------------
0       1     TYPE     'F'=free, 'D'=directory, 'U'=user file
1-9     9     NAME     ASCII, left-justified, space-padded
10-13   4     LINK     First block of directory/file (big-endian int32)
14-15   2     SIZE     Bytes used in last block (big-endian int16, 0-504)
```

#### Data Block (512 bytes)

```
Offset  Size  Field       Description
------  ----  ---------   ------------------------------------------
0-3     4     BACK        Previous data block (0 if first)
4-7     4     FRWD        Next data block (0 if last)
8-511   504   USER_DATA   File payload
```

#### Free List

- Unused blocks form a linked list via FRWD pointers
- Head stored in block 0's FREE field
- **Initialization**: Blocks 1-99 linked: 1→2→3→...→99→0
- **Allocation**: Pop head, zero block, return index
- **Freeing**: Add block to front of free list

### Core Components

#### 1. Disk (`fs/Disk.java`)
- **Role**: Memory-backed disk simulator
- **Methods**:
  - `DREAD(int blockIndex)`: Read 512-byte block
  - `DWRITE(int blockIndex, byte[] data)`: Write 512-byte block
- **Invariants**: All block indices validated [0, 99], exactly 512 bytes

#### 2. BlockCodec (`fs/BlockCodec.java`)
- **Role**: Serialize/deserialize blocks to/from byte arrays
- **Methods**:
  - `encodeDirectoryBlock()` / `decodeDirectoryBlock()`
  - `encodeDataBlock()` / `decodeDataBlock()`
- **Encoding**: Big-endian integers, ASCII strings, space-padding

#### 3. FreeList (`fs/FreeList.java`)
- **Role**: Manage free block linked list
- **Methods**:
  - `initialize()`: Build free list from blocks 1-99
  - `allocate()`: Pop head, zero block, return index
  - `free(int)`: Add block to front of free list
  - `freeChain(int)`: Free entire linked list (for files)

#### 4. FileSystem (`fs/FileSystem.java`)
- **Role**: Core file system operations
- **Key Operations**:
  - `mount()`: Initialize or load file system
  - `create(type, path)`: Create file or directory
  - `open(mode, path)`: Open file for reading/writing
  - `write(n, data)`: Write n bytes to current file
  - `read(n, out)`: Read n bytes from current file
  - `seek(base, offset)`: Move file pointer
  - `delete(path)`: Delete file or directory
  - `printReport()`: Output final directory tree and statistics

#### 5. FileHandle (`fs/FileHandle.java`)
- **Role**: Track open file state
- **Fields**: mode, entry, filePath, pointer, currentBlock (cached)

#### 6. CommandProcessor (`cli/CommandProcessor.java`)
- **Role**: Parse and execute CLI commands
- **Functionality**: Tokenizes input, routes to FileSystem methods, formats output

#### 7. Strings (`util/Strings.java`)
- **Role**: Utility functions for string encoding/decoding and validation
- **Functions**: Name normalization, path splitting, fixed-width encoding/decoding

## Solution Approach

### How We Solve the Problem

#### 1. **Block-Based Storage**
- All data stored in fixed 512-byte blocks
- Directories and files are sequences of linked blocks
- Enables efficient disk simulation

#### 2. **Hierarchical Directory Structure**
- Path resolution: Split path, traverse directory chain
- Each directory block holds 31 entries
- When full, allocate new directory block and link via FRWD pointer

#### 3. **File Storage as Linked List**
- Files stored as chains of data blocks
- Each block has BACK/FRWD pointers
- Last block's used bytes tracked in directory entry SIZE field

#### 4. **Free Block Management**
- Linked list of unused blocks
- Head pointer stored in root block's FREE field
- O(1) allocation by popping head

#### 5. **Path Lookup Algorithm**
```
1. Start at root block (block 0)
2. For each path component:
   - Search current directory block
   - If found and is directory: move to that directory's block
   - If not found: return null
3. Return entry for final component
```

**Critical Bug Fixed**: Originally used `while (currentBlock != 0)`, which skipped block 0 (root). Fixed to `do-while` to ensure root block is always checked.

#### 6. **File Writing**
```
1. Navigate to block containing current file pointer
2. Allocate new blocks if needed
3. Write data to blocks (504 bytes per block except last)
4. Update SIZE field in directory entry for last block
5. Update FREE pointer in root block after allocations
```

#### 7. **File Reading**
```
1. Navigate to block containing current file pointer
2. Read bytes from block's USER_DATA area
3. Handle EOF when reaching file end
4. Display non-printable characters as '.'
```

## Installation & Setup

### Prerequisites

- **Java 21** or later
- **Maven 3.6+** (for building)
- **JUnit 5** (included via Maven dependencies)

### Build Instructions

1. **Clone/Navigate to project directory**:
   ```bash
   cd "/path/to/os"
   ```

2. **Compile the project**:
   ```bash
   mvn clean compile
   ```

3. **Run all tests** (verify everything works):
   ```bash
   mvn test
   ```
   Expected output: `Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`

4. **Package as JAR** (optional):
   ```bash
   mvn package
   ```
   Creates `target/tiny-fs-1.0.0.jar`

## Testing

### Automated Tests

The project includes comprehensive unit tests covering all components:

#### Test Files

1. **`DiskTest.java`** (4 tests)
   - Tests disk read/write operations
   - Validates block bounds checking
   - Ensures exactly 512-byte blocks

2. **`BlockCodecTest.java`** (3 tests)
   - Tests encoding/decoding of directory blocks
   - Tests encoding/decoding of data blocks
   - Verifies round-trip correctness (encode then decode)

3. **`FreeListTest.java`** (5 tests)
   - Tests free list initialization
   - Tests block allocation
   - Tests block freeing
   - Tests chain freeing
   - Tests free list exhaustion

4. **`StringsTest.java`** (4 tests)
   - Tests name normalization (to uppercase)
   - Tests path splitting
   - Tests name validation (alphabetic only)
   - Tests fixed-width encoding/decoding

5. **`FileSystemTest.java`** (7 tests)
   - `testCreateFile`: Create and verify file exists
   - `testCreateDirectory`: Create directory structure
   - `testOpenClose`: Open/close operations
   - `testWriteRead`: Write and read data
   - `testSeek`: File pointer seeking (BOF/current/EOF)
   - `testDelete`: Delete files and directories
   - `testHierarchicalPaths`: Multi-level directory paths

6. **`FileSystemLookupTest.java`** (3 tests)
   - Isolated tests for entry lookup functionality
   - Tests root directory entry lookup (critical bug fix)
   - Tests lookup after creation

**Total**: 26 automated tests

#### Running Tests

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=FileSystemTest

# Run with verbose output
mvn test -DskipTests=false
```

### Manual Testing with Custom Inputs

#### Method 1: Interactive CLI (Type Commands)

```bash
mvn exec:java -Dexec.mainClass="cli.CommandProcessor"
```

Then type commands interactively:
```
CREATE U MYFILE
WRITE 10 'HelloWorld'
CLOSE
OPEN I MYFILE
READ 10
CLOSE
```

Press `Ctrl+D` (Unix/Mac) or `Ctrl+Z` (Windows) to end input and see the final report.

#### Method 2: Commands from File

1. **Create a test file** (`mytest.txt`):
   ```bash
   cat > mytest.txt << EOF
   CREATE U TESTFILE
   WRITE 12 'Hello World!'
   CLOSE
   OPEN I TESTFILE
   READ 12
   CLOSE
   CREATE D MYDIR
   CREATE U MYDIR/SUBFILE
   WRITE 8 'TestData'
   CLOSE
   EOF
   ```

2. **Run with your file**:
   ```bash
   mvn exec:java -Dexec.mainClass="cli.CommandProcessor" -Dexec.args="mytest.txt"
   ```

#### Method 3: Using JAR File

1. **Build JAR**:
   ```bash
   mvn package
   ```

2. **Run with file**:
   ```bash
   java -jar target/tiny-fs-1.0.0.jar mytest.txt
   ```

3. **Run interactively**:
   ```bash
   java -jar target/tiny-fs-1.0.0.jar
   ```

### Command Syntax

| Command | Syntax | Example | Description |
|---------|--------|---------|-------------|
| **CREATE** | `CREATE type name` | `CREATE U MYFILE` | Create file (U) or directory (D) |
| **OPEN** | `OPEN mode name` | `OPEN I MYFILE` | Open for Input (I), Output (O), or Update (U) |
| **WRITE** | `WRITE n 'data'` | `WRITE 10 'Hello'` | Write n bytes (pads with spaces if needed) |
| **READ** | `READ n` | `READ 10` | Read n bytes from current file |
| **SEEK** | `SEEK base offset` | `SEEK -1 0` | Move pointer: -1=BOF, 0=current, +1=EOF |
| **DELETE** | `DELETE name` | `DELETE MYFILE` | Delete file or empty directory |
| **CLOSE** | `CLOSE` | `CLOSE` | Close current file |

### Important Rules

1. **File Names**: 1-9 alphabetic characters (A-Z), case-insensitive
   - ✅ Valid: `MYFILE`, `TEST`, `ABC`, `DIRECTORY`
   - ❌ Invalid: `FILE1` (has digit), `MY_FILE` (has underscore), `MY-FILE` (has hyphen)

2. **Paths**: Use forward slashes (`/`) as separators
   - Example: `SUB1/SUB2/FILE`

3. **File Modes**:
   - `I` (Input): Read-only, pointer starts at beginning
   - `O` (Output): Write-only (append mode), pointer starts at end
   - `U` (Update): Read-write, pointer starts at beginning

4. **SEEK Base Values**:
   - `-1`: Beginning of File (BOF)
   - `0`: Current position
   - `+1`: End of File (EOF)

### Example Test Scenarios

#### Scenario 1: Basic File Operations
```bash
CREATE U SAMPLE
WRITE 10 'HelloWorld'
CLOSE
OPEN I SAMPLE
READ 10
CLOSE
```

**Expected Output**: `HelloWorld`

#### Scenario 2: Hierarchical Directories
```bash
CREATE D MYDIR
CREATE U MYDIR/FILE
WRITE 5 'Test'
CLOSE
OPEN I MYDIR/FILE
READ 5
CLOSE
```

#### Scenario 3: File Seeking
```bash
CREATE U SEEKFILE
WRITE 20 'ABCDEFGHIJKLMNOPQRST'
CLOSE
OPEN I SEEKFILE
READ 5          # Reads: ABCDE
SEEK -1 0       # Rewind to beginning
READ 5          # Reads: ABCDE
SEEK 0 5        # Move forward 5 bytes
READ 5          # Reads: FGHIJ
SEEK +1 0       # Move to end
READ 5          # Reads last 5: PQRST
CLOSE
```

#### Scenario 4: Delete Operations
```bash
CREATE U TEMP
WRITE 5 'Hello'
CLOSE
DELETE TEMP
OPEN I TEMP     # Should error: File not found
```

### Final Report

At the end of any session, the system prints:
- **Directory Tree**: Full hierarchical structure with types and block numbers
- **File Lengths**: Size in bytes for each file
- **Block Counts**: 
  - Free blocks
  - Directory blocks  
  - User data blocks

Example output:
```
Directory tree:
SAMPLE [U] 1
MYDIR [D] 2
  FILE [U] 3

File lengths:
SAMPLE: 10
MYDIR/FILE: 5

Free blocks: 95
Directory blocks: 2
User data blocks: 2
```

## Project Structure

```
src/main/java/
  fs/                    # File system core
    BlockCodec.java      # Block encoding/decoding
    DataBlock.java       # Data block structure
    DirectoryBlock.java  # Directory block structure
    DirectoryEntry.java  # Directory entry structure
    Disk.java            # Memory-backed disk simulator
    FileHandle.java      # Open file state tracking
    FileSystem.java      # Core file system operations
    FreeList.java        # Free block management
  
  cli/                   # Command-line interface
    CommandProcessor.java # CLI parser and executor
  
  util/                  # Utilities
    Strings.java         # String encoding/decoding utilities

src/test/java/
  fs/                    # File system tests
    BlockCodecTest.java
    DiskTest.java
    FileSystemLookupTest.java
    FileSystemTest.java
    FreeListTest.java
  
  util/                  # Utility tests
    StringsTest.java
```

## Key Design Decisions

1. **Memory-Backed Disk**: Simulates physical disk using RAM for easier testing
2. **Fixed Block Size**: 512 bytes matches traditional disk sectors
3. **Linked Lists**: Both files and free blocks use linked lists for dynamic sizing
4. **Big-Endian Encoding**: Matches network byte order standards
5. **Do-While for Root Block**: Critical fix - ensures block 0 (root) is always checked during directory traversal

## Troubleshooting

### Common Issues

1. **"Invalid path component"**: File name contains non-alphabetic characters
   - Fix: Use only letters A-Z

2. **"File not found"**: File doesn't exist or path is incorrect
   - Fix: Check file name spelling and path

3. **"Disk full"**: All 99 usable blocks are allocated
   - Fix: Delete some files or directories

4. **"No file is currently open"**: Trying to read/write/seek without opening a file
   - Fix: Use `OPEN` command first

## Future Enhancements

- Persistent storage (save/load disk image to file)
- More efficient directory traversal (caching)
- Block pre-allocation for sequential writes
- Transaction logging for atomicity
- Extended error recovery mechanisms

## License

This is an educational project demonstrating file system implementation concepts.
