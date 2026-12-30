#!/bin/bash
# 起動しているエミュレータに octavo.apk を入れ、最初の画面が出ることを確かめる。device-tests にある、端末のテストも動かす
# 使い方: .github/scripts/smoke.sh <画像とログを置くディレクトリ> [am instrument に渡す、テストを選ぶ引数]
set -euxo pipefail

out=${1:?画像とログを置くディレクトリを渡す}
shift

mkdir -p "$out"
trap 'adb exec-out screencap -p > "$out/screen.png"; adb logcat -d -b crash > "$out/crash.txt"; adb logcat -d > "$out/log.txt"' EXIT

# コマンドが成功するまで、1 秒おきに 60 回まで試す
wait_until() {
  for _ in {1..60}; do
    if "$@"; then return; fi
    sleep 1
  done
  return 1
}

adb shell settings put global hide_error_dialogs 1
# 起動の直後はエミュレータの負荷が高く、アプリの起動が時間切れになる。CPU が空くまで、長くても 45 秒ほど待つ
for _ in {1..15}; do
  if (( $(adb shell vmstat 3 2 | awk 'END { print $15 }') >= 70 )); then break; fi
done
adb install octavo.apk

# マニフェストの形を OS が読めることだけを確かめる。どの URL を受け取るかは、ReceivedLinkTest が確かめる
handlers() { adb shell pm query-activities --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "$1"; }
for path in toga4/octavo/pull/42 toga4/octavo pricing; do
  if [[ $(handlers "https://github.com/$path") != *dev.clomie.octavo* ]]; then exit 1; fi
done
# 除く URL を、Android 14 までの OS は読まない
if (( $(adb shell getprop ro.build.version.sdk) >= 35 )); then
  for path in login/device toga4/octavo/releases/download/v1/octavo.apk; do
    if [[ $(handlers "https://github.com/$path") == *dev.clomie.octavo* ]]; then exit 1; fi
  done
fi

shows_app() {
  adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml "$out/ui.xml" && grep -q 'Octavo' "$out/ui.xml"
}
adb shell am start -W -n dev.clomie.octavo/.MainActivity
wait_until shows_app
adb shell pidof dev.clomie.octavo

# 利用者が OS の設定でリンクを許可したときに、画面のある URL をアプリで、ほかをブラウザで開く
adb shell pm set-app-links-user-selection --user 0 --package dev.clomie.octavo true github.com
open_link() {
  adb shell am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "https://github.com/$1"
}
shown=''
# パッケージ $1 の同じ画面を、続けて 2 回見たときに成功する。
# ブラウザは、URL を受け取る画面から次の画面へ移る。その途中で次の URL を開くと、アプリの画面が始まらない
is_shown() {
  local previous=$shown
  # topResumedActivity と違い、対応するすべての版の OS が出す
  shown=$(adb shell dumpsys activity activities | grep '^  ResumedActivity:')
  if [[ $shown != *" $1/"* || $shown != "$previous" ]]; then return 1; fi
}
# 前に開いた画面を見て通らないように、アプリとブラウザを交互に開く
open_link pricing
wait_until is_shown com.android.chrome
open_link toga4/octavo
wait_until is_shown dev.clomie.octavo
# アプリが受け取った URL を、ブラウザに渡していないことを確かめる
sleep 5
is_shown dev.clomie.octavo
open_link login/device
wait_until is_shown com.android.chrome
adb shell am start -W -n dev.clomie.octavo/.MainActivity

test_package=dev.clomie.octavo.shared.test
adb install -t "$(find device-tests -name '*.apk')"
# am instrument は、テストが失敗しても 0 で終わる
adb shell am instrument -w "$@" "$test_package/androidx.test.runner.AndroidJUnitRunner" | tee "$out/tests.txt"
for image in $(adb shell run-as "$test_package" ls files | grep '\.png' | tr -d '\r'); do
  adb exec-out run-as "$test_package" cat "files/$image" > "$out/$image"
done
grep -q '^OK (' "$out/tests.txt"
