# Quick Start Guide

## Option 1: Install Maven (Recommended)

### Install Maven on macOS:

```bash
brew install maven
```

### Then build and test:

```bash
# Build the project
mvn clean compile

# Run tests
mvn test

# Run the CLI (from stdin)
mvn exec:java -Dexec.mainClass="cli.CommandProcessor"

# Run from a file
mvn exec:java -Dexec.mainClass="cli.CommandProcessor" -Dexec.args="commands.txt"

# Build JAR
mvn package

# Run JAR
java -jar target/tiny-fs-1.0.0.jar
```

## Option 2: Manual Compilation (Without Maven)

### Step 1: Create output directories

```bash
mkdir -p target/classes target/test-classes
```

### Step 2: Compile main source

```bash
javac -d target/classes \
  src/main/java/fs/*.java \
  src/main/java/cli/*.java \
  src/main/java/util/*.java
```

### Step 3: Download JUnit 5 (for testing)

```bash
# Create lib directory
mkdir -p lib

# Download JUnit 5 (you'll need to download these manually or use a package manager)
# For now, you can skip tests if JUnit isn't available
```

### Step 4: Run the CLI

```bash
cd target/classes
java cli.CommandProcessor

# Or from file:
java cli.CommandProcessor ../commands.txt
```

## Testing

### Create a test commands file:

Create `commands.txt`:
```
CREATE U SAMPLE
WRITE 10 'HelloWorld'
CLOSE
OPEN I SAMPLE
READ 10
CLOSE
```

### Run with the test file:

```bash
# With Maven
mvn exec:java -Dexec.mainClass="cli.CommandProcessor" -Dexec.args="commands.txt"

# Without Maven
cd target/classes
java cli.CommandProcessor ../../commands.txt
```

## Example Test Scenarios

### Test 1: Basic File Operations

```bash
CREATE U FILE1
WRITE 5 'HELLO'
CLOSE
OPEN I FILE1
READ 5
CLOSE
```

### Test 2: Directory Hierarchy

```bash
CREATE D SUBDIR
CREATE U SUBDIR/FILE1
WRITE 10 'TestData123'
CLOSE
OPEN I SUBDIR/FILE1
READ 10
CLOSE
```

### Test 3: Seek Operations

```bash
CREATE U FILE2
WRITE 10 '1234567890'
CLOSE
OPEN U FILE2
SEEK 0 5
READ 5
SEEK -1 0
READ 3
CLOSE
```

### Test 4: File Replacement

```bash
CREATE U FILE3
WRITE 5 'OLD'
CLOSE
CREATE U FILE3
WRITE 5 'NEW'
CLOSE
OPEN I FILE3
READ 5
CLOSE
```

## Expected Output

After running commands, you should see:
1. Any data read from files (printed to stdout)
2. Error messages if any (e.g., "EOF reached", "Disk full")
3. Final report with:
   - Directory tree
   - File lengths
   - Block counts

