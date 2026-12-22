#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$out" src/app/pocketlab/Motion.java src/app/pocketlab/Measurements.java src/app/pocketlab/SampleGate.java tests/app/pocketlab/CoreTest.java
java -cp "$out" app.pocketlab.CoreTest
