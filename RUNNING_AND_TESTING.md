# Running and Testing Guide

## Quick Start (Without Maven)

Since Maven is not installed, here's how to compile and run manually:

### 1. Compile the Project

```bash
./compile.sh
```

This will compile all Java files to `target/classes/`.

### 2. Run the CLI

**From a file:**
```bash
java -cp target/classes cli.CommandProcessor commands.txt
```

**Or use the helper script:**
```bash
./run.sh commands.txt
```

**From stdin (interactive):**
```bash
java -cp target/classes cli.CommandProcessor
```
(Type commands, then press Ctrl+D to finish)

### 3. Expected Output Format

After commands execute, you'll see:
1. Any data read from files (printed as-is)
2. Error messages if any:
   - "EOF reached after X bytes read"
   - "Disk full; wrote X of N bytes"
   - "File not found: ..."
   - "No file is currently open"
3. Final report:
   - Directory tree showing hierarchy
   - File lengths in bytes
   - Block counts (free, directory, user data)

## Testing Scenarios

### Test 1: Basic File Create and Write

Create `test1.txt`:
```
CREATE U FILEA
WRITE 5 'HELLO'
CLOSE
```

Run:
```bash
java -cp target/classes cli.CommandProcessor test1.txt
```

### Test 2: File Read

Create `test2.txt`:
```
CREATE U FILEB
WRITE 10 'TestData123'
CLOSE
OPEN I FILEB
READ 10
CLOSE
```

### Test 3: Directory Hierarchy

Create `test3.txt`:
```
CREATE D SUBDIR
CREATE U SUBDIR/FILEC
WRITE 8 'DirTest'
CLOSE
OPEN I SUBDIR/FILEC
READ 8
CLOSE
```

**Note:** File names must be 1-9 alphabetic characters only (A-Z, case-insensitive).
Names like "FILE1" (with a digit) are invalid per the spec.

### Test 4: Seek Operations

Create `test4.txt`:
```
CREATE U FILED
WRITE 10 'ABCDEFGHIJ'
CLOSE
OPEN U FILED
SEEK 0 5
READ 5
SEEK -1 0
READ 3
CLOSE
```

### Test 5: File Replacement

Create `test5.txt`:
```
CREATE U FILEE
WRITE 5 'OLD'
CLOSE
CREATE U FILEE
WRITE 5 'NEW'
CLOSE
OPEN I FILEE
READ 5
CLOSE
```

## Installing Maven (Optional)

If you want to use Maven for easier building and testing:

```bash
# macOS
brew install maven

# Then you can use:
mvn clean compile    # Build
mvn test            # Run tests
mvn package         # Create JAR
mvn exec:java -Dexec.mainClass="cli.CommandProcessor" -Dexec.args="commands.txt"
```

## Troubleshooting

### "Compilation failed"
- Make sure you have Java 21 installed: `java -version`
- Check that all source files are present in `src/main/java/`

### "No file is currently open"
- Make sure you CREATE or OPEN a file before READ/WRITE/SEEK
- Check that CLOSE is not called before operations

### "File not found"
- Verify the file was created successfully
- Check path spelling (paths are case-insensitive)
- Make sure parent directories exist for nested paths

### "Invalid path component"
- File names must be 1-9 alphabetic characters (A-Z only)
- No digits, spaces, or special characters allowed
- Examples: "FILE", "SAMPLE", "TEST" (valid)
- Examples: "FILE1", "FILE-1", "FILE 1" (invalid)

## Running Tests (Unit Tests)

To run unit tests, you'll need JUnit 5. Without Maven, you can:

1. Download JUnit 5 JARs manually
2. Or skip tests and just test manually with commands

With Maven, simply:
```bash
mvn test
```

## Example Full Session

```bash
# 1. Compile
./compile.sh

# 2. Create test file
cat > mytest.txt <<EOF
CREATE U SAMPLE
WRITE 10 'HelloWorld'
CLOSE
OPEN I SAMPLE
READ 10
CLOSE
EOF

# 3. Run
java -cp target/classes cli.CommandProcessor mytest.txt
```

Expected output:
```
HelloWorld
Directory tree:
  SAMPLE [U] <block_number>

File lengths:
SAMPLE: 10 bytes

Free blocks: 98
Directory blocks: 1
User data blocks: 1
```

