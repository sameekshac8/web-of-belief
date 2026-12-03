#!/bin/sh
# Compile everything, then run the speed tests (gives Java up to 4 GB of memory).
set -e
cd "$(dirname "$0")"
javac -d out src/*.java
java -Xmx4g -cp out Benchmark
