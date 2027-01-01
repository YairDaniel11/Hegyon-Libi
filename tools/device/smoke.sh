#!/usr/bin/env bash
# Runs the release APK on an Android 4.4 emulator: opens the app, a prayer, and the
# assistant's request, and prints the crashes and the log. Used by CI only.
set -u
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
python3 -m pip install -q pillow --break-system-packages 2>/dev/null
OUT=device-out; mkdir -p "$OUT"
A="timeout 120 adb"
$A wait-for-device
$A shell getprop ro.build.version.release
$A logcat -c
ver() { $A shell dumpsys package il.hegyonlibi | tr -d '\r' | grep -o "versionCode=[0-9]*\|versionName=.*"; }
shot() { $A shell screencap -p /data/local/tmp/s.png && $A pull /data/local/tmp/s.png "$OUT/$1.png" >/dev/null 2>&1; }
# a picture of the screen in the log itself, to be looked at (small: 240x320)
see() { $A shell screencap -p /data/local/tmp/s.png; $A pull /data/local/tmp/s.png "$OUT/$1.png" >/dev/null 2>&1
  python3 -c "import sys;from PIL import Image;Image.open(sys.argv[1]).convert('RGB').quantize(32).save(sys.argv[2],optimize=True)" "$OUT/$1.png" "$OUT/s8.png"; echo "PNG $1 $(base64 -w0 "$OUT/s8.png")"; }
alive() { $A shell ps | grep -c il.hegyonlibi; }
pid() { $A shell ps | grep il.hegyonlibi | head -1 | awk '{print $2}'; }
# the main thread's stack (and the others): shows where the app is stuck
stacks() { local p; p=$(pid); [ -n "$p" ] || { echo "no process"; return; }
  $A shell rm -f /data/anr/traces.txt; $A shell kill -3 "$p"; sleep 3
  $A shell cat /data/anr/traces.txt | tr -d '\r' | awk '/^"main"/,/^$/' | head -60
  $A shell cat /data/anr/traces.txt | tr -d '\r' | grep -A25 '^"' | grep -v '^"main"' | head -120; }
