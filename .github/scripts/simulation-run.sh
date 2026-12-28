#!/usr/bin/env bash
# Runs on the emulator host with the device already booted:
# installs the app and every companion APK, launches them, throws seeded random
# taps at the app, then fails on any crash or ANR it finds in logcat.
#
# Writes simulation-out/api-<level>/result.txt, plus monkey.log, logcat.txt and a
# screenshot, so the report job can show what happened without the raw logs.
set -uo pipefail

: "${API_LEVEL:?API_LEVEL is required}"
: "${MONKEY_EVENTS:=800}"
# The companion APK is part of what the simulation proves: when it is required and
# it never reaches the device, the run fails instead of quietly testing one app.
: "${REQUIRE_COMPANION:=1}"
MONKEY_SEED="${MONKEY_SEED:-1337}"
OUT_DIR="simulation-out/api-${API_LEVEL}"
APP_APK_DIR="sim-app"
COMPANION_DIR="sim-companion"
RESULT="$OUT_DIR/result.txt"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

failures=()
companion_total=0
companion_ok=0
monkey_rc=""

note() { echo "::notice::$*"; }
warn() { echo "::warning::$*"; }
bad() {
  echo "::error::$*"
  failures+=("$*")
}

# logcat prints "FATAL EXCEPTION" for every process, so the "Process: <package>"
# line that follows it is what decides whose crash this is.
crashes_for() {
  local file="$1" pkg="$2"
  [ -f "$file" ] || { printf '0'; return; }
  awk -v pkg="$pkg" '
    /FATAL EXCEPTION/ { pending = 1; next }
    pending && /Process: / { if (index($0, "Process: " pkg) > 0) count++; pending = 0 }
    END { print count + 0 }
  ' "$file"
}

# A companion is unhealthy when its own logcat shows a crash, an ANR, or the
# process dying. Each test is separate on purpose: in a shell, && and || have the
# same precedence and chain left to right, so a single combined expression would
# let an ANR through.
companion_failed() {
  local file="$1" pkg="$2"
  [ -f "$file" ] || return 1
  [ "$(crashes_for "$file" "$pkg")" -gt 0 ] && return 0
  grep -qF "ANR in ${pkg}" "$file" 2>/dev/null && return 0
  awk -v pkg="$pkg" '
    /has died/ {
      process = "Process " pkg
      start = index($0, process)
      if (start && substr($0, start + length(process)) ~ /^(:[^[:space:]]+)? \(pid [0-9]+\) has died/) {
        died = 1
        exit
      }
    }
    END { exit !died }
  ' "$file"
}

# The application id is the package the emulator knows the app by. Read it from
# the module that builds the APK, with the namespace as the fallback.
read_app_package() {
  local pkg
  pkg=$(grep -oE 'applicationId[[:space:]]*=[[:space:]]*"[^"]*"' app/build.gradle.kts 2>/dev/null \
    | head -n1 | sed -E 's/.*"(.*)"/\1/' || true)
  if [ -z "$pkg" ]; then
    pkg=$(grep -oE 'namespace[[:space:]]*=[[:space:]]*"[^"]*"' app/build.gradle.kts 2>/dev/null \
      | head -n1 | sed -E 's/.*"(.*)"/\1/' || true)
  fi
  printf '%s' "$pkg"
}

APP_PKG=$(read_app_package)
if [ -z "$APP_PKG" ]; then
  bad "could not read applicationId/namespace from app/build.gradle.kts"
fi

APP_APK=""
# The app ships ABI splits and the emulators are x86_64, so prefer a build that can
# install there instead of whichever filename sorts first.
for pattern in '*universal*.apk' '*x86_64*.apk' '*x86*.apk' '*.apk'; do
  APP_APK=$(find "$APP_APK_DIR" -maxdepth 2 -name "$pattern" -printf '%p\n' 2>/dev/null | sort | head -n1)
  [ -n "$APP_APK" ] && break
done
if [ -z "$APP_APK" ]; then
  bad "no application APK was found under $APP_APK_DIR"
fi

echo "Device: $(adb shell getprop ro.build.version.sdk | tr -d '\r') (API), app: $APP_PKG, APK: ${APP_APK:-none}"

