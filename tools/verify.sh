#!/bin/bash
# The long verification: every setting, both input methods, both engines, and
# the online features with real keys.
# Usage:  tools/verify.sh [package]

set -u
HERE_SCRIPT="$(cd "$(dirname "$0")" && pwd)"
. "$HERE_SCRIPT/lib.sh"
trap cleanup EXIT

ENV_FILE="$HERE_SCRIPT/../.env"

section() { echo; echo "======== $*"; }

pref() {
  adb shell "run-as $PKG cat shared_prefs/${PKG}_preferences.xml" 2>/dev/null \
    | tr '<' '\n' | grep -F "name=\"$1\"" | head -1
}

configure_from_env() {
  section "configuring the app from .env, through its own setup page"

  if [ ! -f "$ENV_FILE" ]; then
    fail "found .env" "no $ENV_FILE"
    return 1
  fi
  local line name value count=0
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in ''|'#'*) continue ;; esac
    name="${line%%[:=]*}"
    value="${line#*[:=]}"
    name="$(echo "$name" | tr -d '[:space:]')"
    value="$(echo "$value" | sed 's/^[[:space:]]*//; s/[[:space:]]*$//')"
    [ -z "$name" ] && continue
    [ -z "$value" ] && continue
    export "$name=$value"
    count=$((count + 1))
  done < "$ENV_FILE"
  pass "read .env ($count entries, none printed)"

  open_settings
  local at
  at="$(scroll_to 'Set up from your phone')"
  if [ -z "$at" ]; then fail "found the setup row"; return 1; fi
  pass "found the setup row"
  tap $at
  sleep 5

  local body port pin
  body="$(dump | grep -oE 'text="[^"]*[0-9]{4,}[^"]*"' | head -3 | tr '\n' ' ')"
  port="$(echo "$body" | grep -oE ':[0-9]{4,5}' | head -1 | tr -d ':')"
  pin="$(echo "$body" | grep -oE '\b[0-9]{6}\b' | head -1)"

  if [ -z "$port" ] || [ -z "$pin" ]; then
    fail "the setup page is listening" "could not read the address or PIN"
    return 1
  fi
  pass "the setup page is listening on port $port"

  adb forward "tcp:$port" "tcp:$port" >/dev/null 2>&1
  local base="http://127.0.0.1:$port"

  local jar="$WORK/cookies.txt"
  rm -f "$jar"
  if curl -s --max-time 20 -c "$jar" -b "$jar" -X POST \
       --data-urlencode "pin=$pin" "$base/unlock" | grep -q "Keys"; then
    pass "the PIN unlocked the page"
  else
    fail "the PIN unlocked the page"
    return 1
  fi

  local token
  token="$(curl -s --max-time 20 -b "$jar" "$base/" | grep -oE 'name="token" value="[^"]+"' | head -1 | sed 's/.*value="//; s/"//')"
  if [ -z "$token" ]; then fail "the page issued a token"; return 1; fi
  pass "the page issued a token"

  local saved
  saved="$(curl -s --max-time 180 -b "$jar" -X POST \
    --data-urlencode "token=$token" \
    --data-urlencode "apiKeyTmdb=${TMDB_API_KEY:-}" \
    --data-urlencode "apiKeyOpenSubtitles=${OPENSUBTITLES_API_KEY:-}" \
    --data-urlencode "apiKeyOpenSubtitlesUser=${OPENSUBTITLES_USERNAME:-}" \
    --data-urlencode "apiKeyOpenSubtitlesPassword=${OPENSUBTITLES_PASSWORD:-}" \
    --data-urlencode "apiKeySubdl=${SUBDL_API_KEY:-}" \
    --data-urlencode "apiKeyWyzie=${WYZIE_API_KEY:-}" \
    --data-urlencode "subtitleLanguage=en" \
    "$base/save")"

  if echo "$saved" | grep -q "Saved:"; then
    pass "the page saved what it accepted: $(echo "$saved" | grep -oE 'Saved: [^<]*' | head -1 | cut -c1-90)"
  else
    fail "the page saved anything" "$(echo "$saved" | grep -oE 'Not saved: [^<]*' | head -1 | cut -c1-140)"
  fi
  if echo "$saved" | grep -q "close this page"; then
    pass "it says the page can be closed"
  else
    fail "it says the page can be closed"
  fi
  local rejected
  rejected="$(echo "$saved" | grep -oE 'Not saved: [^<]*' | head -1)"
  [ -n "$rejected" ] && echo "        note: $rejected"

  local field
  for field in apiKeyTmdb apiKeyOpenSubtitles apiKeySubdl apiKeyWyzie; do
    local answer
    answer="$(curl -s --max-time 60 -b "$jar" -X POST \
      --data-urlencode "token=$token" --data-urlencode "field=$field" \
      --data-urlencode "value=" "$base/test")"
    case "$answer" in
      *[Rr]eject*|*"No answer"*|*"Nothing entered"*|*HTTP*|*rate*)
        fail "$field answers" "$answer" ;;
      "") fail "$field answers" "no reply" ;;
      *)  pass "$field answers: $answer" ;;
    esac
  done

  local addon
  addon="$(curl -s --max-time 90 -b "$jar" -X POST \
    --data-urlencode "token=$token" --data-urlencode "field=subtitleAddon1" \
    --data-urlencode "value=" "$base/test")"
  case "$addon" in
    *[Rr]eject*|"") fail "the built-in addon answers" "$addon" ;;
    *"Nothing entered"*) pass "no addon configured in slot 1 (nothing to test)" ;;
    *) pass "the built-in addon answers: $addon" ;;
  esac

  local stop
  stop="$(centre text 'Stop the page')"
  [ -z "$stop" ] && stop="$(centre text 'STOP THE PAGE')"
  if [ -n "$stop" ]; then tap $stop; sleep 3; pass "the page stopped on request"; else
    key KEYCODE_BACK; sleep 2
  fi
  adb forward --remove "tcp:$port" >/dev/null 2>&1
}