mem() { $A shell dumpsys meminfo il.hegyonlibi | grep -E "TOTAL|Dalvik Heap|Native Heap" | head -4; }
# what is on screen: the focused control and the first texts (uiautomator exists on 4.4)
screen() { $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1
  $A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -o 'text="[^"]*"[^/]*focused="true"\|focused="true"' | head -3 | sed 's/^/  focus: /'
  $A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"' | head -12 | tr '\n' ' '; echo; }
key() { $A shell input keyevent "$1"; sleep "${2:-1}"; }
step() { echo "== $1  ($(date +%T))"; }
PREFS=/data/data/il.hegyonlibi/shared_prefs/settings.xml
texts() { $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; $A shell cat /data/local/tmp/u.xml | tr -d '\r' > "$OUT/u.xml"
  python3 -W ignore tools/device/look.py texts "$OUT/u.xml"; }
look() { shot "$1"; $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; $A shell cat /data/local/tmp/u.xml | tr -d '\r' > "$OUT/u.xml"
  python3 -W ignore tools/device/look.py "$2" "$OUT/u.xml" "$OUT/$1.png" "$3"; }
# tap a view by its text or description, found with uiautomator
tapby() { $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1
  local b; b=$($A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -E "(text|content-desc)=[\"']$1[\"']" | grep -o 'bounds="[^"]*"' | head -1 | tr -dc '0-9,[]' | tr '[],' '   ')
  set -- $b; [ $# -ge 4 ] && { $A shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); echo "  tapped $*"; } || echo "  not found"; sleep 3; }
# settings and three prayers of the user, put in as root
# starts the app with exactly these settings, given as name=value (a number, true/false, or words)
setp() { local kv k v x="<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>"
  for kv in nusach=ashkenaz teamim=all ${RESUME-resume=false} "$@"; do k=${kv%%=*}; v=${kv#*=}
    case "$v" in true|false) x="$x<boolean name=\"$k\" value=\"$v\" />";; *[!0-9]*) x="$x<string name=\"$k\">$v</string>";; *) x="$x<int name=\"$k\" value=\"$v\" />";; esac; done
  echo "$x</map>" > "$OUT/settings.xml"; $A shell am force-stop il.hegyonlibi; $A shell rm -f $PREFS.bak; $A push "$OUT/settings.xml" $PREFS >/dev/null 2>&1; $A shell chmod 666 $PREFS; $A shell chmod 777 ${PREFS%/*}
  $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null 2>&1; sleep 5; key 19; }  # a key ends the touch mode of the taps
# opens a row of the page by its words: down until it is seen, then a tap
find() { local i; for i in 1 2 3 4 5 6 7 8 9; do tapby "$1" | grep -q tapped && { echo "  opened $1"; return; }; for j in 1 2 3 4 5; do $A shell input keyevent 20; done; done; echo "  no $1"; }
at() { $A logcat -d -v time | tr -d '\r' | grep -E "\[hegyon\] (at|jump|x?[a-z:]* begins)" | tail -"$1" | sed 's/^.*\[hegyon\]/   /'; }
# ---- the notes on 1.1, second list ----
real() { $A shell wm size 240x320 >/dev/null; $A shell wm density 120 >/dev/null; sleep 6; }   # the user's phone
usual() { $A shell wm size reset >/dev/null; $A shell wm density reset >/dev/null; sleep 6; }
KBD=""
kbd() { KBD=$($A shell getevent -p 2>/dev/null | tr -d '\r' | awk '/add device/{d=$NF} /name:.*(qwerty|AT Translated|keyboard)/{print d; exit}'); echo "  keyboard: $KBD"; }
hold() { $A shell "sendevent $KBD 1 $1 1; sendevent $KBD 0 0 0; sleep $2; sendevent $KBD 1 $1 0; sendevent $KBD 0 0 0"; }
WIN=il.hegyonlibi/il.hegyonlibi.MainActivity
# the times at which the screen really showed a new frame, from the system itself
frames() { $A shell dumpsys SurfaceFlinger --latency $WIN | tr -d '\r' | awk 'NR>1 && NF==3 && $2>0 && $2<9e18 {t=$2/1e6; if (p) {g=t-p; n++; s+=g; if (g>m) m=g; if (g>40) l++}; p=t} END {if (n) printf "  screen: %d frames, average %.0f ms, longest %.0f ms, over 40 ms: %d\n", n, s/n, m, l+0; else print "  screen: no data"}'; }
scrolls() { kbd; for te in none all; do for j in false true; do setp teamim=$te justify=$j style=clean mode=light; key 8 5; key 11 1; key 11 1
  $A shell dumpsys SurfaceFlinger --latency-clear $WIN >/dev/null; hold 108 2; echo "  teamim=$te justify=$j:"; frames; sleep 1; $A logcat -d | tr -d '\r' | grep "\[hegyon\] rolled" | tail -1 | sed 's/^.*\[hegyon\]/   /'; $A shell am force-stop il.hegyonlibi; done; done; }
item() { $A shell am start -n il.hegyonlibi/.MainActivity --es item "$1" >/dev/null 2>&1; sleep "${2:-2}"; }
inplace() { $A logcat -d | tr -d '\r' | grep "\[hegyon\] in place" | tail -"$1" | sed 's/^.*\[hegyon\]/   /'; }
# the words around $2 on the screen, without vowels
plain() { python3 -c "import re,sys;t=re.sub('[\u0591-\u05c7]','',open(sys.argv[1],encoding='utf8').read());i=t.find(sys.argv[2]);print(t[max(0,i-25):i+35] if i>=0 else '')" "$1" "$2"; }
value() { $A shell cat $PREFS | tr -d '\r' | grep -o "name=\"$1\"[^/]*" | head -1; }
notes2() {
  step "a held key: the text goes on evenly (as on the user's phone: 240x320)"; real; scrolls
  step "a press on + and on a switch: only that row changes, the focus stays"; $A logcat -c
  setp alert=true lineSpacing=10; item page:settings 3; find "רטט אחרי .דקות.: הגדלה"; inplace 1; texts | grep -A4 "רטט אחרי"; value alertMinutes
  key 20 1; key 20 1; texts | grep "\* "; key 23 2; inplace 1; key 23 2; inplace 1; texts | grep "\* "; value alertSeconds
  find "דפדוף בנגיעה"; inplace 1; value tapPaging; find "שורת מקשים בתחתית"; value showKeys; texts | grep -A2 "שורת מקשים"
  echo "  zmanim, two days on:"; item page:zmanim 3; key 11 1; key 11 1; inplace 2; texts | head -3
  echo "  the calendar:"; item page:calendar 3; key 11 1; inplace 1; texts | head -3
  step "the settings: the first group"; setp style=clean mode=light; item page:settings 3; texts | head -12; see 80-settings
  step "line spacing: from 1 down to 0.7, then up; 0.5 of an older version"; item page:look 3; tapby "ריווח שורות: הקטנה"; value lineSpacing; tapby "ריווח שורות: הקטנה"; value lineSpacing; texts | grep -A2 "ריווח"; tapby "ריווח שורות: הקטנה"; value lineSpacing; for i in 1 2 3; do tapby "ריווח שורות: הגדלה"; value lineSpacing; done; inplace 1
  for v in 7 9 10; do setp lineSpacing=$v; key 8 5; key 11 1; key 11 1; see "81-spacing-$v"; done; setp; item page:look 3; see 81-look; setp style=classic mode=light; item page:settings 3; see 81-classic; item page:about 3; key 20 1; key 20 1; see 81-about-2
  step "a theme: its picture, back, then taken"; setp style=clean mode=light; item page:theme 3; texts | head -8; see 82-themes; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; see 82-themes-2; item page:theme 3
  key 20 1; key 20 1; key 20 1; key 23 3; texts | head -20; see 83-picture; key 4 2; echo "  after back:"; value style; texts | head -2
  key 23 3; key 23 4; echo "  after the second press:"; value style; texts | grep "נבחרה\|ערכת"; $A logcat -d | tr -d '\r' | grep "theme .* chosen" | tail -1
  key 20 1; key 23 3; tapby "בחירה"; echo "  by touch:"; value style
  step "דיו: a row in focus"; for m in light dark; do setp style=dyo mode=$m; item page:settings 3; key 20 1; key 20 1; look "84-dyo-$m" colors ""; see "84-dyo-$m"; key 4 2; key 20 1; see "85-dyo-home-$m"; done; setp style=dyo mode=light; see 85-dyo-hero
  step "te'amim: the explanation is in the list"; setp style=clean mode=light; item page:settings 3; find "טעמי המקרא"; texts; see 87-teamim; key 4 1
  step "a reminder: vibration, sound, both"
  NOW=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r')
  for al in both vibrate sound; do $A shell date -s 20270429.180000 >/dev/null; setp omerReminder=true omerAt=1262 omerAlert=$al; $A shell date -s 20270429.180205 >/dev/null
    $A shell am broadcast -a il.hegyonlibi.REMINDER -n il.hegyonlibi/.ReminderReceiver >/dev/null; sleep 4
    $A logcat -d | tr -d '\r' | grep "\[hegyon\] reminder" | tail -1 | sed 's/^.*\[hegyon\]/   /'; $A shell dumpsys notification | tr -d '\r' | grep -A12 "pkg=il.hegyonlibi" | grep -o "defaults=[^ ]*" | head -1; $A shell am force-stop il.hegyonlibi; done
  $A shell date -s "$NOW" >/dev/null
  setp omerReminder=true; item page:settings 3; find "צורת התזכורת לעומר"; texts; tapby "רטט בלבד"; value omerAlert; item page:zmanim 3; key 20 1; key 23 2; texts | tail -14; key 4 1
  step "אודות, and the credits in their window"; item page:about 3; texts; see 86-about; key 20 1; key 23 2; texts | head -8; see 86-credits; key 20 1; key 20 1; key 20 1; key 20 1; see 86-credits-2; key 20 1; key 20 1; texts | tail -6
  for i in $(seq 1 12); do key 19 0; done; sleep 1; echo "  back up:"; texts | head -8; see 86-credits-3; key 23 4; echo "  the site, by the middle key:"; $A logcat -d | tr -d '\r' | grep -E "\[hegyon\] site|START.*tfilon" | tail -2 | cut -c1-200; $A shell dumpsys activity | tr -d '\r' | grep mFocusedActivity; $A shell am force-stop com.android.browser; sleep 2
  step "words that have no room, in every theme"; $A shell setprop log.tag.hegyon.audit DEBUG
  for st in clean night classic dyo yam zayit heres pehham hatzot yaar; do $A logcat -c; setp style=$st mode=light alert=true omerReminder=true showNumbers=true sickNames=x
    for pg in settings look theme keys about zmanim calendar tehillim more; do item page:$pg 1; done; key 4 1; see "88-home-$st"; item page:settings 1; find "נוסח" >/dev/null; key 4 1; $A logcat -d | tr -d '\r' | grep "\[hegyon\] cut" | sed 's/^.*\[hegyon\] //' | sort | uniq -c | head -40 > "$OUT/cut.txt"; echo "  $st: $(wc -l < "$OUT/cut.txt") cut, $($A logcat -d | grep -c 'hegyon. audit') pages and windows looked at"; cat "$OUT/cut.txt"; done
  $A shell setprop log.tag.hegyon.audit INFO; usual
}
# ---- the notes on 1.2 ----
begins() { $A logcat -d | tr -d '\r' | grep -E "\[hegyon\] (at|x?[a-z:_]* begins)" | tail -1 | sed 's/^.*\[hegyon\]/   /'; }
nights() { $A logcat -d | tr -d '\r' | grep "\[hegyon\] night" | tail -1 | sed 's/^.*\[hegyon\]/   /'; }
backlight() { $A shell dumpsys power | tr -d '\r' | grep -m1 -i "mScreenBrightnessOverrideFromWindowManager\|screenBrightness=" | sed 's/^ */    /'; }
alarm() { $A shell dumpsys alarm | tr -d '\r' | grep -A3 "il.hegyonlibi" | grep -m1 -o "when=[^ ]*"; }
notes3() {
  real
  step "a page is turned by whole lines: down to the end and up again, in fonts, sizes and spacings"
  for v in "font=david fontSize=22 lineSpacing=10" "font=david fontSize=34 lineSpacing=15" "font=rashi fontSize=16 lineSpacing=7" "font=ezra fontSize=27 lineSpacing=8" "font=frank fontSize=22 lineSpacing=20 hideBar=false" "font=david fontSize=24 lineSpacing=12 fullScreen=true" "font=keter fontSize=22 justify=true showKeys=false"; do
    setp nusach=sfard teamim=usual $v; key 10 5; $A logcat -c; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do key 15 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do key 9 1; done
    $A logcat -d | tr -d '\r' > "$OUT/pages.txt"; echo "  $v:"; python3 tools/device/look.py pages "$OUT/pages.txt"; done
  step "the same, quickly: five presses one after the other"; setp nusach=sfard; key 10 5; $A logcat -c; $A shell "input keyevent 15; input keyevent 15; input keyevent 15; input keyevent 15; input keyevent 15"; sleep 2; $A logcat -d | tr -d '\r' | grep "\[hegyon\] \(page\|seen\)" | sed 's/^.*\[hegyon\]/   /'
  step "the arrows turn a page, 2 and 8 go a few lines"; setp nusach=sfard arrowsPage=true; key 10 5; soft; $A logcat -c; key 20 1; key 15 1; $A logcat -d | tr -d '\r' | grep "\[hegyon\] \(page\|seen\|rolled\)" | sed 's/^.*\[hegyon\]/   /'
  step "a held page key comes to rest on a line"; kbd; $A logcat -c; hold 108 2; sleep 1; $A logcat -d | tr -d '\r' | grep "\[hegyon\] \(page\|seen\|rolled\)" | sed 's/^.*\[hegyon\]/   /'; see 91-held
  step "the spaces between the blessings"
  for n in sfard edot_mizrach; do setp nusach=$n teamim=usual withMinyan=false; key 9 5; for i in $(seq 1 9); do texts > "$OUT/t.txt"; grep -q "שפתי תפתח" "$OUT/t.txt" && break; key 11 1; done; see "92-amidah-$n-1"; for i in 2 3 4 5; do key 15 1; see "92-amidah-$n-$i"; done; done
  step "night mode: always, in the settings, a window, and a prayer; 7 and 9"; setp style=clean mode=light night=on; nights; backlight; see 93-home; item page:settings 3; key 20 1; key 20 1; key 20 1; see 93-settings; key 23 2; texts; see 93-window; key 4 1; key 4 1
  key 10 4; see 93-prayer; for k in 14 14 14 14 16; do key $k 1; nights; done; value nightLight; see 93-dark; key 10 1; $A logcat -d | grep -c "FATAL"; key 4 1
  echo "  only in the prayer before sleep:"; setp style=clean mode=light night=shema; nights; item x:kriat_shema_al_hamita 4; nights; see 94-shema; key 16 1; nights; key 4 2; nights; backlight
  echo "  strong, in a dark theme:"; setp style=night mode=dark night=on nightFilter=strong; key 10 4; nights; see 94-strong
  echo "  off: 7 does nothing, 9 is the end as before"; setp nusach=sfard; key 10 4; key 14 1; begins; key 16 2; $A logcat -d | grep -c "\[hegyon\] night true"; texts | head -4; key 8 1; texts | head -4; key 10 2; texts | head -4
  step "the whole screen, on a phone with keys only and then with touch"; $A shell setprop log.tag.hegyon.keys DEBUG; setp nusach=sfard fullScreen=true; key 10 4; see 95-keys; key 15 1; see 95-keys-2; key 12 2; see 95-keys-window; key 4 1; key 4 2; see 95-keys-home; $A shell setprop log.tag.hegyon.keys INFO; setp nusach=sfard fullScreen=true; key 10 4; see 95-full; key 15 1; key 12 2; see 95-full-window; key 4 1; see 95-full-after; key 4 2; see 95-home
  step "a prayer opens at a section: ברכת המזון without the זימון"; setp nusach=sfard; key 12 4; begins; key 4 1; item page:start 3; texts; tapby "ברכת המזון"; texts | head -9; key 10 3; texts | grep -A1 "ברכת המזון"; $A shell cat $PREFS | tr -d '\r' | grep -o 'name="start:[^/]*'
  key 4 2; key 12 4; begins; key 8 2; texts | head -3; key 4 1; echo "  the assistant asks for a section of it:"; $A shell am start -a il.ozerishi.action.OPEN_ITEM --es id "'prayer=x:birkat_hamazon&section=הרחמן'" -n il.hegyonlibi/.MainActivity >/dev/null; sleep 4; begins
  echo "  with 'go on where I stopped':"; RESUME=resume=true; setp nusach=sfard "start:x:birkat_hamazon=ברכת הזן|0"; key 12 4; begins; key 11 1; key 11 1; begins; key 4 2; key 12 4; begins; key 4 1; unset RESUME
  step "a reminder only on Friday (from Wednesday 23 December 2026, 07:00)"; NOW=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r'); $A shell date -s 20261223.050000 >/dev/null
  setp nusach=sfard "reminders=SOF_SHMA_GRA:15"; $A shell am broadcast -a android.intent.action.TIME_SET -n il.hegyonlibi/.ReminderReceiver >/dev/null 2>&1; sleep 3; echo "  every day: $(alarm)"
  item page:zmanim 3; tapby "סוף זמן ק״ש גר״א"; texts | tail -8; see 96-remind; find "באילו ימים: כל יום"; texts; see 96-days; for d in "יום ראשון" "יום שני" "יום שלישי" "יום רביעי" "יום חמישי" "שבת"; do find "$d, נבחר"; done; see 96-days-2; find "שמירה"; sleep 2; see 96-days-3; value reminderDays; texts | grep -A1 "ק״ש גר״א"; echo "  on Friday: $(alarm)"
  $A shell date -s "$NOW" >/dev/null
  step "words that have no room, in the new rows"; $A shell setprop log.tag.hegyon.audit DEBUG; $A logcat -c; setp style=clean mode=light night=dark reminders=SOF_SHMA_GRA:15 reminderDays=SOF_SHMA_GRA:6 alert=true omerReminder=true; for pg in settings start zmanim about; do item page:$pg 2; done; $A logcat -d | tr -d '\r' | grep "\[hegyon\] \(cut\|audit\)" | sed 's/^.*\[hegyon\]/   /'; $A shell setprop log.tag.hegyon.audit INFO
  item page:settings 3; see 97-settings; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do $A shell input keyevent 20; done; sleep 1; see 97-settings-2
  step "how long a prayer takes to open"; for s in 8 9 10; do setp nusach=sfard; key $s 5; $A logcat -d | tr -d '\r' | grep "\[hegyon\] opened" | tail -1 | sed 's/^.*\[hegyon\]/   /'; done
  usual
}
crashes() { echo "== crashes: $($A logcat -d | grep -c 'FATAL EXCEPTION')"; $A logcat -d -v time | grep -A20 "FATAL EXCEPTION" | head -80; }
soft() { $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; $A shell cat /data/local/tmp/u.xml | tr -d '\r' > "$OUT/u.xml"
  python3 -W ignore tools/device/look.py softkeys "$OUT/u.xml"; }
if [ -f old.apk ]; then
  echo "== over the build before: its settings stay"
  $A root >/dev/null 2>&1; sleep 3; $A wait-for-device
  $A install -r old.apk; ver; $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 8
  echo "-- the build before: ערבית from the start, five times; then left at קריאת שמע and opened again; a heading"
  RESUME=""; for i in 1 2 3 4 5; do setp; key 10 4; texts | head -3; $A shell am force-stop il.hegyonlibi; done
  setp; key 10 4; key 13 2; key 4 2; key 10 4; texts | head -3; at 3; unset RESUME
  setp style=clean mode=light; key 82 2; key 23 3; key 23 3; look 00-heading-old word "עמידה"
  echo "-- the build before: a held key"; real; scrolls; usual
  P=/data/data/il.hegyonlibi/shared_prefs/settings.xml
  echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"nusach\">edot_mizrach</string><string name=\"style\">night</string><int name=\"fontSize\" value=\"27\" /></map>" > "$OUT/old.xml"
  $A shell am force-stop il.hegyonlibi; $A push "$OUT/old.xml" $P >/dev/null 2>&1; $A shell chmod 666 $P
  $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 6; $A shell am force-stop il.hegyonlibi
  $A install -r "$APK" | tee "$OUT/over.txt"; grep -q Success "$OUT/over.txt" || echo "  NOT installed over it (another key?)"; ver; $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 8
  $A shell cat $P | tr -d '\r' | grep -o 'name="\(nusach\|style\|fontSize\)"[^/]*'; echo "  crashes: $($A logcat -d | grep -c 'FATAL EXCEPTION')"
  $A uninstall il.hegyonlibi
fi
if [ -f before/draft.apk ]; then
  echo "== over the draft before, of the same version: its settings and prayers stay"
  $A root >/dev/null 2>&1; sleep 3; $A wait-for-device; $A install -r before/draft.apk; ver
  $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 8; $A shell am force-stop il.hegyonlibi
  D=/data/data/il.hegyonlibi; echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"nusach\">teiman_baladi</string><string name=\"style\">night</string><int name=\"fontSize\" value=\"27\" /><string name=\"tehillimMode\">week</string><string name=\"reminders\">SUNSET:15</string></map>" > "$OUT/old.xml"
  echo '[{"id":"a1","title":"TEST","text":"line"}]' > "$OUT/mine.json"
  $A push "$OUT/old.xml" $D/shared_prefs/settings.xml >/dev/null 2>&1; $A push "$OUT/mine.json" $D/files/mine.json >/dev/null 2>&1; $A shell chmod 666 $D/shared_prefs/settings.xml $D/files/mine.json
  $A logcat -c; $A install -r "$APK" | tee "$OUT/over.txt"; grep -q Success "$OUT/over.txt" || echo "  NOT installed over it"; ver; $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 8
  $A shell cat $D/shared_prefs/settings.xml | tr -d '\r' | grep -o 'name="[a-zA-Z]*"[^/]*'; screen; $A shell am start -n il.hegyonlibi/.MainActivity --es item page:mine >/dev/null; sleep 3; screen; echo "  crashes: $($A logcat -d | grep -c 'FATAL EXCEPTION')"
  $A uninstall il.hegyonlibi
fi
$A install -r "$APK" || exit 1
T0=$(date +%s)
$A root >/dev/null 2>&1; sleep 3; $A wait-for-device
$A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 8; $A shell am force-stop il.hegyonlibi
baladi() {
  step "the rite of תימן (בלדי): the settings, the prayers of a weekday, ליל שבת, and what is missing"
  local now; now=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r')
  $A shell date -s 20261223.090000 >/dev/null; setp nusach=teiman_baladi style=clean mode=light; item page:settings 3; texts | grep -A1 "נוסח" | head -4
  for k in 8 9 10; do setp nusach=teiman_baladi style=clean mode=light; key $k 5; echo "  key $k:"; texts | head -5; see "90-baladi-$k"
    $A logcat -d | tr -d '\r' | grep "\[hegyon\] opened" | tail -1 | sed 's/^.*\[hegyon\]/   /'; done
  setp nusach=teiman_baladi style=clean mode=light; key 9 5; for i in $(seq 1 12); do texts > "$OUT/t.txt"; grep -q "אתה גבור\|גבורות" "$OUT/t.txt" && break; key 11 1; done; key 20 1; see 91-baladi-amidah
  item page:look 3; see 92-baladi-look; item x:tefilat_haderech 3; texts | head -4; item x:birkat_hamazon 3; texts | head -4
  $A shell date -s 20261225.200000 >/dev/null; setp nusach=teiman_baladi; key 10 5; echo "  ליל שבת:"; texts | head -5
  $A shell date -s 20261226.140000 >/dev/null; setp nusach=teiman_baladi; key 9 5; echo "  מנחה of שבת, missing:"; texts | head -5
  $A shell date -s 20270208.090000 >/dev/null; setp nusach=teiman_baladi; key 8 5; key 12 3; echo "  ראש חודש, the parts of שחרית:"; for i in 1 2 3 4 5; do texts | grep "הלל\|מוסף\|תורה\|תתקבל"; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; done | awk '!x[$0]++'; see 93-baladi-parts
  $A shell date -s 20270502.210000 >/dev/null; setp nusach=teiman_baladi; item omer 4; echo "  ספירת העומר:"; texts | head -9; see 94-baladi-omer; item x:havdala 3; texts | head -4; item x:brit_milah 4; texts | head -5; item x:kinot_tisha_beav 4; texts | head -5; see 95-baladi-kinot; item page:about 3; find "קרדיטים"; sleep 2; for i in $(seq 1 12); do texts | grep "אור ההלכה" && break; key 20 1; key 20 1; done
  $A shell date -s "$now" >/dev/null; setp
}
# ---- the top bar of a prayer, without the full screen, on the user's screen ----
topbar() { local l; l=$($A logcat -d | tr -d '\r' | grep "\[hegyon\] top bar" | tail -1 | sed 's/^.*top bar //'); echo "  $1: ${l:-shown}, at $($A logcat -d | tr -d '\r' | grep -E "\[hegyon\] (at|[a-z:_]* begins)" | tail -1 | sed 's/^.* at (/(/;s/), section.*/)/')"; }
bars() {
  step "the top bar goes away on the way down and comes back on the way up, without the full screen"; real
  for k in DEBUG INFO; do $A shell setprop log.tag.hegyon.keys $k; echo " touch: $([ $k = INFO ] && echo yes || echo no)"; T=keys; [ $k = INFO ] && T=touch
    $A logcat -c; $A shell am force-stop il.hegyonlibi; $A shell rm -f $PREFS; $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null 2>&1; sleep 5; key 10 5; topbar "as installed, the beginning"; see "70-$T-0"
    key 20 2; topbar "one press of the arrow down"; see "70-$T-1"; key 20 2; key 20 2; topbar "two more"; see "70-$T-2"; key 19 2; topbar "one up"; see "70-$T-3"
    key 15 2; topbar "8"; see "70-$T-4"; key 9 2; topbar "2"; key 11 2; topbar "4, the next section"; key 20 2; topbar "and down"; key 13 2; topbar "6, the section before"
    key 8 2; $A logcat -c; key 7 4; topbar "scrolling by itself"; see "70-$T-5"; key 7 2; topbar "stopped"; key 8 2; $A logcat -c
    setp nusach=sfard hideBar=false; $A logcat -c; key 10 5; key 20 2; key 15 2; topbar "the setting off, down"; see "70-$T-6"; done
  $A logcat -c; setp nusach=sfard; key 10 5; $A shell input swipe 120 220 120 120 400; sleep 2; topbar "a finger, slowly up"; see 71-touch-1; $A shell input swipe 120 120 120 200 400; sleep 2; topbar "a finger, down"; see 71-touch-2
  $A shell input swipe 120 240 120 80 80; sleep 3; topbar "a quick finger"; $A shell input tap 120 230; sleep 2; topbar "a touch at the bottom"
  echo "  changed in the settings, over the prayer:"; key 82 2; texts | head -4; key 4 1; usual
}
# ---- what was added to 1.4 before it came out ----
ringer() { $A shell dumpsys audio | tr -d '\r' | grep -i -m3 "ringer mode\|mRingerMode\|- mode" | sed 's/^ */    /' | head -2; $A logcat -d | tr -d '\r' | grep "\[hegyon\] quiet" | tail -1 | sed 's/^.*\[hegyon\]/   /'; }
quicklog() { $A logcat -d | tr -d '\r' | grep "\[hegyon\] \(quick\|auto\)" | tail -"${1:-1}" | sed 's/^.*\[hegyon\]/   /'; }
launch() { $A shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n il.hegyonlibi/.MainActivity >/dev/null 2>&1; sleep "${1:-5}"; }
remind() { $A shell am broadcast -a il.hegyonlibi.REMINDER -n il.hegyonlibi/.ReminderReceiver >/dev/null 2>&1; sleep 5; $A logcat -d | tr -d '\r' | grep "\[hegyon\] reminder" | sed 's/^.*\[hegyon\]/   /'; $A logcat -c; }
news() {
  real; kbd; local now
  step "5 held: the quick menu; 5 pressed: the sections"; $A shell setprop log.tag.hegyon.keys DEBUG
  setp nusach=sfard; key 10 4; hold 6 1; sleep 2; quicklog; texts; see 60-quick; key 4 1; key 12 2; texts | head -4; key 4 1; hold 28 1; sleep 2; echo "  by the middle key:"; quicklog; texts | head -3; key 4 1
  key 11 1; key 11 1; hold 6 1; sleep 1; key 8 2; echo "  night:"; nights; value night; hold 6 1; sleep 1; key 10 2; value alert; hold 6 1; sleep 1; key 12 2; echo "  the start:"; $A shell cat $PREFS | tr -d '\r' | grep -o 'name="start:[^/]*'; key 4 2; key 10 4; begins
  setp nusach=sfard night=dark; key 10 4; nights; hold 6 1; sleep 1; key 8 2; nights; value night; key 4 2; nights
  step "the whole screen with a clock"; setp nusach=sfard fullScreen=true fullScreenClock=true; key 10 4; see 61-clock; key 15 1; see 61-clock-2; setp nusach=sfard fullScreen=true fullScreenClock=true style=night mode=dark font=rashi; key 10 4; see 61-clock-dark
  $A shell setprop log.tag.hegyon.keys INFO; setp nusach=sfard fullScreen=true fullScreenClock=true; key 10 4; see 61-clock-touch
  step "the phone in a prayer: as it was, vibrating, silent, and back"; for q in off vibrate silent; do $A logcat -c; setp nusach=sfard quiet=$q; echo "  $q, before:"; ringer; key 10 4; echo "  in the prayer:"; ringer; key 4 4; echo "  after it:"; ringer; done
  key 10 4; key 3 5; echo "  left by the home key:"; ringer; launch 4; echo "  and in it again:"; ringer;
  # not the power key: with its screen off this emulator does not answer any more (the sound stays as it was in the prayer, seen once)
  $A shell am force-stop il.hegyonlibi; sleep 2; echo "  the app was killed in the prayer:"; ringer; launch 5; echo "  and opened again:"; ringer
  hold 6 1; key 10 4; $A shell input keyevent 82; sleep 1; key 4 1
  step "touch: stops the scrolling and goes on with it"; setp nusach=sfard; key 8 4; $A logcat -c; key 7 3; $A shell input tap 120 200; sleep 2; $A shell input tap 120 200; sleep 3; $A shell input tap 120 200; sleep 1; quicklog 6
  $A logcat -c; setp nusach=sfard tapPaging=true; key 8 4; key 7 3; $A shell input tap 120 200; sleep 1; $A shell input tap 120 290; sleep 2; $A shell input tap 120 170; sleep 2; quicklog 4; $A logcat -d | tr -d '\r' | grep "\[hegyon\] page" | tail -1 | sed 's/^.*\[hegyon\]/   /'
  step "the menu of a touch screen"; setp nusach=sfard prayerMenu=menu; key 10 4; key 82 2; texts; see 62-menu; key 4 1
  step "straight into the prayer of now"; setp nusach=sfard openNow=true; $A shell am force-stop il.hegyonlibi; launch 6; texts | head -4; key 4 2; echo "  back:"; texts | head -5; key 3 2; launch 5; echo "  again from the launcher:"; texts | head -3; item page:zmanim 3; echo "  a widget:"; texts | head -2
}
# תחנון of מנחה on the screen: is there such a title in the list of sections, and what is under it.
# "date rite [setting=value]" for each
tachanun() { local x d n; for x in "$@"; do set -- $x; d=$1; n=$2; shift 2; $A shell date -s $d.130000 >/dev/null; setp nusach=$n "$@"; key 9 5; key 12 3
  for i in 1 2 3 4 5 6 7; do texts; for j in 1 2 3; do key 20 0; done; sleep 1; done > "$OUT/w.txt"
  echo "  $d $n $*: sections: $(grep "[0-9]\\. " "$OUT/w.txt" | sed 's/^[ *]*//' | awk '!x[$0]++' | tail -6 | tr '\n' ' ')"
  grep -q "[0-9]\\. תחנו" "$OUT/w.txt" || { echo "    no title of תחנון"; key 4 1; continue; }
  for i in $(seq 1 22); do key 19 0; done; find "[0-9]*. תחנו[^ ]*" >/dev/null; [ -n "$SEE" ] && see "$SEE-$n"
  for i in $(seq 1 13); do texts; key 15 1; done | sed 's/^[ *]*//' | awk '/^תחנו/{p=1} p && !x[$0]++' | awk '/^עלינו לשבח|^מזמורי תהלים|^למנצח$/{exit} 1' | cut -c1-48 | head -16 | sed 's/^/      /'; done; }
# the screen under the bar of the phone, kept as $1; then compared with it
keepshot() { shot "$1"; }
same() { shot "$2"; python3 -c "
import sys
from PIL import Image,ImageChops
a,b=[Image.open(x).convert('L').crop((0,20,240,320)) for x in sys.argv[1:3]]
d=ImageChops.difference(a,b).point(lambda v:255 if v>60 else 0); n=sum(1 for v in d.tobytes() if v)
print('    the same place' if n<250 else '    ANOTHER PLACE, %d points differ, in %s'%(n,d.getbbox()))" "$OUT/$1.png" "$OUT/$2.png"; }
away() { $A shell input keyevent 3; sleep 2; case $1 in touch) $A shell input tap 120 100; sleep 1; $A shell input keyevent 4; sleep 1;; kill) $A shell am kill il.hegyonlibi; sleep 2; echo "    alive: $(alive)";; stop) $A shell am force-stop il.hegyonlibi; sleep 2; echo "    alive: $(alive)";; esac; launch 6; }
news4() {
  real; kbd; $A shell date -s 20270113.080000 >/dev/null
  step "two straight sides: שמע, by the font, its size and the te'amim"
  for v in "fontSize=22" "fontSize=22 teamim=none" "fontSize=28" "fontSize=34" "fontSize=26 font=david" "fontSize=24 font=ezra" "fontSize=22 justify=false"; do setp justify=true style=clean mode=light $v; item "sec:שמע" 5; key 20 1; key 20 1; see "90-justify-$(echo $v | tr ' =' '--')"; key 15 1; see "90-justify-$(echo $v | tr ' =' '--')-2"; done
  setp justify=true style=clean mode=light; key 8 4; key 11 1; key 11 1; see 91-prose; key 15 1; see 91-prose-2; $A shell date -s 20270116.080000 >/dev/null; setp justify=true style=clean mode=light; key 8 4; key 11 1; key 11 1; key 11 1; key 15 1; see 92-bold
  $A shell date -s 20270113.080000 >/dev/null; item page:look 4; see 93-look
  step "the words of the automatic scrolling: one line, and none if so chosen"; setp style=clean mode=light; key 8 4; key 7 0; see 94-auto; key 19 0; see 94-faster; key 7 1; setp scrollNote=false style=clean mode=light; key 8 4; key 7 0; see 94-none; key 7 1; item page:settings 4; find "הודעה בגלילה אוטומטית"; value scrollNote; see 94-setting
  step "back from the home screen: the same line"
  local w; for v in "" "justify=true fontSize=30" "fullScreen=true" "hideBar=true" "fullScreen=true fullScreenClock=true" "teamim=none lineSpacing=15"; do for w in home touch kill stop; do
    setp style=clean mode=light $v; key 8 4; key 15 1; key 15 1; key 15 1; key 20 1; key 20 1; sleep 1; echo "  $v, $w:"; keepshot a; $A logcat -c; away $w; same a b; [ "$v$w" = home -o "$v$w" = stop ] && see "95-back-$w"
    $A logcat -d | tr -d '\r' | grep -o "\[hegyon\] \(back to\|opens again\|top bar\).*" | sed 's/^/    /' | head -4; done; done
  echo "  after a change of the letters with the key, and in the middle of the automatic scrolling:"; setp style=clean mode=light; key 8 4; key 15 1; key 15 1; key 18 1; key 18 1; sleep 3; keepshot a; away touch; same a b; key 7 4; key 3 2; launch 5; keepshot a; sleep 3; same a b; key 7 1
  echo "  not on the next day, and not when the prayer was left before:"; setp style=clean mode=light; key 8 4; key 15 1; key 3 2; $A shell am force-stop il.hegyonlibi; $A shell date -s 20270114.080000 >/dev/null; launch 6; texts | head -2; $A shell date -s 20270113.080000 >/dev/null; setp; key 8 4; key 15 1; key 4 2; key 3 2; $A shell am force-stop il.hegyonlibi; launch 6; texts | head -2
  step "יחיד אומר: only without a minyan"
  for n in ashkenaz sfard; do for m in true false; do setp nusach=$n withMinyan=$m; for k in "sec:שמע"; do item "$k" 5; texts >/dev/null; echo "  $n, minyan $m: $(plain "$OUT/u.xml" "נאמן") $(texts | sed -n '2,6p' | cut -c1-50 | tr '\n' '|')"; done; done; done
}
# the drafts as they were given: 1.3, and 1.4 of before (then this one again)
drafts() { local f; $A root >/dev/null 2>&1; sleep 3; $A wait-for-device; for f in old.apk before/draft.apk "$APK"; do [ -f $f ] || continue
  step "תחנון in מנחה, in $f"; $A uninstall il.hegyonlibi >/dev/null; $A install $f | tail -1; ver; $A shell am start -n il.hegyonlibi/.MainActivity >/dev/null; sleep 9
  SEE=80-$(basename $f .apk) tachanun "20270113 ashkenaz" "20270113 sfard" "20270113 edot_mizrach" "20270113 teiman_baladi" "20261225 ashkenaz" "20270308 ashkenaz" "20261220 ashkenaz"; done; }
news3() {
  real; kbd; local now
  step "the rows of the home page"; setp homeOrder=page:zmanim,page:tehillim,shacharit homeHidden=x:asher_yatzar,page:calendar; texts; item page:rows 3; texts | head -24; see 63-rows; find "לוח שנה"; tapby "הצגה"; value homeHidden; find "זמני היום"; tapby "שינוי המקום"; find "אחרי: תהילים"; value homeOrder; see 63-rows-2
  now=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r')
  step "קבלת שבת: a row on Friday, before and after sunset, and not on the next day; hidden; its page; ערבית and מנחה"
  for d in 20261224.100000 20261225.080000 20261225.120000 20261225.160000 20261226.080000; do $A shell date -s $d >/dev/null; setp nusach=ashkenaz; echo "  $d:"; texts | sed -n '3,12p' | grep -v "זמן\|ב-[0-9]" | tr '\n' '|'; echo; done
  $A shell date -s 20261225.120000 >/dev/null; setp nusach=ashkenaz homeHidden=x:kabbalat_shabbat; echo "  hidden: $(texts | grep -c 'קבלת שבת')"; setp nusach=ashkenaz; see 76-friday; key 9 4; key 12 2; texts | tail -8; key 4 1; key 4 2; tapby "קבלת שבת"; texts | head -3; see 76-kabbalat; key 12 2; texts | head -16; see 76-sections; key 4 1
  $A shell date -s 20261224.100000 >/dev/null; setp nusach=ashkenaz; item page:rows 3; texts | head -12; find "קבלת שבת"; tapby "הסתרה"; value homeHidden
  $A shell date -s 20261225.160000 >/dev/null; setp nusach=ashkenaz; key 10 4; echo "  ערבית:"; texts | head -4
  echo "  קינות:"; item x:kinot_tisha_beav 4; key 12 2; texts | head -8; key 4 1; $A shell date -s 20270811.190000 >/dev/null; setp nusach=ashkenaz; key 10 4; key 12 2; for i in 1 2 3; do texts | grep "קינה"; key 20 1; key 20 1; key 20 1; key 20 1; done | awk '!x[$0]++'; key 4 1
  step "the chapters under the titles of קבלת שבת, in the page and in the list; the eve of ראש חודש; ויתן לך at the end"
  $A shell date -s 20261225.120000 >/dev/null; setp nusach=ashkenaz; item x:kabbalat_shabbat 4; key 12 2; tapby "4. ה' מלך תגל הארץ"; texts | head -5; see 77-chapter; key 12 2; for i in 1 2 3 4 5 6 7 8 9; do key 20 0; done; sleep 1; texts | tail -14; see 77-chapters; key 4 1
  setp nusach=ashkenaz fontSize=30; item x:kabbalat_shabbat 4; key 12 2; tapby "5. מזמור שירו לה' שיר חדש"; see 77-large
  $A shell date -s 20270308.130000 >/dev/null; for n in ashkenaz sfard edot_mizrach; do setp nusach=$n; texts | grep "אין תחנון" | head -1; key 9 5; key 12 3; for i in 1 2 3 4; do texts; for j in 1 2 3 4 5 6; do key 20 0; done; sleep 1; done > "$OUT/w.txt"; awk '!x[$0]++' "$OUT/w.txt" | tail -9; key 4 1; done
  $A shell date -s 20261226.190000 >/dev/null; for n in ashkenaz sfard; do setp nusach=$n; key 10 4; key 12 2; for i in $(seq 1 34); do key 20 0; done; sleep 1; echo "  $n:"; texts | tail -8; [ $n = ashkenaz ] && see 78-motzash; key 23 4; texts | head -5; done
  step "בורא מאורי האש in הבדלה of ערבית, and ולכפרת פשע in מוסף"
  $A shell date -s 20261226.190000 >/dev/null; for n in ashkenaz sfard edot_mizrach; do setp nusach=$n; key 10 4; key 10 2; key 13 2; [ $n = edot_mizrach ] || key 13 2
    for i in 1 2 3 4 5 6; do texts; key 15 1; done | awk '!x[$0]++' > "$OUT/w.txt"; echo "  $n:"; head -3 "$OUT/w.txt"; grep -n "האש\|לאור הנר" "$OUT/w.txt"; done
  $A shell date -s 20270208.080000 >/dev/null; for n in ashkenaz sfard edot_mizrach; do setp nusach=$n; key 8 5; key 12 2; echo "  $n:"; find "[0-9]*. .*מוסף.*"; for i in $(seq 1 34); do texts >/dev/null; f=$(plain "$OUT/u.xml" "ולכפרת פשע"); [ -n "$f" ] && break; key 15 0; done; echo "  page $i: $f"; see 79-musaf-$n; done
  step "תחנון in מנחה: a plain weekday, Friday, the eve of ראש חודש and a fast day, in the four rites; without a minyan"; SEE=80
  tachanun "20270113 ashkenaz" "20270113 sfard" "20270113 edot_mizrach" "20270113 teiman_baladi" "20270113 ashkenaz withMinyan=false"; SEE=""
  tachanun "20261225 ashkenaz" "20261225 sfard" "20261225 edot_mizrach" "20261225 teiman_baladi" "20270308 ashkenaz" "20270308 sfard" "20270308 edot_mizrach" "20270308 teiman_baladi"
  tachanun "20261220 ashkenaz" "20261220 sfard" "20261220 edot_mizrach" "20261220 teiman_baladi"
  step "what belongs to today is first in its page"
  for d in 20271228.160000 20270322.170000 20270811.180000 20261226.150000 20261220.100000 20261229.100000; do $A shell date -s $d >/dev/null; setp nusach=ashkenaz; item page:more 3; echo "  $d:"; texts | head -6; done
  $A shell date -s 20271228.160000 >/dev/null; setp nusach=ashkenaz; item page:more 3; see 64-today; key 23 4; texts | head -3; item page:look 3; find "גופן התפילה"; sleep 1; see 65-fonts; for i in 1 2 3 4 5 6 7 8; do key 20 0; done; sleep 1; see 65-fonts-2; key 4 1
  step "reminders: the words of the Omer; no sound on Friday night; תהילים, not on שבת; what they open"; $A logcat -c
  for d in 20270429 20270430; do $A shell date -s $d.180000 >/dev/null; setp omerReminder=true omerAt=1262; $A shell date -s $d.180205 >/dev/null; remind; $A shell dumpsys notification | tr -d '\r' | grep -A12 "pkg=il.hegyonlibi" | grep -o "defaults=[^ ]*\|pri=[^ ]*" | head -2 | tr '\n' ' '; echo; done
  $A shell service call statusbar 1 >/dev/null; sleep 3; see 66-omer; texts | tail -6; tapby "ספירת העומר: הלילה ט"; echo "  it opened:"; texts | head -3; key 4 1
  for d in 20261223 20261226; do echo "  $d:"; $A shell date -s $d.070000 >/dev/null; setp tehillimAt=540 tehillimMode=count:5 tehillimFrom=20800; $A shell date -s $d.070005 >/dev/null; remind; done
  $A shell date -s 20261223.142500 >/dev/null; setp reminders=SUNSET:10; $A shell date -s 20261223.143630 >/dev/null; $A logcat -d | tr -d '\r' | grep "reminder z" | tail -1; $A shell am broadcast -a android.intent.action.TIME_SET -n il.hegyonlibi/.ReminderReceiver >/dev/null 2>&1; sleep 2; echo "  next: $(alarm)"; remind
  $A shell service call statusbar 1 >/dev/null; sleep 3; texts | grep -A1 שקיעה; tapby "שקיעה"; sleep 3; echo "  it opened:"; texts | head -3
  $A shell date -s "$now" >/dev/null
}
news2() {
  real; kbd
  step "תהילים: five chapters a day, from chapter 113"; setp; item page:settings 3; find "חלוקת התהילים היומי"; texts; see 67-tehillim; tapby "מספר פרקים ביום"; $A shell input text 5; sleep 1; tapby "המשך"; $A shell input keyevent 67 67; $A shell input text 113; sleep 1; see 67-tehillim-2; tapby "אישור"; value tehillimMode; value tehillimFrom; texts | grep -A1 "חלוקת"; item page:tehillim 3; texts | head -5; item teh:today 4; texts | head -4
  setp tehillimMode=books tehillimFrom=20800; item page:tehillim 3; texts | head -4
  step "a chapter by its number: after it is typed the focus is on פתיחה, by ▼ and by the middle key"; $A shell setprop log.tag.hegyon.keys DEBUG
  for k in 20 23; do setp; item page:tehillim 3; find "פרק מסוים"; $A shell input text 113; sleep 2; key $k 2; texts | grep "\* "; done; see 72-chapter; key 23 4; echo "  it opened:"; texts | head -3; setp; item page:tehillim 3; find "פרק מסוים"; key 20 1; echo "  ▼ with nothing typed:"; texts | grep "\* "; $A shell setprop log.tag.hegyon.keys INFO
  step "the chosen row: gray, with no ✓; the focus on it and on another"
  for v in "style=clean mode=light" "style=night mode=light" "style=classic mode=dark" "style=dyo mode=light" "style=pehham mode=dark" "style=clean mode=light night=on nightFilter=strong nightLight=6"; do setp $v; key 19; item page:zmanim 3; key 23 2; n="73-chosen-$(echo $v | tr -dc 'a-z0-9')"; see "$n"; key 20 1; key 20 1; see "$n-2"; done; texts | grep -c "✓"; item page:theme 3; see 73-theme
  setp; item page:zmanim 3; key 23 2; find "באילו ימים: כל יום"; find "יום שלישי, נבחר"; sleep 1; see 73-days; key 4 1
  step "after the end of a prayer: an empty line"; for f in 22 27; do setp nusach=sfard fontSize=$f; item x:asher_yatzar 3; key 15 1; key 15 1; item x:meein_shalosh 4; $A logcat -c; for i in $(seq 1 14); do key 15 1; done; $A logcat -d | tr -d '\r' | grep "\[hegyon\] the end" | head -2 | sed 's/^.*\[hegyon\]/   /'; see "74-end-$f"; done
  step "0.5 between the lines, of an older version, is 0.7 now"; setp lineSpacing=5; item page:look 3; texts | grep -A2 "ריווח"; key 4 1; key 10 4; key 11 1; key 11 1; see 75-spacing
  step "the settings, and the words of the new rows"; $A shell setprop log.tag.hegyon.audit DEBUG
  for st in clean classic yam; do $A logcat -c; setp style=$st mode=light fullScreen=true quiet=vibrate tehillimAt=540 omerReminder=true alert=true night=on tehillimMode=count:5; for pg in settings rows more zmanim look about; do item page:$pg 2; done; $A logcat -d | tr -d '\r' | grep "\[hegyon\] cut" | sed 's/^.*\[hegyon\]/   /' | sort | uniq -c | head -20; done; $A shell setprop log.tag.hegyon.audit INFO
  item page:settings 3; for i in $(seq 1 24); do $A shell input keyevent 20; done; sleep 1; see 68-settings; for i in $(seq 1 6); do $A shell input keyevent 20; done; sleep 1; see 68-settings-2; for i in $(seq 1 14); do $A shell input keyevent 20; done; sleep 1; see 68-settings-3; item page:zmanim 3; find "אין כזה" >/dev/null; see 69-zmanim
  step "ערבית on a plain night and on מוצאי שבת; mincha with no אבינו מלכנו: the sections"; now=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r')
  for d in 20261228.190000 20261226.190000; do $A shell date -s $d >/dev/null; setp nusach=ashkenaz; key 10 4; key 12 2; for i in 1 2 3 4; do texts; key 20 1; key 20 1; key 20 1; key 20 1; key 20 1; done | awk '!x[$0]++' | grep "ואתה קדוש\|נעם\|עלינו" ; echo "  -- $d"; done
  $A shell date -s 20261229.130000 >/dev/null; setp nusach=ashkenaz teamim=none; key 9 4; key 10 2; key 9 1; key 9 1; key 9 1; for i in 1 2 3 4 5; do texts | grep "אפיים\|שומר ישראל\|תתקבל"; key 9 1; done | awk '!x[$0]++' | cut -c1-60; $A shell date -s "$now" >/dev/null
  usual
}
# ---- a section of שבת asked for on a weekday ----
ask() { $A logcat -c; $A shell "am start -a il.ozerishi.action.OPEN_ITEM -n il.hegyonlibi/.MainActivity --es source ozer --es id '$1'" >/dev/null 2>&1; sleep 1.5; [ -n "${2:-}" ] && see "$2"; sleep 5
  echo "  $1: $($A logcat -d | tr -d '\r' | grep -o "found=.*\|\[hegyon\] [a-z:_]* begins.*" | tr '\n' ' ')"; texts | head -4 | cut -c1-90; }
request() {
  real; step "a section of שבת on a weekday: opened there and said to be of שבת; today's come first; what the rite lacks is not found"; $A shell date -s 20261231.100000 >/dev/null
  local n; for n in ashkenaz hagra sfard edot_mizrach teiman_baladi; do echo " $n"; setp nusach=$n style=clean mode=light teamim=none; ask "section=נשמת כל חי" "95-nishmat-$n"; ask "section=לכה דודי" "95-lecha-$n"; done
  setp nusach=ashkenaz style=clean mode=light; ask "section=עלינו לשבח"; ask "prayer=shacharit&section=נשמת כל חי"; ask "prayer=mincha&section=נשמת כל חי"; ask "prayer=maariv"
  echo "  the row of עלינו on the home page:"; item "sec:עלינו לשבח" 5; texts | head -3; key 4 2; crashes; usual
}
# ---- the notes on 1.5 ----
# reads whole prayers, page by page, and looks at every line (app/src/androidTest): $1 the rite
walkone() { real; for v in release debug; do setp nusach=hagra fontSize=22 justify=true style=clean mode=light; ask "prayer=shacharit&section=עלינו" 93-$v; key 15 1; see 93-$v-2; key 15 1; see 93-$v-3; [ $v = release ] && adb install -r app/build/outputs/apk/debug/app-debug.apk | tail -1; done; adb install -r app/build/outputs/apk/debug/app-debug.apk | tail -1; adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | tail -1; $A shell date -s 20261223.090000 >/dev/null
  for v in user noto; do timeout 900 adb shell am instrument -w -e rites hagra,edot_mizrach -e mode fast -e only $v il.hegyonlibi.test/il.hegyonlibi.Walk 2>&1 | tr -d '\r' | grep -v "^INSTRUMENTATION_STATUS\|^$"; done; crashes; }
walk() {
  real; step "every line of the prayers of $1"; adb install -r app/build/outputs/apk/debug/app-debug.apk | tail -1; adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | tail -1
  go() { timeout 1500 adb shell am instrument -w "$@" il.hegyonlibi.test/il.hegyonlibi.Walk 2>&1 | tr -d '\r' | grep -v "^INSTRUMENTATION_STATUS\|^$"; }
  $A shell date -s 20261223.090000 >/dev/null; go -e rites $1 -e mode fast
  echo "-- with real keys, short and long"; go -e rites $1 -e mode keys -e ids mincha
  echo "-- a fast day, שבת and other pages"; $A shell date -s 20261220.090000 >/dev/null; go -e rites $1 -e mode fast -e only user -e ids shacharit,mincha
  $A shell date -s 20270116.090000 >/dev/null; go -e rites $1 -e mode fast -e only 26 -e ids shacharit,mincha,maariv,x:birkat_hamazon,x:kriat_shema_al_hamita,x:tikkun_chatzot,teh:ch:119
  crashes; usual; }
pages() { real; $A shell wm size 480x800 >/dev/null; $A shell wm density 120 >/dev/null; sleep 6; TAIL=12
  reads 20261223.130000 9 "וכסא כבודו|רחום וחנון חטאתי" "ומושב יקרו"; reads 20261223.200000 10 "וכסא כבודו" "ומושב יקרו"; reads 20270116.140000 9 "וכסא כבודו|ושבחיך" "ומושב יקרו"; }
notes() {
  real; kbd; local n v; $A shell date -s 20261223.090000 >/dev/null
  step "the menus of the rites, with the keys"; setp nusach=sfard style=clean mode=light; item page:settings 3; find "נוסח"; texts; see 97-rites; key 19 1; key 23 2; texts; see 97-ashkenaz; key 20 1; key 23 3; value nusach; texts | grep -A1 "נוסח$"
  find "נוסח"; tapby "נוסח תימן"; texts; see 97-teiman; key 20 1; see 97-teiman-down; tapby "שאמי"; texts | head -4; key 4 1; value nusach
  for n in ashkenaz hagra sfard edot_mizrach teiman_baladi; do setp nusach=$n style=clean mode=light; item page:settings 3; echo "  kept: $n"; for v in 1 2 3 4 5 6; do key 20 0; done; sleep 1; texts | grep -A1 "נוסח$"; done
  step "the space between the lines: in the sample and in a prayer"; for v in 7 10 14 20; do setp nusach=hagra fontSize=26 justify=true lineSpacing=$v style=clean mode=light; item page:look 3; key 20 1; key 20 1; sleep 1; see 91-sample-$v; item sec:מודים 4; key 9 4; key 11 1; key 11 1; key 15 1; see 91-prayer-$v; done
  setp nusach=hagra fontSize=26 lineSpacing=10 style=clean mode=light; item page:look 3; see 92-look; tapby "ריווח שורות: הגדלה"; see 92-look-plus; tapby "ריווח שורות: הגדלה"; tapby "ריווח שורות: הגדלה"; see 92-look-plus-3; value lineSpacing
  step "the places of the user's pictures"; setp nusach=hagra fontSize=22 justify=true style=clean mode=light; for v in "ברכות השחר" "שמע ישראל" "פסוקי דזמרה" "י\"ג עיקרים" "שיר של יום" "עלינו"; do ask "prayer=shacharit&section=$v" "93-$(echo "$v" | md5sum | cut -c1-4)"; key 15 1; see "93-$(echo "$v" | md5sum | cut -c1-4)-2"; done
  setp nusach=hagra fontSize=22 justify=true style=clean mode=light; ask "prayer=mincha&section=מודים דרבנן" 94-modim
  step "the end of י\"ג עיקרים and of a prayer"; setp nusach=hagra fontSize=22 justify=true style=clean mode=light; $A logcat -c; key 8 4; key 10 2; for n in $(seq 1 12); do key 15 1; done; see 95-end; $A logcat -d | tr -d '\r' | grep "\[hegyon\] the end\|seen .* of" | tail -3
  for v in 20 24 29; do setp nusach=ashkenaz fontSize=$v justify=true style=clean mode=light; key 10 4; key 10 2; for n in $(seq 1 30); do key 20 0; done; sleep 2; see 95-end-$v; done
  usual; }
# ---- נוסח הגר"א ----
# reads a whole prayer on the screen: "date key" and the words that have to be there and that may not
reads() { local i a="" b; $A shell date -s $1 >/dev/null; setp nusach=${RITE:-hagra} style=clean mode=light fontSize=12 teamim=none divineName=source; $A logcat -c; key $2 5; rm -rf "$OUT/w"; mkdir -p "$OUT/w"
  for i in $(seq 100 190); do $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; $A shell cat /data/local/tmp/u.xml | tr -d '\r' > "$OUT/w/$i.xml"; b=$( (cat "$OUT/w/$i.xml"; $A logcat -d | tr -d '\r' | grep "\[hegyon\] .*seen " | tail -1 | sed 's/.*seen/seen/;s/,.*//') | md5sum); [ "$a" = "$b" ] && { rm "$OUT/w/$i.xml"; break; }; a=$b; $A shell input keyevent 15; sleep 0.4; done
  $A logcat -d | tr -d '\r' | grep "\[hegyon\]" | tail -${TAIL:-2} | sed 's/^.*\[hegyon\]/      /'
  echo "  ${RITE:-hagra} $1, key $2: $($A logcat -d | tr -d '\r' | grep "\[hegyon\] opened" | tail -1 | sed 's/^.*\[hegyon\] //')"; python3 -W ignore tools/device/words.py "$OUT/w" "$3" "$4"; }
hagra() {
  real
  step "נוסח הגר\"א: chosen in the settings, after אשכנז"; $A shell date -s 20261223.090000 >/dev/null
  setp nusach=ashkenaz style=clean mode=light; item page:settings 3; find "נוסח"; texts; see 96-choose; tapby "אשכנז"; texts; see 96-choose-2; tapby "נוסח הגר.א"; value nusach; texts | grep -A1 "נוסח" | head -3; see 96-chosen
  step "its prayers on the user's screen"; local k d
  for k in 8 9 10; do setp nusach=hagra style=clean mode=light; key $k 5; texts | head -4; see "97-hagra-$k"; done
  setp nusach=hagra style=clean mode=light; key 8 5; key 12 3; for k in 1 2 3 4 5 6 7 8 9; do texts | grep "[0-9][.] "; for d in 1 2 3 4 5; do key 20 0; done; sleep 1; done | sed 's/^[ *]*//' | awk '!x[$0]++' | tr '\n' '|'; echo; see 97-sections; key 4 1
  for d in "על מצות תפלין" "שחרית"; do item "sec:$d" 4; texts | head -5; done; item page:look 3; see 97-look
  step "no קבלת שבת: on the home page, among its rows, and by its name"
  $A shell date -s 20261225.160000 >/dev/null; for k in ashkenaz hagra; do setp nusach=$k; echo "  $k, home: $(texts | grep -c 'קבלת שבת')"; [ $k = hagra ] && see 98-friday; item page:rows 3; for d in 1 2 3; do texts; key 20 0; key 20 0; key 20 1; done > "$OUT/w.txt"; echo "  rows: $(grep -c 'קבלת שבת' "$OUT/w.txt")"; item page:more 3; echo "  today: $(texts | grep -c 'קבלת שבת')"; item x:kabbalat_shabbat 3; texts | head -3; done
  step "ספירת העומר and the other prayers"; $A shell date -s 20270504.210000 >/dev/null; setp nusach=hagra; item omer 4; texts; see 98-omer; for k in x:birkat_hamazon x:kiddush_levana x:tefilat_haderech; do item $k 4; texts | head -4; done
  step "whole prayers, page by page"; $A shell wm size 480x800 >/dev/null; $A shell wm density 120 >/dev/null; sleep 6
  local all="וכסא כבודו|וכל החיים" none="ומושב יקרו|אל תירא מפחד|ויתהלל שמה|גרסת הגר" am="אומר לבדו עד|ושבחיך|קהל כן יהי רצון"
  reads 20261223.090000 8 "$all|$am|להתעטף בציצית|רק אם סח ביניהן|והפשיט את העלה|המקדש שמו|יאבדו וכל אויביך|היום יום|משיב הרוח ומוריד הגשם|רחום וחנון חטאתי" "$none|לשם יחוד|יגדל אלהים|אביי הוה|דליתני|תאבד|ויאמר דוד אל גד|שומר ישראל שמר|קוה אל יהוה חזק|והקהל שומע ועונה|מוריד הטל"
  see 99-end; reads 20261223.130000 9 "$all|אומר לבדו עד|ושבחיך|יאבדו וכל אויביך|רחום וחנון חטאתי" "$none|תאבד|ויאמר דוד אל גד|שומר ישראל שמר"
  reads 20261223.200000 10 "$all|יאבדו וכל אויביך" "$none|תאבד|ברוך יהוה לעולם אמן ואמן|ספירת העומר"
  reads 20261228.090000 8 "$all|$am|תחנונים לשני וחמישי|אל ארך אפים ורב חסד" "$none|נוסח פולין|תבוא לפניך תפלתנו|יהוה אלהי ישראל שוב מחרון|שומר ישראל שמר"
  reads 20261220.090000 8 "$all|$am|שוב מחרון אפך|שומר ישראל שמר" "$none|ויאמר דוד אל גד"
  reads 20270208.090000 8 "$all|$am|היו תשועת|והקהל שומע ועונה|ברכי נפשי" "$none|יהיו ותשועת|היום יום|חטאתי לפניך"
  reads 20261208.090000 8 "$all|$am|דליתני|בימי מתתיהו" "$none|היום יום|והקהל שומע ועונה"
  reads 20270323.090000 8 "$all|$am|על אילת השחר|את גמולו על ראשו" "$none|היום יום|דליתני|נס ופלא"
  reads 20270812.090000 8 "$all|ולבישת הנעליים" "$none|שעשה לי כל צרכי"
  reads 20270115.200000 10 "$all|אומר לבדו והקהל שומע" "$none|לשבת ושמרו|לשלש רגלים|יגדל אלהים|ספירת העומר|לכה דודי"
  reads 20270116.090000 8 "$all|$am|מאלף אלף אלפי|היום יום שבת|כשמברכים את חודש אב" "$none|לשם יחוד|יגדל אלהים|אנעים זמירות|אין כאלהינו|לשלוש רגלים ולשמיני|אייר סיון ואב"
  reads 20270116.140000 9 "$all|אומר לבדו עד|ושבחיך" "$none|ברכי נפשי"
  reads 20270619.140000 9 "$all|ברכי נפשי|משיב הרוח ומוריד הטל" "$none"
  reads 20270109.090000 8 "$all|$am|ברכי נפשי" "$none|היום יום שבת|אנעים זמירות"
  reads 20270504.210000 10 "$all|וצונו על ספירת|שלשה עשר יום|שיבנה בית המקדש|ומוריד הטל" "$none|אנא בכח|הרחמן הוא יחזיר|הספירה של הלילה|מוריד הגשם"
  reads 20270428.090000 8 "וכל החיים|$am|והקהל שומע ועונה" "$none|לשם יחוד|לא תאבד"
  RITE=ashkenaz reads 20261223.090000 8 "ומושב יקרו|תאבד|לשם יחוד|ויאמר דוד אל גד" "רק אם סח ביניהן|והפשיט את העלה|אומר לבדו עד"
  usual
}
case "${SMOKE:-full}" in news*|hagra|request|walk*|notes|pages)
  case $SMOKE in walkone) walkone;; walk1) walk ashkenaz;; walk2) walk hagra;; walk3) walk sfard;; walk4) walk edot_mizrach;; walk5) walk teiman_baladi;; notes) notes;; pages) pages;; news1) news; drafts;; news2) news2;; news4) news4;; hagra) request; hagra;; request) request;; *) news3;; esac; crashes; $A logcat -d -v time > "$OUT/logcat.txt"; echo "== elapsed $(( $(date +%s) - T0 ))s"; exit 0;;
