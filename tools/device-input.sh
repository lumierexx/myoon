#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Sends one input to Myōon on the test phone over ADB, only while Myōon is in the
# foreground. Before every tap, swipe, key (Back included) or text it checks the
# focused window; if it is anything else it sends nothing and exits with 3, so a
# calling script stops instead of typing into another app. A touch is also checked where it
# lands: a notification hanging over Myōon does not take the focus, but it would take the tap.
#
#   tools/device-input.sh tap X Y
#   tools/device-input.sh swipe X1 Y1 X2 Y2 [MS]
#   tools/device-input.sh motion DOWN|MOVE|UP|CANCEL X Y
#   tools/device-input.sh key KEYCODE            (HOME, ...; never BACK, see below)
#   tools/device-input.sh text STRING
#   tools/device-input.sh tapText REGEX          (first node whose text/description matches)
#   tools/device-input.sh check [X Y]            (only the check, for a point too)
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
    # While the screen is mirrored a second display is listed, without a focus of its own.
    "$ADB" shell dumpsys window | grep 'mCurrentFocus=' | grep -v 'mCurrentFocus=null' || true
}

guard() {
    local focus
    focus=$(foreground)
    if [[ -z "$focus" ]] || grep -qvF "$PKG/" <<<"$focus"; then
        echo "STOP: Myōon is not in the foreground (${focus:-no focus}); no input sent." >&2
        exit 3
    fi
}

# The topmost window that would get a touch at X Y must be Myōon's.
guard_at() {
    guard
    local top
    top=$("$ADB" shell dumpsys input 2>/dev/null | python3 -c '
import re, sys
x, y, windows = int(sys.argv[1]), int(sys.argv[2]), False
for line in sys.stdin:
    if line.strip() == "Windows:":
        windows = True
        continue
    m = re.match(r"\s+\d+: name=(.*?), id=\d+.*?inputConfig=(.*?), alpha=.*?touchableRegion=(.*?), ownerPid", line)
    if not (windows and m) or ", displayId=0," not in line:
        continue
    if re.search(r"NO_INPUT_CHANNEL|NOT_VISIBLE|NOT_TOUCHABLE|SPY", m[2]):
        continue
    if any(int(l) <= x < int(r) and int(t) <= y < int(b) for l, t, r, b in re.findall(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", m[3])):
        print(m[1])
        break
' "$1" "$2")
    if [[ "$top" != *"$PKG/"* ]]; then
        echo "STOP: at $1,$2 lies ${top:-an unknown window}, not Myōon; no input sent." >&2
        exit 3
    fi
}

cmd=${1:-}
shift || true
case "$cmd" in
    check) if [[ $# -ge 2 ]]; then guard_at "$1" "$2"; else guard; fi; echo "ok: Myōon in front" ;;
    tap) guard_at "$1" "$2"; "$ADB" shell input tap "$1" "$2" ;;
    swipe) guard_at "$1" "$2"; "$ADB" shell input swipe "$1" "$2" "$3" "$4" "${5:-300}" ;;
    motion)
        # Only a gesture's start is guarded; its later events belong to the same gesture.
        [[ "$1" == DOWN ]] && guard_at "$2" "$3"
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
        guard_at $xy
        "$ADB" shell input tap $xy
        echo "tap $xy" ;;
    *) sed -n '4,19p' "$0" >&2; exit 2 ;;
esac