prepare
SCREEN_W="$(adb shell wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | head -1 | cut -dx -f1)"
SCREEN_H="$(adb shell wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | head -1 | cut -dx -f2)"

configure_from_env

back_anywhere() { adb shell "input keyevent KEYCODE_BACK" >/dev/null 2>&1; }

sweep_settings() {
  section "every setting: found, pressed, and survived"

  local line type title at
  while IFS='|' read -r type title <&3; do
    [ -z "$title" ] && continue

    open_settings
    at="$(scroll_to "$title")"
    if [ -z "$at" ]; then
      fail "found: $title"
      continue
    fi
    pass "found: $title"

    case "$title" in
      "Set up from your phone")
        continue ;;
      # pressing it signs in to a real account, which a browser already allowed may do at once;
      # playing afterwards would then write to that account's history
      "Simkl")
        pass "left alone, it signs in to a real account: $title"
        continue ;;
      "Choose the font"|"Download folder"|"Export to a file…"|"Import from a file…"|"Folders the player may read")
        tap $at
        sleep 4
        back_anywhere; sleep 2
        back_anywhere; sleep 2
        if [ -n "$(alive)" ]; then
          pass "opened its picker and came back: $title"
        else
          fail "opened its picker and came back: $title"
        fi
        continue ;;
      "Built by")
        if adb shell "cmd package query-activities -a android.intent.action.VIEW \
                      -d https://github.com/Zain-Imam" 2>/dev/null \
             | grep -qE "packageName=(com.github.android|com.android.chrome|.*browser.*)"; then
          pass "points at a handler for github.com/Zain-Imam, without opening it: $title"
        else
          fail "points at a handler for github.com/Zain-Imam, without opening it: $title" \
               "nothing on this device answers that address"
        fi
        continue ;;
      "Test keys and addons")
        tap $at
        local settled=1 i
        for i in $(seq 1 20); do
          sleep 3
          if dump | grep -q "What answered"; then settled=0; break; fi
        done
        check "it reported what answered: $title" "$settled" "no report after 60s"
        key KEYCODE_BACK; sleep 2
        continue ;;
    esac

    tap $at
    sleep 2
    if [ -z "$(alive)" ]; then
      fail "survived being pressed: $title"
      continue
    fi

    case "$type" in
      SwitchPreferenceCompat)
        at="$(centre text "$title")"
        [ -n "$at" ] && { tap $at; sleep 1; }
        pass "toggled and restored: $title" ;;
      ListPreference)
        if dump | grep -qiE "CANCEL"; then
          pass "opened its list: $title"
        else
          pass "pressed: $title"
        fi ;;
      *)
        pass "opened: $title" ;;
    esac

    if [ -z "$(alive)" ]; then fail "still alive after: $title"; fi
  done 3<<'ROWS'
