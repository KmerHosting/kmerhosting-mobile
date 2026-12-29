#!/bin/bash
# Runs on an Android emulator (see .github/workflows/phone.yml): opens the app as a new customer, then every screen of
# the gallery, and prints small pictures as text so they can be read from the log.
set -u
APP=com.kmerhosting.app
OUT=${OUT:-shots}
mkdir -p "$OUT"
adb shell wm size 780x1688
adb shell wm density 320
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put secure show_ime_with_hard_keyboard 0
# "Pixel Launcher is not responding", on a slow machine, must not cover the app.
adb shell settings put global hide_error_dialogs 1

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
where() { adb shell uiautomator dump /sdcard/w.xml > /dev/null 2>&1; adb shell cat /sdcard/w.xml; }
# Touches the last element whose text or description is exactly $1 (titles and labels come before their button or field).
touch_text() {
  local b i
  for i in 1 2 3 4; do
    b=$(where | sed 's/>/>\n/g' | grep -E "(text|content-desc)=\"$1\"" | tail -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
    [ -n "$b" ] && break
    sleep 1
  done
  [ -z "$b" ] && { echo "NOT FOUND: $1"; return 1; }
  set -- $b
  adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}

if [ "${1:-all}" != gallery ] && [ "${1:-all}" != store ] && [ "${1:-all}" != customer ]; then
  adb logcat -c
  adb shell am start -W -n $APP/.MainActivity | grep -E "TotalTime|Status"
  sleep 1; shot a01-start
  sleep 6; shot a02-sign-in
  where | sed 's/>/>\n/g' | grep -oE '(text|content-desc)="[^"]+"' | sort -u | head -40
  touch_text "English"; sleep 3; shot a03-languages
  touch_text "Français"; sleep 3; shot a04-french
  touch_text "Français"; sleep 3; touch_text "English"; sleep 3
  touch_text "Email address"; sleep 2; adb shell input text "nobody@example.com"; sleep 2; shot a05-typing
  adb shell input keyevent 4; sleep 1; touch_text "Password"; sleep 2; adb shell input text "NotAPassword1"; sleep 1; adb shell input keyevent 4; sleep 12; shot a06-filled
  touch_text "Sign in"; sleep 4; shot a07a-wait; sleep 40; shot a07-answer
  adb shell cmd uimode night yes; sleep 3; shot a08-dark; adb shell cmd uimode night no; sleep 2
  touch_text "Create an account"; sleep 3; shot a09-register; adb shell input keyevent 4; sleep 2
  touch_text "Continue with GitHub"; sleep 12; shot a11-github; adb shell input keyevent 4; sleep 4; shot a12-back
  touch_text "Continue with Google"; sleep 12; shot a13-google; adb shell input keyevent 4; sleep 4; shot a14-back
  echo "---- crashes and errors of the app"
  adb logcat -d -v brief AndroidRuntime:E "*:S" | head -60
  adb logcat -d -v brief | grep -iE "chromium|KmerHosting" | grep -iE "error|fail|refused" | head -20
fi

if [ "${1:-all}" != app ] && [ "${1:-all}" != store ] && [ "${1:-all}" != customer ] && [ -n "${SCENES:-}" ]; then
  adb shell am force-stop $APP
  for s in $SCENES; do
    n=${s%:*}; m=${s#*:}; [ "$m" = d ] && dark=true || dark=false
    adb shell am start -n $APP/.GalleryActivity --es scene "$n" --ez dark $dark > /dev/null
    sleep 1.2; shot "g$n-$m"
  done
  adb logcat -d -v brief AndroidRuntime:E "*:S" | head -60
fi

# The whole app, signed in with invented answers of the servers (see GalleryActivity), touched like a customer does.
if [ "${1:-all}" = customer ]; then
  adb shell settings put global window_animation_scale 1
  adb shell settings put global transition_animation_scale 1
  adb shell settings put global animator_duration_scale 1
  adb logcat -c
  adb shell am start -W -n $APP/.GalleryActivity --es customer Busy | grep Status
  sleep 5; shot c01-home
  touch_text "Account"; sleep 2; shot c02-account
  touch_text "Billing"; sleep 3; shot c03-billing
  adb shell input swipe 390 1300 390 200 200; sleep 1; adb shell input swipe 390 1300 390 200 200; sleep 2; shot c04-history
  adb shell input swipe 390 300 390 1400 200; sleep 1; adb shell input swipe 390 300 390 1400 200; sleep 1
  touch_text "Invoices and receipts"; sleep 2; shot c05-documents; adb shell input keyevent 4; sleep 2
  touch_text "Upcoming renewals"; sleep 2; shot c06-renewals; adb shell input keyevent 4; sleep 2
  adb shell input keyevent 4; sleep 2; shot c07-account
  touch_text "Services"; sleep 2; shot c08-services
  touch_text "vps-douala-01"; sleep 3; shot c09-vps
  touch_text "Support"; sleep 2; shot c10-support
  touch_text "Home"; sleep 2; shot c11-home
  echo "---- crashes"
  adb logcat -d -v brief AndroidRuntime:E "*:S" | head -60
  adb shell pidof $APP > /dev/null && echo "STILL OPEN" || echo "CLOSED"
fi

# Pictures of the store page: real screens with invented customers, 1080 x 1920, full battery and network, no alert.
if [ "${1:-all}" = store ]; then
  adb shell wm size 1080x1920
  adb shell wm density 440
  adb shell settings put global sysui_demo_allowed 1
  demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
  # The machine is still busy after its start, and misses requests: wait, then ask for the clock and the battery each
  # time. The network is asked once, or a second Wi-Fi sign appears.
  clean_bar() {
    demo enter
    demo clock -e hhmm 1024
    demo battery -e level 100 -e plugged false
    demo notifications -e visible false
  }
  sleep 20; clean_bar; sleep 2
  demo network -e wifi show -e level 4 -e fully true
  demo network -e mobile show -e datatype lte -e level 4 -e fully true
  for l in en fr; do
    for s in $SCENES; do
      n=${s%:*}; m=${s#*:}; [ "$m" = d ] && dark=true || dark=false
      # Screens with words written by the customer have a French twin.
      scene=$n; [ $l = fr ] && case $n in 5.21|10.1|11.2) scene=${n}f ;; esac
      adb shell am start -n $APP/.GalleryActivity --es scene "$scene" --ez dark $dark --es language $l > /dev/null
      clean_bar; sleep 3; shot "store-$l-$n-$m"
    done
  done
  adb logcat -d -v brief AndroidRuntime:E "*:S" | head -40
fi
