#!/bin/bash
# 起動しているエミュレータに octavo.apk を入れ、最初の画面が出ることを確かめる
set -euxo pipefail

mkdir -p smoke
trap 'adb exec-out screencap -p > smoke/screen.png; adb logcat -d -b crash > smoke/crash.txt; adb logcat -d > smoke/log.txt' EXIT

adb shell settings put global hide_error_dialogs 1
# 起動の直後はエミュレータの負荷が高く、アプリの起動が時間切れになる
sleep 45
adb install octavo.apk
adb shell am start -W -n dev.clomie.octavo/.MainActivity
sleep 20
adb shell pidof dev.clomie.octavo
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml smoke/ui.xml
grep -q 'Octavo' smoke/ui.xml
