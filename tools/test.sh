#!/bin/bash
# Usage: tools/test.sh   checks the colour sums and the layout on this computer; no device needed.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac --release 17 -nowarn -d "$tmp" src/io/github/oodadoudou/csppadpicker/{Colour,Hsv,Pigment,Shape}.java tools/PickerTest.java 2>&1 | grep -v '^warning\|^1 warning' || true
java -cp "$tmp" io.github.oodadoudou.csppadpicker.PickerTest
