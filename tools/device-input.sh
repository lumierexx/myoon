#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Sends one input to Myōon on the test phone over ADB, only while Myōon is in the
# foreground. Before every tap, swipe, key (Back included) or text it checks the
# focused window; if it is anything else it sends nothing and exits with 3, so a
# calling script stops instead of typing into another app.
#
#   tools/device-input.sh tap X Y
#   tools/device-input.sh swipe X1 Y1 X2 Y2 [MS]
#   tools/device-input.sh motion DOWN|MOVE|UP|CANCEL X Y
#   tools/device-input.sh key KEYCODE            (HOME, ...; never BACK, see below)
#   tools/device-input.sh text STRING
#   tools/device-input.sh tapText REGEX          (first node whose text/description matches)
#   tools/device-input.sh check                  (only the foreground check)
#
# Back is never sent: on Myōon's top screen it leaves the app. To close a screen, tap
# its close button in the app. `key BACK` (or KEYCODE_BACK, 4) sends nothing and
# exits with 4, so a calling script stops there.
#
# The device is chosen with ANDROID_SERIAL; its address lives in git-ignored notes.
set -euo pipefail
PKG=${MYOON_PKG:-com.lumierexx.myoon}
ADB=${ADB:-adb}

foreground() {
    "$ADB" shell dumpsys window | grep -m1 'mCurrentFocus=' || true
}

guard() {
    local focus
    focus=$(foreground)
    if [[ "$focus" != *"$PKG/"* ]]; then
        echo "STOP: Myōon is not in the foreground (${focus:-no focus}); no input sent." >&2
        exit 3
    fi
}

cmd=${1:-}
shift || true
case "$cmd" in
    check) guard; echo "ok: Myōon in front" ;;
    tap) guard; "$ADB" shell input tap "$1" "$2" ;;
    swipe) guard; "$ADB" shell input swipe "$1" "$2" "$3" "$4" "${5:-300}" ;;
    motion)
        # Only a gesture's start is guarded; its later events belong to the same gesture.
        [[ "$1" == DOWN ]] && guard
        "$ADB" shell input motionevent "$1" "$2" "$3" ;;
    key)
        code=$(tr '[:lower:]' '[:upper:]' <<<"${1:-}")
        code=${code#KEYCODE_}
        if [[ "$code" == BACK || "$code" == 4 ]]; then
            echo "STOP: Back is never sent; tap the screen's close button instead. No input sent." >&2
            exit 4
        fi
        guard; "$ADB" shell input keyevent "$1" ;;
    text) guard; "$ADB" shell input text "$1" ;;
    tapText)
        guard
        xy=$("$ADB" exec-out uiautomator dump /dev/tty 2>/dev/null | python3 -c '
import re, sys
pat = re.compile(sys.argv[1])
for n in re.findall(r"<node [^>]*>", sys.stdin.read()):
    t = re.search(r" text=\"([^\"]*)\"", n); d = re.search(r"content-desc=\"([^\"]*)\"", n)
    if (t and pat.search(t.group(1))) or (d and pat.search(d.group(1))):
        b = list(map(int, re.findall(r"\d+", re.search(r"bounds=\"([^\"]*)\"", n).group(1))))
        print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2); break
' "$1")
        [[ -z "$xy" ]] && { echo "not found: $1" >&2; exit 1; }
        guard
        "$ADB" shell input tap $xy
        echo "tap $xy" ;;
    *) sed -n '4,17p' "$0" >&2; exit 2 ;;
esac
