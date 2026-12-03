#!/bin/sh
# Compile everything in src/, then run a program (default: Main, the latest milestone demo).
#   ./run.sh                  -> Main
#   ./run.sh M2Experiment     -> any class with a main method
set -e
cd "$(dirname "$0")"
javac -d out src/*.java
java -Xmx4g -cp out "${1:-Main}"