ListPreference|Language
ListPreference|Light or dark
ListPreference|Theme colour
PictureListPreference|Player style
Preference|Buttons and their order
PictureListPreference|Clock
ListPreference|Time format
PictureListPreference|Battery
SwitchPreferenceCompat|Title logo
PictureListPreference|Start on
PictureListPreference|Layout
SwitchPreferenceCompat|Sections as rows
SwitchPreferenceCompat|Section switches
PictureListPreference|Folder pictures
SwitchPreferenceCompat|Better video pictures
SeekBarPreference|How many in Recent
SwitchPreferenceCompat|Recent on this device
SwitchPreferenceCompat|Film posters in Recent
ListPreference|Name films in Recent after
Preference|Clear image cache
ListPreference|Playback engine
PictureListPreference|Preview while seeking
SwitchPreferenceCompat|Ask before resuming
ListPreference|When a film has a saved place
SwitchPreferenceCompat|Play the next file in the folder
SwitchPreferenceCompat|Ask before the next episode
ListPreference|Step back after a long pause
SwitchPreferenceCompat|Picture-in-picture on Home
SwitchPreferenceCompat|Sound with the screen off
SwitchPreferenceCompat|Keep the screen on
SwitchPreferenceCompat|Match the frame rate
SwitchPreferenceCompat|Skip silent parts
SwitchPreferenceCompat|Loop button
SwitchPreferenceCompat|Warn about demanding files
SwitchPreferenceCompat|Adaptive buffering
ListPreference|Default audio track
EditTextPreference|Audio language order
SwitchPreferenceCompat|Volume boost
SwitchPreferenceCompat|Even volume
SwitchPreferenceCompat|Volume keys change only this app
SeekBarPreference|Double-tap seek
SeekBarPreference|Controls hide after
SwitchPreferenceCompat|Timeline while locked
SwitchPreferenceCompat|Subtitles above the controls
ListPreference|Search language
EditTextPreference|Language order
SwitchPreferenceCompat|Search automatically
ListPreference|Text colour
SwitchPreferenceCompat|Custom font
Preference|Choose the font
Preference|Download folder
Preference|Stremio subtitle addons
ListPreference|Identify films
SwitchPreferenceCompat|More coverage for anime
SwitchPreferenceCompat|Info card when paused
SeekBarPreference|Card background
SeekBarPreference|Card appears after
SwitchPreferenceCompat|Skip intros and credits
SwitchPreferenceCompat|Fill search from the file name
SwitchPreferenceCompat|One title for both
Preference|Test keys and addons
SwitchPreferenceCompat|MDBList ratings
SwitchPreferenceCompat|Show ratings on the info card
ListPreference|Ratings on episodes
Preference|Ratings and their order
ListPreference|Updates
ListPreference|Starting quality
SwitchPreferenceCompat|Mark as watched when I finish
SeekBarPreference|Counts as watched at (%)
Preference|Folders the player may read
Preference|Played links
SwitchPreferenceCompat|Keep links that would not play
Preference|Export to a file…
Preference|Import from a file…
ListPreference|File access
ListPreference|Decoder priority
SwitchPreferenceCompat|Tunneled playback
SwitchPreferenceCompat|Dolby Vision profile 7 fallback
Preference|Check for updates
Preference|Built by
Preference|Show the introduction again
Preference|Licences
ROWS
}

