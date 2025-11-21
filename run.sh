#!/bin/bash
# Quick run script

if [ ! -d "target/classes" ]; then
    echo "Classes not found. Compiling..."
    ./compile.sh
fi

if [ $# -eq 0 ]; then
    echo "Running CLI from stdin (type commands, Ctrl+D to finish):"
    java -cp target/classes cli.CommandProcessor
else
    echo "Running CLI from file: $1"
    java -cp target/classes cli.CommandProcessor "$1"
fi

