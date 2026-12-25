#!/usr/bin/env bash
# adb for one TV: finds adb by itself, and never guesses between several devices.
#   tools/tv-adb.sh pair ADDRESS:PORT CODE      also: connect, devices
#   tools/tv-adb.sh shell getprop ro.product.model
#   TV=NAME tools/tv-adb.sh shell ...           when several devices are connected
set -u
[ $# -gt 0 ] || { sed -n '2,5s/^# \{0,1\}//p' "$0"; exit 1; }
HERE=$(pwd)
case "$1" in pair|connect|devices) NO_TV=1 ;; esac
# What the other scripts say about the device would spoil the output, a screenshot for example.
. "$(dirname "$0")/tv-common.sh" >&2
cd "$HERE" || exit 1
if [ -n "${NO_TV:-}" ]; then exec "$ADB" "$@"; else exec "$ADB" -s "$TV" "$@"; fi
