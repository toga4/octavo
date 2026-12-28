#!/usr/bin/env bash
# 調査用。メモリの量を記録し、足りなくなるか時間がかかりすぎたら、スレッドの状態を出してテストを止める
set -uo pipefail
"$@" &
build=$!
while kill -0 "$build" 2>/dev/null; do
  available=$(awk '/MemAvailable/ { print int($2 / 1024) }' /proc/meminfo)
  echo "[memory] ${SECONDS}s available ${available} MB"
  ps -eo rss,etimes,args --sort=-rss | awk 'NR > 1 && NR < 8 { printf "[memory]   %d MB %ds %s\n", $1 / 1024, $2, substr($0, length($0) - 70) }'
  if ((available < 900 || SECONDS > 1200)); then
    for pid in $(pgrep -f "Gradle Test Executor"); do
      timeout 30 jcmd "$pid" Thread.print | grep -A 45 -E '"(Test worker|main|SDK|AWT-EventQueue|DefaultDispatcher)'
      kill -9 "$pid"
    done
    kill "$build"
    pkill -9 java
    exit 1
  fi
  sleep 15
done
wait "$build"
