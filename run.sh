#!/bin/sh
# Compile everything in src/ into out/, then run the Milestone 1 demo.
set -e
cd "$(dirname "$0")"
javac -d out src/*.java
java -cp out Main