adb wait-for-device
for _ in $(seq 1 60); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
adb shell input keyevent 82 >/dev/null 2>&1 || true

# Third-party packages before the installs, so the companion package names can be
# recovered without aapt.
adb shell pm list packages -3 | sed 's/^package://' | tr -d '\r' | sort > "$OUT_DIR/packages-before.txt"

app_installed="no"
app_launched="no"
if [ -n "${APP_APK:-}" ]; then
  if adb install -r -t "$APP_APK" > "$OUT_DIR/install-app.log" 2>&1; then
    app_installed="yes"
  else
    bad "the application APK did not install: $(tail -n 3 "$OUT_DIR/install-app.log" | tr '\n' ' ')"
  fi
fi

companion_packages=()
if [ -f "$COMPANION_DIR/list.txt" ]; then
  while IFS=$'\t' read -r repo channel tag apk; do
    [ -z "${apk:-}" ] && continue
    companion_total=$((companion_total + 1))
    name=$(basename "$apk" .apk)
    if adb install -r -t "$apk" > "$OUT_DIR/install-${name}.log" 2>&1; then
      companion_ok=$((companion_ok + 1))
    else
      bad "companion $repo ($channel $tag) did not install: $(tail -n 3 "$OUT_DIR/install-${name}.log" | tr '\n' ' ')"
    fi
  done < "$COMPANION_DIR/list.txt"

  adb shell pm list packages -3 | sed 's/^package://' | tr -d '\r' | sort > "$OUT_DIR/packages-after.txt"
  while IFS= read -r pkg; do
    [ -z "$pkg" ] && continue
    [ "$pkg" = "$APP_PKG" ] && continue
    companion_packages+=("$pkg")
  done < <(comm -13 "$OUT_DIR/packages-before.txt" "$OUT_DIR/packages-after.txt")
fi

if [ "$REQUIRE_COMPANION" = "1" ] && [ "$companion_total" -eq 0 ]; then
  bad "no companion APK was available to install, and this run requires one"
fi

# Each companion gets one launch and a short settle, so a companion that cannot
# even open is reported as such instead of silently passing.
companion_launch_failures=0
for pkg in "${companion_packages[@]:-}"; do
  [ -z "${pkg:-}" ] && continue
  adb shell am force-stop "$pkg" >/dev/null 2>&1 || true
  adb logcat -c || true
  if ! adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 > "$OUT_DIR/launch-${pkg}.log" 2>&1; then
    warn "companion $pkg has no launcher activity that monkey could start"
  fi
  sleep 4
  # Save this companion's buffer before the next clear, so its crash evidence is
  # kept for the uploaded artifacts.
  adb logcat -d -v threadtime > "$OUT_DIR/logcat-${pkg}.txt" 2>/dev/null || true
  if companion_failed "$OUT_DIR/logcat-${pkg}.txt" "$pkg"; then
    companion_launch_failures=$((companion_launch_failures + 1))
    bad "companion $pkg crashed or stopped responding on launch"
  fi
  adb shell am force-stop "$pkg" >/dev/null 2>&1 || true
done

if [ "$app_installed" = "yes" ]; then
  adb shell am force-stop "$APP_PKG" >/dev/null 2>&1 || true
  adb logcat -d -v threadtime > "$OUT_DIR/logcat-before-app.txt" 2>/dev/null || true
  adb logcat -c || true
  adb shell monkey -p "$APP_PKG" -c android.intent.category.LAUNCHER 1 > "$OUT_DIR/launch-app.log" 2>&1 || true
  for _ in $(seq 1 15); do
    [ -n "$(adb shell pidof "$APP_PKG" 2>/dev/null | tr -d '\r')" ] && break
    sleep 1
  done
  if [ -n "$(adb shell pidof "$APP_PKG" 2>/dev/null | tr -d '\r')" ]; then
    app_launched="yes"
  else
    bad "the app did not stay running after launch"
  fi
fi