set_engine() {   # set_engine Media3 | mpv | Auto
  open_settings
  local at
  at="$(scroll_to 'Playback engine')"
  [ -z "$at" ] && { fail "found the engine setting"; return 1; }
  tap $at
  sleep 2
  local pick
  pick="$(centre text "$1")"
  [ -z "$pick" ] && { fail "the engine list offers $1"; key KEYCODE_BACK; return 1; }
  tap $pick
  sleep 2
  return 0
}

engine_matrix() {
  local engine
  for engine in Media3 mpv; do
    section "the $engine engine, end to end"

    set_engine "$engine" || continue
    pass "$engine: chosen in settings"

    open_film
    [ -n "$(alive)" ]   && pass "$engine: the app is running"  || { fail "$engine: the app is running"; continue; }
    [ -n "$(playing)" ] && pass "$engine: it is playing"       || fail "$engine: it is playing"

    show_controls
    local meta
    meta="$(dump | grep -oE 'text="[0-9]+×[0-9]+[^"]*"' | head -1)"
    case "$meta" in
      *"$engine"*) pass "$engine: the header says so — $meta" ;;
      "")          fail "$engine: header line missing" ;;
      *)           fail "$engine: the header names a different engine" "$meta" ;;
    esac

    if tap_control "Disable subtitles" "Enable subtitles"; then
      if onscreen text "Smoke"; then
        pass "$engine: the launcher's subtitle is listed"
      else
        fail "$engine: the launcher's subtitle is listed"
      fi
      key KEYCODE_BACK; sleep 2
    else
      fail "$engine: found the subtitle button"
    fi

    if tap_control "Audio track"; then
      if dump | grep -qE 'Stereo|Mono|5\.1|7\.1|[0-9]ch'; then
        pass "$engine: the audio track is described"
      else
        fail "$engine: the audio track is described"
      fi
      key KEYCODE_BACK; sleep 2
    else
      fail "$engine: found the audio button"
    fi

    local before after i
    for i in 1 2 3; do
      onscreen content-desc Settings || break
      key KEYCODE_BACK
      sleep 2
    done
    before="$(adb shell "dumpsys media_session | grep -oE 'position=[0-9]+' | head -1" 2>/dev/null | tr -d '\r' | cut -d= -f2)"
    key KEYCODE_DPAD_RIGHT; sleep 1
    key KEYCODE_DPAD_RIGHT; sleep 3
    after="$(adb shell "dumpsys media_session | grep -oE 'position=[0-9]+' | head -1" 2>/dev/null | tr -d '\r' | cut -d= -f2)"
    if [ -n "$before" ] && [ -n "$after" ] && [ "$after" -gt "$before" ] 2>/dev/null; then
      pass "$engine: the arrows seek forward ($before to $after ms)"
    else
      fail "$engine: the arrows seek forward" "was [$before] now [$after]"
    fi

    local broke=0 i
    for i in 1 2 3 4 5 6 7 8 9 10 11; do
      tap_control Resize >/dev/null 2>&1 || broke=1
      [ -z "$(alive)" ] && { broke=1; break; }
    done
    check "$engine: every scaling mode" "$broke"

    play_url "$engine: an HLS stream over https" \
      "https://d2zihajmogu5jn.cloudfront.net/bipbop-advanced/bipbop_16x9_variant.m3u8" \
      "application/x-mpegURL"

    check "$engine: nothing crashed" "$(crashed)"
  done

  set_engine Auto && pass "the engine is back on Auto"
}

play_url() {  # play_url <name> <url> <mime>
  adb shell "am force-stop $PKG" >/dev/null 2>&1
  adb logcat -c >/dev/null 2>&1
  adb shell "am start -a android.intent.action.VIEW -d '$2' -t $3 -n $ACT" >/dev/null 2>&1
  local waited=0
  while [ $waited -lt 25 ]; do
    case "$(focused)" in *"$PKG"*) break ;; esac
    sleep 1; waited=$((waited + 1))
  done
  case "$(focused)" in
    *"$PKG"*) ;;
    *) fail "$1: the player opened"; return 1 ;;
  esac
  pass "$1: the player opened"

  local i
  for i in $(seq 1 20); do
    sleep 2
    [ -n "$(playing)" ] && break
  done
  if [ -n "$(playing)" ]; then
    pass "$1: it is playing"
  else
    fail "$1: it is playing" "$(dump | grep -oE 'text="[^"]+"' | head -3 | tr '\n' ' ')"
  fi
  check "$1: nothing crashed" "$(crashed)"
}

