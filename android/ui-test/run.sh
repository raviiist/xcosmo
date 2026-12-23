#!/bin/bash
# Emulator smoke test for XCosmo: first-run flow, every tab, a satellite profile, settings.
set -u
PKG=com.dhruvaxtechnologies.xcosmo
APK=android/app/build/outputs/apk/qa/app-qa.apk
OUT=ui-shots
T=android/ui-test
mkdir -p "$OUT"
log() { echo "== $*" | tee -a "$OUT/steps.txt"; }
shot() { sleep "${2:-2.5}"; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
dismiss_anr() {  # emulator system dialogs ("Pixel Launcher isn't responding") — not our app
  for i in 1 2 3; do
    if grep -qiE "isn.t responding|not responding" /tmp/ui.xml 2>/dev/null; then
      P=$(python3 $T/find.py /tmp/ui.xml "Wait") && adb shell input tap $P && log "dismissed system ANR dialog"; sleep 2; dump
    else break; fi
  done
}
tap() {
  dump; dismiss_anr
  if P=$(python3 $T/find.py /tmp/ui.xml "$1" "${2:-0}"); then adb shell input tap $P; log "tap '$1' at $P"; sleep 1.5
  else log "NOT FOUND: '$1'"; cp /tmp/ui.xml "$OUT/notfound-$(echo "$1" | tr -c 'A-Za-z0-9' '_').xml"; fi
}
type_text() { adb shell input text "$1"; sleep 2; }
scroll_down() { adb shell input swipe 540 1700 540 700 350; sleep 1.2; }

adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 2130 >/dev/null
adb logcat -c
adb install -r "$APK" || { log "INSTALL FAILED"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION 2>/dev/null
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION 2>/dev/null

log "1. first run"
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true
adb shell am start -W -n $PKG/.ui.MainActivity --ez xc_test_noglobe true >/dev/null; sleep 8; dump; dismiss_anr; shot 01-language 2
tap "English"; shot 02-welcome
tap "NEXT"; shot 03-disclaimer
tap "I understand"; tap "NEXT"; shot 04-location
tap "CHOOSE LOCATION"; sleep 1
tap "City, place or"; adb shell input text "12.97,77.59"; sleep 3; shot 05-city-search
adb shell input keyevent KEYCODE_BACK; sleep 1
tap "12.9700, 77.5900"; sleep 1; shot 06-location-set
tap "ENTER XCOSMO"; sleep 60; shot 10-orbit 3
log "2. globe interactions"
tap "Filters"; shot 11-filters
tap "Filters"
adb shell input tap 540 1150; sleep 2; shot 12-globe-tap
log "3. passes"
tap "PASSES"; sleep 45; shot 20-passes 3
scroll_down; shot 21-passes-list
scroll_down; shot 22-passes-list2
tap "ISS (ZARYA)"; shot 23-pass-detail 3
adb shell input keyevent KEYCODE_BACK; sleep 1
log "4. find"
tap "FIND"; shot 30-find
tap "Name, NORAD number or launch ID"
type_text "STARLINK"; adb shell input keyevent KEYCODE_BACK; shot 31-search-starlink
adb shell input keyevent KEYCODE_DEL; sleep 0.3
for i in 1 2 3 4 5 6 7 8; do adb shell input keyevent KEYCODE_DEL; done
type_text "ISS"; adb shell input keyevent KEYCODE_BACK; shot 32-search-iss
tap "ISS (ZARYA)"; shot 33-sat-profile 6
scroll_down; shot 34-sat-profile-2
scroll_down; shot 35-sat-profile-3
tap "Export"; shot 38-export-dialog 2
tap "SAVE TO PHONE"; shot 39-export-saved 2
adb shell ls -l /sdcard/Download/XCosmo/ >> "$OUT/steps.txt" 2>&1 || true
tap "PASS SCHEDULE OVER GROUND STATIONS"; shot 36-stations 8
scroll_down; shot 37-stations-2
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
log "5. watch + space"
tap "WATCH"; shot 40-watch 5
tap "SPACE"; shot 50-launches 8
tap "Sky events"; shot 51-sky-events
tap "Deep space"; shot 52-deep-space 4
tap "Space weather"; shot 53-weather
log "6. settings"
tap "ORBIT"; sleep 3
tap "Settings"; shot 60-settings
for i in 1 2 3 4 5 6; do scroll_down; done
for i in 1 2 3 4 5 6 7; do tap "XCosmo 1."; done; shot 61-signature 3
adb shell input keyevent KEYCODE_BACK; sleep 1
scroll_down; shot 61-settings-2
scroll_down; shot 62-settings-3
tap "System health"; sleep 25; shot 63-health 2
scroll_down; shot 64-health-2
scroll_down; shot 65-health-3
scroll_down; shot 66-health-4
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
log "6b. Play Billing library fault (imitated): the app must survive and queue a report"
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n $PKG/.ui.MainActivity --ez xc_test_billing_glitch true --ez xc_test_noglobe true >/dev/null; sleep 8
if adb shell pidof $PKG >/dev/null; then log "billing glitch: app still running (OK)"; else log "billing glitch: APP DIED"; fi
tap "ORBIT"; sleep 2; tap "Settings"; sleep 2
for i in 1 2 3 4 5 6 7 8; do scroll_down; done
tap "System health"; sleep 20; shot 67-health-after-glitch 2
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
log "7. globe (WebGL on the emulator's software GPU — slow, just a look)"
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 75; shot 80-globe-live 2
log "7b. HPOP — orbit from state vector (ISS example), then on the live globe"
tap "FIND"; sleep 2; tap "Orbit from state vector"; shot 90-hpop 3
tap "ISS now"; shot 91-hpop-iss
scroll_down; scroll_down; scroll_down; tap "COMPUTE ORBIT"; sleep 25; shot 92-hpop-result 2
scroll_down; shot 93-hpop-result-2
scroll_down; shot 94-hpop-passes
tap "SHOW ORBIT ON 3-D GLOBE"; sleep 20; shot 95-hpop-globe 2
tap "Hide catalogue"; sleep 8; shot 96-hpop-globe-only 2
log "7c. My objects: import template (2 state vectors → HPOP + SGP4 fit), multi-location schedule, screening"
# the animated globe blocks uiautomator dumps → leave it by tapping the Find tab by position
adb shell input tap 540 2250; sleep 3
tap "FIND"; sleep 2; tap "Your own satellites from"; shot 100-myobj 3
tap "Template"; sleep 1; tap "PROCESS & ADD"; sleep 45; shot 101-myobj-added 2
scroll_down; scroll_down; shot 102-myobj-list
tap "Pass schedule (all)"; sleep 25; shot 105-schedule-multi 2
scroll_down; scroll_down; scroll_down; shot 106-schedule-2
for i in 1 2 3 4 5 6; do scroll_down; done; shot 107-schedule-3
adb shell input keyevent KEYCODE_BACK; sleep 2
for i in 1 2 3 4; do scroll_down; done
tap "SCREEN AGAINST"; sleep 120; shot 103-screening 2
scroll_down; shot 104-screening-2
adb shell input keyevent KEYCODE_BACK; sleep 1
log "8. hindi"
tap "Settings"; tap "हिन्दी"; adb shell input keyevent KEYCODE_BACK; sleep 2; shot 70-hindi-orbit
adb logcat -d > "$OUT/logcat.txt"
grep "XCGlobe" "$OUT/logcat.txt" > "$OUT/globe-console.txt" || true
grep -E "FATAL EXCEPTION|AndroidRuntime" -A 30 "$OUT/logcat.txt" > "$OUT/crash.txt" || echo "no crash" > "$OUT/crash.txt"
log "done"; cat "$OUT/crash.txt" | head -40