esac
if [ "${SMOKE:-full}" = short ]; then
  bars
  baladi
  notes3; setp; key 8 4; key 15 2; texts | head -5; key 4 2; crashes; $A logcat -d -v time > "$OUT/logcat.txt"; echo "== elapsed $(( $(date +%s) - T0 ))s"; exit 0
fi
step "the beginning of ערבית: five times as installed, then left at a later section and opened again"
RESUME=""; for i in 1 2 3 4 5; do setp nusach=sfard; key 10 4; at 1; texts | head -4; $A shell am force-stop il.hegyonlibi; done
setp; key 10 4; at 1; key 11 2; key 11 2; at 1; key 4 2; key 10 4; at 1
echo "-- the same with the setting on: where it was left"; RESUME=resume=true; setp; key 10 4; key 11 2; key 11 2; at 1; key 4 2; key 10 4; at 1; unset RESUME
step "4 goes on, 6 goes back, up to the beginning; the arrows as before"
setp; key 10 4; for k in 11 11 11 13 13 13 13 21 22; do key $k 2; echo "  key $k:"; at 1; done; texts | head -3
step "the list of sections, by number: 3; then in שחרית 12, 1 alone, 4 after the list was closed and opened"
key 12 2; texts | head -12; see 80-settings; key 10 2; at 1; key 12 2; key 11 2; at 1; key 4 2
key 8 4; key 12 2; texts | head -8; key 8 0; key 9 2; at 1; key 12 2; key 8 3; at 1; key 12 2; key 9 0; key 23 2; at 1; key 4 2
step "zmanim: 4 the next day, 6 the one before; the calendar"
key 16 3; texts | head -3; key 11 2; texts | head -3; key 13 2; key 13 2; texts | head -3; key 4 2
$A shell am start -n il.hegyonlibi/.MainActivity --es item page:calendar >/dev/null; sleep 4; texts | head -2; key 11 2; texts | head -2; key 13 2; key 13 2; texts | head -2; key 4 2
step "a heading: one size larger, bold"; setp style=clean mode=light; key 82 2; key 23 3; key 23 3; look 01-heading-new word "עמידה"
for f in frank ezra keter heebo rashi; do setp font=$f; key 82 2; key 23 3; key 23 3; look "02-heading-$f" word "עמידה"; done
step "ברכת המזון starts with its words"; setp; key 12 4; texts | head -6
step "the count of the Omer inside maariv (the 8th night, 29 April 2027), then the emulator's own date again"
NOW=$($A shell date +%Y%m%d.%H%M%S | tr -d '\r')
$A shell date -s 20270429.183000; setp; key 10 4
for i in $(seq 1 30); do key 11 1; texts > "$OUT/t.txt"; grep -q "  ספירת העומר\|\* ספירת העומר" "$OUT/t.txt" && break; done; echo "  section $i"
for i in $(seq 1 12); do texts > "$OUT/t.txt"; grep -q "היום שמונה" "$OUT/t.txt" && break; key 15 1; done; echo "  page $i"; cat "$OUT/t.txt"
$A shell date -s "$NOW"
step "a widget on the home screen, in each color"
home() { $A shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep "${1:-3}"; }
home; tapby OK; tapby Apps; tapby OK; tapby Widgets
B=""; for i in 1 2 3 4 5 6 7 8; do $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1
  B=$($A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep 'text="תפילה עכשיו"' | grep -o 'bounds="[^"]*"' | head -1 | tr -dc '0-9,[]' | tr '[],' '   ')
  [ -n "$B" ] && break; $A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"' | tr '\n' ' '; echo; $A shell input swipe 280 250 30 250 300; sleep 2; done
