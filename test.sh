#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p test-build
find src tests -name '*.java' -print0 | xargs -0 javac -d test-build
java -Djava.awt.headless=true -cp test-build smartparking.ParkingTest
