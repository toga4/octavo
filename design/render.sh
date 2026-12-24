#!/bin/bash
# 画面のデザインを、design/build/<画面の名前>.png に描く。
# 使い方: design/render.sh [画面の名前...] (例: design/render.sh Home Talk)。名前を省くと、すべての画面を描く
set -euo pipefail

cd "$(dirname "$0")"
readonly port=18977

chrome=${CHROME:-}
for candidate in '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome' google-chrome chromium; do
  [[ -n $chrome ]] || chrome=$(command -v "$candidate" || true)
done
[[ -n $chrome ]] || { echo 'Chrome が見つからない。環境変数 CHROME で実行ファイルを指定する' >&2; exit 1; }

names=("$@")
if [[ $# -eq 0 ]]; then
  for file in *.dc.html; do names+=("${file%.dc.html}"); done
fi

mkdir -p build
profile=$(mktemp -d)
python3 -m http.server "$port" --bind 127.0.0.1 >/dev/null 2>&1 &
server=$!
trap 'kill "$server"; wait "$server" 2>/dev/null || true; rm -r "$profile"' EXIT
until curl --silent --fail --output /dev/null "http://127.0.0.1:$port/canvas.json"; do
  kill -0 "$server" 2>/dev/null || { echo "ポート $port を使えない" >&2; exit 1; }
  sleep 0.2
done

for name in "${names[@]}"; do
  [[ -f $name.dc.html ]] || { echo "$name.dc.html が無い" >&2; exit 1; }
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --user-data-dir="$profile" \
    --force-device-scale-factor=2 --window-size=412,915 --virtual-time-budget=15000 \
    --screenshot="build/$name.png" "http://127.0.0.1:$port/$name.dc.html" 2>/dev/null
  echo "design/build/$name.png"
done