echo "  found at: $B"
if [ -n "$B" ]; then set -- $B; X=$(( ($1+$3)/2 )); Y=$(( $2-60 ))
  # a long press, then a drag to the middle of the screen
  { echo "type= raw events"; echo "count= 1"; echo "speed= 1.0"; echo "start data >>"
    p() { echo "DispatchPointer(0,0,$1,$2,$3,1.0,1.0,0,1.0,1.0,0,0)"; echo "UserWait($4)"; }
    p 0 $X $Y 1800; p 2 $((X+4)) $((Y+4)) 400; p 2 160 220 400; p 2 160 230 900; p 2 160 232 900; p 1 160 232 300; } > "$OUT/drag.txt"
  $A push "$OUT/drag.txt" /data/local/tmp/drag.txt >/dev/null 2>&1; $A shell monkey -f /data/local/tmp/drag.txt 1 2>&1 | tail -2; sleep 4
  home; look 70-widget-first widget ""; screen
  # if it is not there: a long press alone, which drops it where it is
  if ! grep -q "il.hegyonlibi:id/widget_root" "$OUT/u.xml"; then tapby Apps; tapby Widgets; $A shell input swipe $X $Y $((X+6)) $((Y-6)) 2500; sleep 4; screen; home; look 70-widget-second widget ""; screen; fi
