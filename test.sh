#!/usr/bin/env bash
# Runs the JVM logic test (composer + dictionary) against the real dictionary.
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build/test && mkdir -p build/test
javac --release 8 -encoding UTF-8 -nowarn -Xlint:-options -cp tools/android.jar -d build/test \
  app/src/main/java/tw/zhuyin/keyboard/{Composer,Candidate,Dictionary,Prefs,Key,KeyboardLayout,Layouts,ChineseConverter,DebugLog}.java \
  app/src/test/java/tw/zhuyin/keyboard/LogicTest.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp build/test:tools/android.jar tw.zhuyin.keyboard.LogicTest app/src/main/assets
