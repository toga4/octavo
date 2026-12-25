#!/bin/bash
# 起動しているエミュレータに octavo.apk を入れ、最初の画面が出ることを確かめる。device-tests にある、端末のテストも動かす
set -euxo pipefail

mkdir -p smoke
trap 'adb exec-out screencap -p > smoke/screen.png; adb logcat -d -b crash > smoke/crash.txt; adb logcat -d > smoke/log.txt' EXIT

adb shell settings put global hide_error_dialogs 1
# 起動の直後はエミュレータの負荷が高く、アプリの起動が時間切れになる
sleep 45
adb install octavo.apk

# PR のリンクだけを受け取り、ログインの画面などはブラウザに任せる
handlers() { adb shell pm query-activities --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "$1"; }
for url in https://github.com/toga4/octavo/pull/42 https://github.com/toga4/octavo/pull/42/files; do
  if [[ $(handlers "$url") != *dev.clomie.octavo* ]]; then exit 1; fi
done
for url in https://github.com/login/device https://github.com/toga4/octavo/pull/42/checks; do
  if [[ $(handlers "$url") == *dev.clomie.octavo* ]]; then exit 1; fi
done

adb shell am start -W -n dev.clomie.octavo/.MainActivity
sleep 20
adb shell pidof dev.clomie.octavo
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml smoke/ui.xml
grep -q 'Octavo' smoke/ui.xml

test_package=dev.clomie.octavo.shared.test
adb install -t "$(find device-tests -name '*.apk')"
# am instrument は、テストが失敗しても 0 で終わる
for number in {1..40}; do
  adb exec-out screencap -p > "smoke/frame-$number.png"
  sleep 1
done &
adb shell am instrument -w "$test_package/androidx.test.runner.AndroidJUnitRunner" | tee smoke/tests.txt
adb shell dumpsys window windows > smoke/windows.txt
wait
adb exec-out run-as "$test_package" cat files/diagram.png > smoke/diagram.png
grep -q '^OK (' smoke/tests.txt