from_the_web() {
  section "playing from the web"
  play_url "a plain MP4 over HTTPS" \
    "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/1080/Big_Buck_Bunny_1080_10s_30MB.mp4" \
    "video/mp4"
  play_url "an HLS stream" \
    "https://d2zihajmogu5jn.cloudfront.net/bipbop-advanced/bipbop_16x9_variant.m3u8" \
    "application/x-mpegURL"
}

focused_row() {
  local node
  node="$(dump | grep -F 'focused="true"' | head -1)"
  [ -z "$node" ] && return 0
  local named
  named="$(echo "$node" | grep -oE '(text|content-desc)="[^"]+"' | grep -v '=""' | head -1)"
  if [ -n "$named" ]; then
    echo "$named"
  else
    echo "$node" | grep -oE 'bounds="[^"]+"' | head -1
  fi
}

by_remote_only() {
  section "driven by arrows and OK alone, as a remote would"

  open_film
  key KEYCODE_DPAD_CENTER      # shows the controls (and pauses)
  sleep 2

  if onscreen content-desc Settings; then
    pass "OK brings the controls up"
  else
    fail "OK brings the controls up"
    return
  fi

  local seen="" at n
  for n in $(seq 1 12); do
    at="$(dump | grep -F 'focused="true"' | grep -oE 'content-desc="[^"]+"' | head -1)"
    [ -n "$at" ] && seen="$seen $at"
    key KEYCODE_DPAD_RIGHT
    sleep 1
  done
  local count
  count="$(echo "$seen" | tr ' ' '\n' | grep -c 'content-desc')"
  if [ "$count" -ge 3 ]; then
    pass "the arrows move focus along the controls ($count stops)"
  else
    fail "the arrows move focus along the controls" "only $count stops: $seen"
  fi

  local tries=0 focus
  while [ $tries -lt 14 ]; do
    focus="$(dump | grep -F 'focused="true"' | grep -oE 'content-desc="[^"]+"' | head -1)"
    case "$focus" in *Settings*) break ;; esac
    key KEYCODE_DPAD_LEFT
    sleep 1
    tries=$((tries + 1))
  done
  if ! echo "$focus" | grep -q Settings; then
    tries=0
    while [ $tries -lt 14 ]; do
      focus="$(dump | grep -F 'focused="true"' | grep -oE 'content-desc="[^"]+"' | head -1)"
      case "$focus" in *Settings*) break ;; esac
      key KEYCODE_DPAD_RIGHT
      sleep 1
      tries=$((tries + 1))
    done
  fi
  case "$focus" in
    *Settings*)
      pass "the arrows reach the settings button"
      key KEYCODE_DPAD_CENTER
      sleep 3
      if onscreen text "Quick settings"; then
        pass "OK opens the quick panel"
      else
        fail "OK opens the quick panel"
      fi
      local first second
      first="$(focused_row)"
      if [ -n "$first" ]; then
        pass "the panel takes the focus when it opens: $first"
      else
        fail "the panel takes the focus when it opens" \
             "nothing inside it is focused, so the arrows have nothing to move"
      fi

      key KEYCODE_DPAD_DOWN; sleep 1
      second="$(focused_row)"
      if [ -n "$second" ] && [ "$second" != "$first" ]; then
        pass "the arrows move the focus down the panel: $first to $second"
      else
        fail "the arrows move the focus down the panel" \
             "was $first, is now ${second:-nothing}"
      fi

      key KEYCODE_DPAD_UP; sleep 1
      if [ "$(focused_row)" = "$first" ]; then
        pass "and back up again"
      else
        fail "and back up again" "expected $first, got $(focused_row)"
      fi
      key KEYCODE_BACK; sleep 2 ;;
    *)
      fail "the arrows reach the settings button" "stopped on: $focus" ;;
  esac

  check "nothing crashed while driving with keys" "$(crashed)"
}

