#!/bin/bash
# Manual compilation script for when Maven is not available

echo "Creating output directories..."
mkdir -p target/classes

echo "Compiling source files..."
javac -d target/classes \
  src/main/java/fs/*.java \
  src/main/java/cli/*.java \
  src/main/java/util/*.java

if [ $? -eq 0 ]; then
    echo "Compilation successful!"
    echo ""
    echo "To run the CLI:"
    echo "  cd target/classes"
    echo "  java cli.CommandProcessor [filename]"
    echo ""
    echo "Or run from project root:"
    echo "  java -cp target/classes cli.CommandProcessor [filename]"
else
    echo "Compilation failed!"
    exit 1
fi

