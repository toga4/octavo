#!/bin/bash
# 起動しているエミュレータに octavo.apk を入れ、最初の画面が出ることを確かめる。device-tests にある、端末のテストも動かす
# 使い方: .github/scripts/smoke.sh <動かすテストのパッケージ>
set -euxo pipefail

tests=${1:?動かすテストのパッケージを渡す}

mkdir -p smoke
trap 'adb exec-out screencap -p > smoke/screen.png; adb logcat -d -b crash > smoke/crash.txt; adb logcat -d > smoke/log.txt' EXIT

adb shell settings put global hide_error_dialogs 1
# 起動の直後はエミュレータの負荷が高く、アプリの起動が時間切れになる
sleep 45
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

adb shell am start -W -n dev.clomie.octavo/.MainActivity
sleep 20
adb shell pidof dev.clomie.octavo
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml smoke/ui.xml
grep -q 'Octavo' smoke/ui.xml

# 利用者が OS の設定でリンクを許可したときに、画面のある URL をアプリで、ほかをブラウザで開く
adb shell pm set-app-links-user-selection --user 0 --package dev.clomie.octavo true github.com
opened() {
  adb shell am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "$1" >&2
  sleep 10
  adb shell dumpsys activity activities | grep topResumedActivity
}
if [[ $(opened https://github.com/toga4/octavo) != *dev.clomie.octavo/.MainActivity* ]]; then exit 1; fi
for path in pricing login/device; do
  if [[ $(opened "https://github.com/$path") == *dev.clomie.octavo* ]]; then exit 1; fi
done
adb shell am start -W -n dev.clomie.octavo/.MainActivity

test_package=dev.clomie.octavo.shared.test
adb install -t "$(find device-tests -name '*.apk')"
# am instrument は、テストが失敗しても 0 で終わる
adb shell am instrument -w -e package "$tests" "$test_package/androidx.test.runner.AndroidJUnitRunner" | tee smoke/tests.txt
for image in $(adb shell run-as "$test_package" ls files | grep '\.png' | tr -d '\r'); do
  adb exec-out run-as "$test_package" cat "files/$image" > "smoke/$image"
done
grep -q '^OK (' smoke/tests.txt