fi
$A logcat -d -v time | grep -i "AppWidgetHostView\|Error inflating\|RemoteViews" | head -10
for w in dark clear light theme; do setp widgetLook=$w style=yam mode=light; key 82 1; key 4 2; home 4; echo "  $w:"; look "70-widget-$w" widget ""; done
echo "  changed in the settings, with the widget there:"; setp widgetLook=dark; key 82 2; key 23 3; find "גוון הווידג'טים"; tapby "בהיר"; sleep 2; home 4; look 71-widget-changed widget ""
$A shell am force-stop il.hegyonlibi; $A shell rm -f $PREFS
step launch; T0=$(date +%s)
$A shell am start -n il.hegyonlibi/.MainActivity
sleep 12; echo "alive: $(alive)"; mem; shot 1-home; screen
$A logcat -d -v time | grep -E "Displayed il.hegyonlibi" | tail -3
step "home keys ▼▼▼▲"; key 20; key 20; key 20; key 19; shot 2-keys; screen
step "key 3: maariv"; key 10 4; shot 3-maariv; screen
step "reader: ▼ ▼ 8 4 4 6"; key 20; key 20; key 15; key 11; key 11; key 13 2; shot 4-scroll; screen
step "reader: # # (bigger), 5 (sections list)"; key 18; key 18 2; key 12 2; shot 5-sections; screen
step "back (closes the list), back (leaves the prayer)"; key 4 2; key 4 2; shot 6-home; screen
step "assistant: section=עלינו לשבח"
$A shell am start -a il.ozerishi.action.OPEN_ITEM --es id "'section=עלינו לשבח'" --es source test -n il.hegyonlibi/.MainActivity
sleep 8; echo "alive: $(alive)"; shot 7-aleinu; screen
key 4 3; echo "after back: $(alive)"
$A shell am start -n il.hegyonlibi/.MainActivity; sleep 4
step "key 4: tehillim, OK: daily"; key 11 2; screen; key 23 4; shot 8-tehillim; screen; key 4 2; key 4 2
step "key 9: zmanim"; key 16 3; shot 9-zmanim; screen; key 4 2
step "menu: settings"; key 82 2; screen; key 23 3; shot 10-settings; screen
step "settings: the page of the look (first row), and the menu key on its first row"; key 23 3; shot 11-look; screen; key 82 2; screen; key 4 2; key 4 2; key 4 2
step "key 1: shacharit"; key 8 4; shot 12-shacharit; screen; key 4 2
step "key 0: the prayer of now"; key 7 4; shot 13-now; screen; key 4 2
# the last lines the app wrote about the automatic scrolling and the alert
said() { $A logcat -d -v time | tr -d '\r' | grep -E "\[hegyon\] (auto|alert)" | tail -"${1:-4}" | sed 's/^/  /'; }
step "auto scroll: 0 in shacharit, the menu over it, back, then home and return"
key 8 4; key 7 4; shot 15-auto; key 82 3; said 1; shot 16-auto-menu; key 4 3; said 1; shot 17-auto-goes-on
key 3 4; said 1; $A shell am start -n il.hegyonlibi/.MainActivity; sleep 3; shot 18-auto-after-home; key 4 2
step "te'amim and passages: the sections of shacharit up to פסוקי דזמרה, then תיקון חצות"
key 8 3; for i in $(seq 1 14); do key 11; done; shot 19-psukei; screen; key 15 2; shot 20-hodu; key 15 2; shot 21-psalms; key 4 2
$A shell am start -a il.ozerishi.action.OPEN_ITEM --es id "'section=תיקון חצות'" --es source test -n il.hegyonlibi/.MainActivity
sleep 5; key 11 2; key 15 2; shot 22-tikkun; screen; key 4 3
step "שמירת ערנות: on, after one minute, with te'amim in every verse; auto scroll at speed 1 runs all the while"
$A shell am force-stop il.hegyonlibi
$A root >/dev/null 2>&1; sleep 4; $A wait-for-device
$A shell cat $PREFS | tr -d '\r' | sed -e '/"alert\|"teamim"\|"scrollSpeed"\|"nusach"/d' -e 's#</map>#<boolean name="alert" value="true" /><int name="alertMinutes" value="1" /><int name="alertSeconds" value="4" /><string name="teamim">all</string><string name="nusach">ashkenaz</string><int name="scrollSpeed" value="1" /></map>#' > "$OUT/settings.xml"
grep -c alertMinutes "$OUT/settings.xml"
$A push "$OUT/settings.xml" $PREFS >/dev/null 2>&1; $A shell chmod 666 $PREFS
$A shell am start -n il.hegyonlibi/.MainActivity; sleep 6
key 8 4; for i in $(seq 1 12); do key 11; done; shot 23-psukei-all; key 15 2; shot 24-psukei-all-2; key 15 2; shot 25-psukei-all-3
key 7 1; echo "  auto on, no key for 75 s"; sleep 75; said 6; shot 26-alert; key 7 2; key 4 2
step "fixes list 2"
$A shell dumpsys window | tr -d '\r' | grep -m1 -o "mCurConfiguration=.*"; date; $A shell date
echo '[{"id":"a1","title":"AAA","text":"one"},{"id":"b2","title":"BBB","text":"two"},{"id":"c3","title":"CCC","text":"three"}]' > "$OUT/mine.json"
$A push "$OUT/mine.json" /data/data/il.hegyonlibi/files/mine.json >/dev/null 2>&1; $A shell chmod 666 /data/data/il.hegyonlibi/files/mine.json
setp omerReminder=true style=night
echo "-- 8: the card"; shot 30-home; texts | head -6
echo "-- 3: tehillim"; key 11 2; texts
echo "-- 2, 9: a chapter, the open button with and without the focus"; key 20; key 20; key 20; key 23 2; $A shell input text 113; sleep 1; look 31-chapter button "פתיחה"
key 20; key 20; key 21; look 32-chapter-focus button "פתיחה"; key 23 4; texts | head -4
echo "-- 14: the menu key in a prayer"; key 82 2; texts | head -8; key 4 2; key 4 2; key 4 2
echo "-- 17, 18: times of the day, left = next, right = the day before"; key 16 3; look 33-zmanim arrows ""; texts | head -30; key 21 2; texts | head -5; key 22 2; key 22 2; texts | head -5; key 4 2
echo "-- 4, 6: more prayers, then those of the user, to read"; find "עוד תפילות וברכות"; texts | head -5; tapby "התפילות שלי"; texts; tapby BBB; texts | head -3; key 4 2; key 4 2; key 4 2
echo "-- 14 again: a phone set to the sections only"; setp prayerMenu=sections; key 10 4; key 82 2; texts | head -5; key 4 1; key 4 2
echo "-- 7: the settings: manage them, and put CCC first"; setp omerReminder=true; key 82 2; key 23 3; find "ניהול התפילות שלי"; texts; tapby "3. CCC"; texts; tapby "שינוי המקום ברשימה"; texts; tapby "ראשונה ברשימה"; texts | head -6; key 4 2
echo "-- 10, 11: the hour of the Omer reminder"; setp omerReminder=true; key 82 2; key 23 3; find "מתי"; texts; tapby "הזנת שעה חופשית"; look 34-hour button "אישור"; key 4 2; key 4 2
step "fixes round 3"
barlog() { $A logcat -d -v time | tr -d '\r' | grep "\[hegyon\] top bar" | tail -"$1" | sed 's/^/  /'; }
echo "-- the captions at the bottom: home, zmanim, a prayer, the settings; then a phone with the menu key on the right"
setp; soft; key 16 3; soft; key 4 2; key 10 4; soft; key 4 2; key 82 2; key 23 3; soft
setp menuKeyLeft=false; soft; key 10 4; soft
echo "-- the menu key on a row of the settings opens it: the look page, with the sample"
setp; key 82 2; key 23 3; key 82 3; texts; look 60-look colors ""
echo "-- another size and color: the sample changes"
setp fontSize=30 colorInstr=red colorSpecial=green style=clean; key 82 2; key 23 3; key 82 3; texts | head -8; look 61-look colors ""
echo "-- the top bar: down hides it, up brings it back; then with the setting off"
setp; key 9 4; barlog 1; key 15 2; barlog 1; look 62-bar colors ""; key 9 2; barlog 2; key 20 2; barlog 1; key 82 2; key 4 2; key 4 2
setp hideBar=false; key 9 4; key 15 2; key 15 2; echo "  lines in the log, as before:"; barlog 1
echo "-- the names of the sick: typed in the settings (latin letters, that is what the emulator can type)"
SICK=/data/data/il.hegyonlibi/shared_prefs/sick.xml
setp; key 82 2; key 23 3; find "שמות חולים"; $A shell input text AAAA; sleep 1; tapby "שמירה"; tapby "אישור"; texts | grep -A3 "חולים"; $A shell cat $SICK | tr -d '\r'; echo
echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"names\">ראובן בן לאה&#10;שמעון בן לאה</string></map>" > "$OUT/sick.xml"
# goes by sections to the עמידה of mincha, then down page by page until the words are seen
seek() { local i; for i in $(seq 1 12); do texts > "$OUT/t.txt"; grep -q "מגן אברהם\|אדני שפתי\|עמידה" "$OUT/t.txt" && break; key 11 1; done; echo "  section $i"
  for i in $(seq 1 30); do texts > "$OUT/t.txt"; grep -q "רפאנו" "$OUT/t.txt" && { grep -A3 "רפאנו" "$OUT/t.txt" | head -4; break; }; key 15 1; done
  key 15 1; texts | grep "$1\|חולי" || echo "  not seen: $1"; }