# Seeded random clicking. System keys and app switches stay off so the run tests
# this app, not the launcher; --throttle keeps the input queue from overflowing.
if [ "$app_launched" = "yes" ]; then
  adb shell monkey -p "$APP_PKG" \
    --ignore-crashes --ignore-timeouts \
    --throttle 250 --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 3 \
    -s "$MONKEY_SEED" -v "$MONKEY_EVENTS" > "$OUT_DIR/monkey.log" 2>&1
  monkey_rc=$?
  # Monkey reports a crash for any process it disturbed, and the emulator's own
  # keyboard is a frequent victim. Ignore those crashes so Monkey finishes, but
  # still require completion and fail if this app crashed or hung.
  app_crash=$(grep -E '^// (CRASH|NOT RESPONDING):' "$OUT_DIR/monkey.log" | grep -F "$APP_PKG" | head -n1 || true)
  other_crash=$(grep -E '^// (CRASH|NOT RESPONDING):' "$OUT_DIR/monkey.log" | grep -vF "$APP_PKG" | head -n1 || true)
  if [ -n "$other_crash" ]; then
    note "a system process crashed during random clicking: $other_crash"
  fi
  if [ -n "$app_crash" ]; then
    bad "random clicking reached a crash or ANR: $app_crash"
  elif [ "$monkey_rc" -ne 0 ]; then
    bad "random clicking ended with exit code $monkey_rc"
  elif ! tr -d '\r' < "$OUT_DIR/monkey.log" | grep -qE "^Events injected: ${MONKEY_EVENTS}$"; then
    bad "random clicking did not inject all $MONKEY_EVENTS requested events"
  fi
  adb shell screencap -p /sdcard/simulation.png >/dev/null 2>&1 \
    && adb pull /sdcard/simulation.png "$OUT_DIR/screenshot.png" >/dev/null 2>&1 || true
else
  note "random clicking skipped: the app never reached the foreground"
fi

adb logcat -d -v threadtime > "$OUT_DIR/logcat.txt" 2>/dev/null || true
crash_count=$(crashes_for "$OUT_DIR/logcat.txt" "$APP_PKG")
crash_count=${crash_count:-0}
anr_count=$(grep -cE "ANR in ${APP_PKG//./\\.}" "$OUT_DIR/logcat.txt" 2>/dev/null || true)
anr_count=${anr_count:-0}

if [ "$crash_count" -gt 0 ]; then
  bad "$crash_count fatal exception(s) for $APP_PKG in logcat (see logcat.txt)"
fi
if [ "$anr_count" -gt 0 ]; then
  bad "$anr_count ANR(s) for $APP_PKG in logcat"
fi

# ApplicationExitInfo names the reason a process died, which logcat cannot always
# show once the buffer rotates. API 30 and later only.
sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')
if [ "${sdk:-0}" -ge 30 ] && [ -n "$APP_PKG" ]; then
  adb shell dumpsys activity exit-info "$APP_PKG" > "$OUT_DIR/exit-info.txt" 2>/dev/null || true
  if grep -qE 'REASON_CRASH|REASON_ANR' "$OUT_DIR/exit-info.txt" 2>/dev/null; then
    bad "the system recorded a crash or ANR for $APP_PKG in its exit info"
  fi
fi

status="ok"
[ "${#failures[@]}" -gt 0 ] && status="fail"

{
  echo "api=$API_LEVEL"
  echo "sdk=${sdk:-unknown}"
  echo "status=$status"
  echo "app_package=$APP_PKG"
  echo "app_installed=$app_installed"
  echo "app_launched=$app_launched"
  echo "monkey_events=$MONKEY_EVENTS"
  echo "monkey_seed=$MONKEY_SEED"
  echo "monkey_rc=${monkey_rc:-none}"
  echo "crash_count=$crash_count"
  echo "anr_count=$anr_count"
  echo "companion_total=$companion_total"
  echo "companion_ok=$companion_ok"
  echo "companion_required=$REQUIRE_COMPANION"
  echo "companion_launch_failures=$companion_launch_failures"
  echo "failure_count=${#failures[@]}"
  for failure in "${failures[@]:-}"; do
    [ -z "${failure:-}" ] && continue
    echo "failure=$failure"
  done
} > "$RESULT"

echo "--- result for API $API_LEVEL ---"
cat "$RESULT"

if [ "$status" != "ok" ]; then
  exit 1
fi
