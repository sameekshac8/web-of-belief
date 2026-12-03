#!/bin/sh
# Compile everything, then run the self-checks.
set -e
cd "$(dirname "$0")"
javac -d out src/*.java
java -cp out Checks
