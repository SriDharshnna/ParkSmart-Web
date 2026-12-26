#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
find src -name '*.java' -print0 | xargs -0 javac -d build
jar --create --file ParkSmart.jar --main-class smartparking.Main -C build smartparking
echo "Built ParkSmart.jar"
