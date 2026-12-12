#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
src=app/src/main/java/dev/dogeshell
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$out" "$src/Workspace.java" "$src/AgentFiles.java" "$src/Streams.java" "$src/ApkResources.java" "$src/Projects.java" "$src/SiteServer.java" tests/CoreTest.java
java -cp "$out" dev.dogeshell.CoreTest
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -classpath "$out" -d "$out" "$src/DeveloperLab.java" tests/LabTest.java
java -cp "$out" dev.dogeshell.LabTest
bash tests/package-recovery.sh

bash tests/studio-runtime.sh