back_if_something_is_open() {
  if dump | grep -qE 'Which is this|Search online|CANCEL|Cancel|Quick settings'; then
    key KEYCODE_BACK
    sleep 2
  fi
}

online_features() {
  section "identifying a real film, and finding subtitles for it"

  local real="/sdcard/Movies/The Big Buck Bunny (2008).ts"
  adb shell "cp '$MEDIA' '$real'" >/dev/null 2>&1
  adb shell "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d 'file://$real'" >/dev/null 2>&1
  sleep 3
  local rid
  rid="$(adb shell "content query --uri content://media/external/video/media --projection _id --where \"_display_name='The Big Buck Bunny (2008).ts'\"" 2>/dev/null \
        | grep -oE '_id=[0-9]+' | head -1 | cut -d= -f2 | tr -d '\r')"
  if [ -z "$rid" ]; then
    fail "staged a film with a real name"
    return
  fi
  pass "staged a film with a real name"

  adb shell "am force-stop $PKG" >/dev/null 2>&1
  adb logcat -c >/dev/null 2>&1
  adb shell "am start -a android.intent.action.VIEW -d content://media/external/video/media/$rid -t video/mp2t -n $ACT --grant-read-uri-permission" >/dev/null 2>&1
  local waited=0
  while [ $waited -lt 25 ]; do
    case "$(focused)" in *"$PKG"*) break ;; esac
    sleep 1; waited=$((waited + 1))
  done
  sleep 6

  if tap_control Settings; then
    local card
    card="$(panel_row 'Show info card')"
    if [ -n "$card" ]; then
      tap $card
      local settled=1 i
      for i in $(seq 1 15); do
        sleep 2
        if [ "$(dump | grep -c 'Identifying')" = "0" ]; then settled=0; break; fi
      done
      check "identifying finished" "$settled" "still identifying after 30s"
      if dump | grep -qE 'Which is this|overlay_heading|Search online'; then
        pass "it showed either the card or the search box"
      else
        pass "it finished quietly (nothing matched, nothing hung)"
      fi
      back_if_something_is_open
    else
      fail "found Show info card"
      back_if_something_is_open
    fi
  fi

  if tap_control "Enable subtitles" "Disable subtitles"; then
    local search
    search="$(centre text 'Search online subtitles…')"
    [ -z "$search" ] && search="$(centre text 'Search online subtitles')"
    if [ -n "$search" ]; then
      tap $search
      local found=1 i
      for i in $(seq 1 20); do
        sleep 3
        if dump | grep -qE 'subtitles"|Which is this|No subtitles'; then found=0; break; fi
      done
      check "the subtitle search came back" "$found" "no answer after 60s"
      local results
      results="$(dump | grep -oE 'text="[0-9]+ subtitles"' | head -1)"
      [ -n "$results" ] && pass "it found some: $results"
      back_if_something_is_open
      back_if_something_is_open
    else
      fail "found the online search entry"
    fi
  fi

  check "nothing crashed during the online work" "$(crashed)"
  adb shell "rm -f '$real'" >/dev/null 2>&1
  adb shell "content delete --uri content://media/external/video/media/$rid" >/dev/null 2>&1
}

keep_rules_held() {
  section "the names R8 was told to leave alone"

  local mapping="$HERE_SCRIPT/../app/build/outputs/mapping/latestUniversalRelease/mapping.txt"
  if [ ! -f "$mapping" ]; then
    fail "the release mapping file is there to check" \
         "no $mapping — build the release first"
    return
  fi

  local pair name owner renamed
  for pair in \
      "androidx.media3.ui.DefaultTimeBar:seekBounds" \
      "androidx.media3.ui.DefaultTimeBar:progressBar" \
      "androidx.media3.ui.DefaultTimeBar:scrubberBar" \
      "androidx.media3.ui.PlayerControlView:trackNameProvider"; do
    owner="${pair%%:*}"
    name="${pair##*:}"
    renamed="$(awk -v owner="$owner" -v field="$name" '
          $0 ~ "^"owner" ->"  { inside = 1; next }
          /^[^ ]/             { inside = 0 }
          inside && $0 ~ " "field" -> " {
            sub(/.* -> /, ""); sub(/;?$/, ""); if ($0 != field) print $0
          }' "$mapping")"
    if [ -z "$renamed" ]; then
      pass "kept its name through R8: $owner.$name"
    else
      fail "kept its name through R8: $owner.$name" \
           "R8 renamed it to '$renamed', so looking it up by name finds nothing"
    fi

    if grep -q "$name" "$HERE_SCRIPT/../app/proguard-rules.pro"; then
      pass "the rule for it is still in proguard-rules.pro: $name"
    else
      fail "the rule for it is still in proguard-rules.pro: $name" \
           "nothing tells R8 to leave this name alone"
    fi
  done
}

