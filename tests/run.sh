#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
javac --release 17 -d "$d" app/src/main/java/com/mediadownloader/mobile/Rules.java tests/RulesTest.java
java -cp "$d" com.mediadownloader.mobile.RulesTest