$A shell am force-stop il.hegyonlibi; $A push "$OUT/sick.xml" $SICK >/dev/null 2>&1; $A shell chmod 666 $SICK
setp; key 9 4; seek "ראובן"
shot 63-sick
setp sickOn=false; key 9 4; seek "ראובן"
$A shell rm -f $SICK
echo "-- justified lines, without and with te'amim, beside the usual ones"
for j in false true; do for te in none all; do setp justify=$j teamim=$te; key 8 4; for i in 1 2 3 4 5 6 7 8 9 10; do key 11 0; done; sleep 2; look "64-justify-$j-$te" edges ""; done; done
echo "  scrolling justified text:"; $A logcat -c; for i in $(seq 1 12); do key 15 0; done; sleep 2; $A logcat -d | grep -c "Skipped"; $A logcat -d | grep "Skipped" | tail -3
echo "-- fonts: some of them"
for f in david frank heebo rashi; do setp font=$f; key 8 4; shot "40-font-$f"; done
python3 -W ignore tools/device/look.py fonts "$OUT"
echo "-- every style: a dialog with its button in focus, and a prayer"
for st in clean:dark hatzot:dark yaar:light; do
  m=${st#*:}; st=${st%%:*}
  setp style=$st mode=$m
  key 11 2; key 20 0; key 20 0; key 20 1; key 23 2; key 20 0; key 20 0; key 21; look "51-$st-$m" button "פתיחה"; key 4 1; key 4 1; key 10 3; look "52-$st-$m" colors ""; done
notes2
step "launcher: the list of all apps, down to the app's icon (an old launcher crashed there)"
$A shell am start -a android.intent.action.MAIN -c android.intent.category.HOME; sleep 4
tapby OK; tapby Apps; tapby OK
for i in 1 2 3 4 5; do $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; $A shell cat /data/local/tmp/u.xml | grep -q "הגיון ליבי" && { echo "  the app is in the list, page $i"; break; }; $A shell input swipe 290 350 30 350 300; sleep 2; done
see 14-apps; screen
echo "launcher alive: $($A shell ps | grep -c launcher)"
$A logcat -d -v time | grep -E -A12 "FATAL EXCEPTION.*|Process: com.android.launcher" | grep -v hegyon | head -40
step "stacks"; stacks
echo "== elapsed $(( $(date +%s) - T0 ))s"
echo "== crashes"
$A logcat -d -v time | grep -E -A40 "FATAL EXCEPTION|AndroidRuntime|ANR in|Fatal signal|lowmemorykiller|am_proc_died|Out of memory|OutOfMemory" | head -400
echo "== app log"
$A logcat -d -v time | grep -E "CONSOLE|hegyon\]|FATAL|E/AndroidRuntime|Choreographer.*hegyon" | tail -120
echo "== elapsed $(( $(date +%s) - T0 ))s"
$A logcat -d -v time > "$OUT/logcat.txt"
exit 0