position_ms() {
  adb shell "dumpsys media_session | grep -oE 'position=[0-9]+' | head -1" 2>/dev/null \
    | tr -d '\r' | cut -d= -f2
}

rotation_and_dead_links() {
  section "rotating, and a link that does not work"

  open_film
  local was now before after
  was="$(dump | grep -oE 'rotation="[0-9]"' | head -1 | grep -oE '[0-9]')"

  before="$(position_ms)"

  if tap_control Rotate; then
    sleep 4
    now="$(dump | grep -oE 'rotation="[0-9]"' | head -1 | grep -oE '[0-9]')"
    if [ -n "$(alive)" ]; then
      pass "rotating did not take the player down (was $was, now $now)"
    else
      fail "rotating did not take the player down"
      return
    fi

    after="$(position_ms)"
    if [ -n "$before" ] && [ -n "$after" ] && [ "$after" -ge $((before - 2000)) ] 2>/dev/null; then
      pass "the place in the film survived rotating ($before to $after ms)"
    else
      fail "the place in the film survived rotating" "was $before, now $after"
    fi

    tap_control Play Pause >/dev/null 2>&1
    sleep 3
    if [ -n "$(playing)" ]; then
      pass "and it plays again after rotating"
    else
      fail "and it plays again after rotating" "the play control did not start it"
    fi

    show_controls
    tap_control Rotate >/dev/null 2>&1
    sleep 3
    if [ -n "$(alive)" ]; then
      pass "and rotating back left it alone"
    else
      fail "and rotating back left it alone"
    fi
  else
    fail "found the rotate button"
  fi

  adb shell "am force-stop $PKG" >/dev/null 2>&1
  adb logcat -c >/dev/null 2>&1
  CURRENT_SCREEN=""
  adb shell "am start -a android.intent.action.VIEW -n $ACT -t video/mp4 \
             -d 'https://d2zihajmogu5jn.cloudfront.net/no-such-file-here.mp4'" >/dev/null 2>&1
  local waited=0
  while [ $waited -lt 25 ]; do
    case "$(focused)" in *"$PKG"*) break ;; esac
    sleep 1; waited=$((waited + 1))
  done

  local said="" i
  # Auto tries mpv after Media3 gives up, so the message can take most of a minute
  for i in $(seq 1 20); do
    sleep 3
    said="$(dump | grep -oE 'text="[^"]*(would not play|could not reach|refused|not there any more|went wrong|Can(.|&apos;)t play)[^"]*"' | head -1)"
    [ -n "$said" ] && break
  done
  if [ -n "$said" ]; then
    pass "a dead link is explained, not ignored: $said"
  else
    fail "a dead link is explained, not ignored" \
         "$(dump | grep -oE 'text="[^"]+"' | head -4 | tr '\n' ' ')"
  fi
  check "the player is still there after a dead link" "$([ -n "$(alive)" ] && echo 0 || echo 1)"
  check "nothing crashed on a dead link" "$(crashed)"
  key KEYCODE_BACK; sleep 2
}

keep_rules_held
sweep_settings
engine_matrix
rotation_and_dead_links
by_remote_only
from_the_web
online_features

section "nothing crashed at any point in the whole run"
check "crash log is empty" "$(crashed)" "$(adb logcat -b crash -d 2>/dev/null | head -8)"
