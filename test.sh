#!/usr/bin/env bash
set -euo pipefail

resolve_java_home() {
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    echo "$JAVA_HOME"
    return
  fi
  if command -v javac >/dev/null 2>&1 && javac -version >/dev/null 2>&1; then
    echo ""
    return
  fi
  for candidate in /Library/Java/JavaVirtualMachines/*.jdk/Contents/Home; do
    if [ -x "$candidate/bin/javac" ]; then
      echo "$candidate"
      return
    fi
  done
  echo "エラー: Java 21 (JDK) が見つかりません。JAVA_HOME を設定するか JDK 21 をインストールしてください。" >&2
  exit 1
}

DETECTED_JAVA_HOME="$(resolve_java_home)"
JAVAC="${DETECTED_JAVA_HOME:+$DETECTED_JAVA_HOME/bin/}javac"
JAVA="${DETECTED_JAVA_HOME:+$DETECTED_JAVA_HOME/bin/}java"

OUT_DIR="build/test-classes"
rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

echo "Compiling main and test sources..."
find src/main/java src/test/java -name "*.java" > build/test-sources.txt
"$JAVAC" --release 21 -encoding UTF-8 -d "$OUT_DIR" @build/test-sources.txt

echo "Running unit tests..."
"$JAVA" -cp "$OUT_DIR" com.inventory.InventoryServiceTest

echo "Running E2E tests..."
"$JAVA" -cp "$OUT_DIR" com.inventory.InventoryE2ETest
