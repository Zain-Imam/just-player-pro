# 5.5.0

**DLNA, WeTrakr and smoother streaming**

- Discover DLNA servers, search network folders, save favourites, and reorder connections.
- Search Online Recents from Home and optionally show watch progress below posters.
- Sync watched movies and episodes with WeTrakr.
- Move network connections, tracking accounts and playback settings to another device with a passphrase-protected backup.
- Enable experimental Dolby Vision to HDR10+ conversion in Media3 on compatible displays.
- Improved live-stream recovery, per-link playback cache clearing, subtitle labels and mpv playback on older TVs.

[Full 5.5.0 release notes](docs/5.5.0-release-notes.md)

# 5.4.0

**Network servers and steadier playback**

**Network servers**

- Browse WebDAV, SMB, SFTP and FTP from Home on phones and Android TV. Give connections a name, edit them later, and open files on either playback engine.
- Stream and seek without downloading the whole file when the server supports it. Played network files now appear in Online Recents.

**Playback**

- Fixed freezes and crashes when switching between Media3 and mpv, and improved recovery when an online video opens without audio or has a stale stream link.
- Fixed large network videos freezing during playback or leaving the app stuck when reopening. After interrupted playback, the app can return to Home with your settings, keys and connections intact.
- Hold an online video in Recent to clear its playback cache.

**Subtitles**

- Fixed repeated lines in YouTube rolling captions.
- Turn on **Show subtitle indicator** in Settings → Home screen to see `SUB EXT` for external subtitles, `SUB INT` for tracks inside the file, or both.

**Which file?** Use the same APK type when updating. For a new install, choose `arm64-v8a` for most phones, `armeabi-v7a` for older phones and many TVs, or `universal` if unsure.

# 5.3.0

**Subtitle hotfix and player improvements**

**Subtitles**
- Fixed Media3 captions disappearing when subtitle delay is adjusted. The timing updates as you press or hold the delay buttons, including while paused.
- Fixed automatic discovery and manual loading for large SAMI (`.smi`) subtitles such as TubeMate downloads. The video starts while the tracks are prepared. Language tracks, colours and text styling are preserved on both engines.
- Online subtitle downloads switch to the result you choose, including when two results have the same name.
- Android TV can open a compatible installed file explorer to pick a subtitle file.

**Appearance**
- **Hide status bar** keeps the status bar hidden while the playback controls are visible.
- **Black AMOLED** adds a pure black app theme. Both options are in Settings → Appearance.

**Which file?** Use the same APK type when updating. For a new install, choose `arm64-v8a` for most phones, `armeabi-v7a` for older phones and many TVs, or `universal` if unsure.

# 5.2.0

**Steadier, above all on slow TVs.** Subtitles handed over by another app now load in the background while the film starts, each with a time limit, instead of holding the screen until the slowest server answered. A web link no longer sets off a search through every folder the app may read. mpv shuts down in the background, saved places are read and written away from the screen, Home reads each film's details once per refresh, and small TVs and phones get a smaller mpv cache. Back works at once while a video is loading. Media3 moves to 1.11.1, which fixes a crash recovering from decoder errors, a tunneling crash and an HLS retry loop, and MKV files whose index sits behind a second header can now be dragged through on Media3.

**Films from other apps.** A second Play while the player is open opens the new film, not the one before. When an app sends a fresh link each time, the place you stopped at is still found. Subtitles from add-ons that need the stream's request headers get them, and track, zoom and shape choices are kept even when the app sends its own subtitles.

**Where a film starts.** A new setting, When a film has a saved place: Resume, Start from the beginning or Ask each time (on a TV, OK resumes). Step back after a long pause goes back 5 to 30 seconds when you return. Ask before the next episode stops after three in a row with nothing pressed and asks Still watching?

**Subtitles stay off** when you turn them off, through audio-language changes, YouTube quality changes and engine switches, and the subtitle search language no longer turns them on by itself. Each YouTube video remembers its own choice. The text has an outline by default. In Customise subtitles you can turn on a background box and adjust its colour and opacity, along with the text opacity and outline width. Media3 supports rounded box corners.

**Picture and sound.** Hold Resize for every shape, including 21:9, 32:9, 1:1 and your own shapes. Hold a custom shape to remove it. Zoom with a pinch or up and down on a remote, and move the picture with two fingers or left and right. Music opens from file managers too, m4a included, with a cover in place of the picture. Even volume brings quiet voices up and loud scenes down on Media3.

**Film details and the look, in the player.** Quick settings has Film details, also under More on the paused info card: the whole synopsis, poster, scores with each site's logo, cast, and what plays next, with the next episode of a show from TMDB. Close goes back to where you were. Look and info card changes the player's style, theme colour, clock, battery, title logo and the info card while you watch, and shows each change as you step through it; the film carries on from the same moment. Title logo puts the film's or show's own lettering in the top bar. While you drag along the timeline the time stays put until you let go, and the bubble shows where you will land.

**Home and music.** Recent holds up to 50 on both lists. Section switches at the top show or hide Online, On this device, Audio, Favourites and Folders, and Sections as rows makes each section scroll sideways, as on a TV. Turn on Audio to browse songs. Start one from Home to play through its folder with Previous, Next and Shuffle. Shuffle is in the bottom bar and can be moved or hidden in Buttons and their order. On a remote, Down moves straight down through sideways cards and Up from the top row reaches Search, Sort, Link and Settings.

**Bottom buttons.** Use the arrow at the end of the bar to show or hide the buttons, even when they all fit. In Buttons and their order, choose whether the bar stays open, remembers its last state, or starts closed each time.

**AniList beside Simkl.** Connect AniList in Settings → Integrations, on the phone or from a computer through Set up from your phone. Episode progress is sent only for an anime matched by its ID, never goes down, and never touches an entry marked Completed or Dropped. Simkl puts films and shows back on the list they came from more reliably, an anime included, also when the file was watched before it was identified, and watching again soon after an Unwatch still counts.

OkHttp, Material and AndroidX are updated too.

# 5.1.0

**YouTube and about 1,800 other sites.** Share or paste a link and it plays on either engine, with a Quality button that lists every quality and audio only, the site's captions by language, and its other audio languages under the Audio button. It is an optional download in Settings → Integrations (yt-dlp and Python, about 13 MB), so the app itself stays small, and yt-dlp keeps itself up to date (or tells you, or waits for Update now). YouTube playlists and YouTube Music lists play through in order, with a Queue button to jump around, skipping private and deleted videos; a playlist is one card in Recent that carries on where you stopped. Dragging along a YouTube video shows YouTube's own preview pictures, a video protected by DRM says it can't be played, and the app asks YouTube as little as it can, so YouTube's limits rarely get in the way.

**Watched, with Simkl.** Film info has Mark as watched and Unwatch, and Recent shows a green tick on what you have watched. A video counts as watched at 95%, or wherever you set it between 50 and 100% in Settings → Integrations, where a switch also turns it off. Connect your Simkl account there too: what you watch is reported as you watch it, what Simkl has as watched gets the tick, Unwatch puts a film back on the Simkl list it was on, and films you marked before connecting can be sent once. Without an account it all works on the phone alone.

**Sound with the screen off** now shows the player's controls in the notification shade and on the lock screen, with the film's poster, name and episode, and tapping them brings the player back. Online videos and live streams keep playing behind the lock screen on both engines (from Android 15 a player in the background lost its connection within seconds), and a stream that drops reconnects there too.

**Home.** Recents (On this device) sits under Recents (Online): the last 10 videos played from the phone, with how much is left, under the film's name and poster once Film info knows it (Settings → Home screen to turn it off). Online Recent holds up to 30, and either one can pin up to half of what it shows (never fewer than 3). A show's card has its season and episode on it. Inside a folder a new button switches between List, Gallery and Cards, the same choice as in Settings → Home screen; new installs start on Cards. Folders come in four looks (the picture whole in the middle, square, a mosaic, or a plain folder in your theme colour), Better video pictures gives sharper ones, and long names stop at two lines so the cards line up. Film info can Remove a film's details, so a wrong match goes back to its plain name and picture until you pick a film.

**Subtitles and sound.** TubeMate's .smi subtitles load by themselves when they sit beside the video, even without folder access, and a file with many languages lists each one. The subtitle language Settings shows (English unless changed) is used even if it was never touched, and three-letter codes like "eng" now match. On Media3 a subtitle delay moves line by line as you hold the button, even paused, in both directions, and with Embedded styles off every line sits at the bottom middle, as on mpv. mpv follows Android's caption style (size, colours, background and edges) and pauses for a call or another app's sound as Media3 does. Brightness swipes from 0 to 100 like volume, starting where the screen already is.

**Fixed since 5.0.0.** Loop works on mpv, and short clips no longer play twice. mpv plays 60 fps videos faster than normal when asked, its subtitle button no longer greys out before the subtitles arrive, Volume boost no longer drops with the sleep timer or the app's volume keys, and it warns about a 4K video only when it really struggles. Media3 no longer stops a live stream with an error when the connection blinks. The subtitle font no longer crashes the player on Android 7.1 to 8.1, Film info and the info card no longer close the app on Android 7.1 when they show ratings saved earlier, a subtitle handed over with a stream that needs request headers loads, a title fixed on the info card is the one the subtitle search uses, a new button order or seek preview applies as soon as you leave Settings, Enter on a hardware keyboard in Search and Open runs once, Match the frame rate is no longer marked Media3 only, Film info stays readable on TVs, and error messages are short and plain in every language. On a TV remote: Undo after removing from Recent, Share by holding OK on the title, a Brightness row in Quick settings, and the lock tells you to hold OK.

The download is about half the size of 5.0.0's (22 MB instead of 41 on most phones).

# 5.0.0

The app in 18 more languages, Glass and Material You player styles, a dark or light theme in eleven colours, seek previews that follow your finger or remote (OK jumps there), a poster wall, a clock and battery in the player, and Settings you can search, in two panes on tablets and TVs.
Film pages with the cast and scores from IMDb, Rotten Tomatoes and more (free MDBList key) in the order you choose, an episode's own score if you prefer it, smarter title matching, VTT and more subtitle formats in eight colours, and subtitle search in over 100 languages.
Streams that drop out reopen where they stopped, slow hosts pause less often, files with padding at the end play to the very end, and updates now open in your browser, on both engines.

# 4.2.0

A hotfix. Eight things reported from real use since 4.1.0, and every fault found
while tracing them. Nothing was removed, and one thing was added — posters in
Recent, off unless switched on. What looks different is the timeline behind a
lock, the Recent list lined up with the folders, and one label in quick settings.

Every fix was made for **both engines and both input methods** — Media3 and
mpv, finger and remote. The worst of them were reproduced on a phone running
4.1.0 first and shown gone on 4.2.0, and every fix has a check on the phone that
passes on 4.2.0.

## The headline

**A stream no longer jumps to a place you tapped by accident.** On mpv, a tap
near the end of an online stream while the server was busy, then a tap back,
could leave the film stuck, and later jumping to that far point every time it
passed the same moment. The reconnect after the tap back failed, the connection
quietly carried on from the far point, and that data was stored straight after
the part being watched. mpv now checks where every seek actually lands, and a
wrong landing is never played: the film waits at the place you asked for, with
the spinner, and asks again until the server answers. A join that does not
belong is caught even when it arrives after the stream has stalled. On Media3
the same tap could leave the film stuck for minutes, reading the whole file
through from somewhere else, or stopped until it was closed; both are now
noticed and the player rebuilt once at the last place actually played.

**A film from another app behaves the same when it is opened again from
Recents.** Its shape is remembered for the film, not for a link that changes
every time. Its subtitles, title and request headers are remembered with it.
Headers sent as whole `Name: value` strings are read correctly, and so are values
with commas in them.

**Picture-in-picture gives the picture back as it was.** On mpv, the video was
locked to the film's own size on the way into the small window and never
released, so on the way back the picture and the subtitles were stretched
across the screen.

## Fixed

* **The timeline behind a lock no longer sits on the subtitles.** Elapsed time
  is at the left, time left and the whole length are at the right, with a thin
  bar along the bottom edge, and the subtitles step up while it is showing.
* **The info card on mpv fits the picture**, not the whole screen.
* **A subtitle keeps its own name.** One that was not UTF-8 was re-encoded into
  a copy named after its row in the media library, so the picker listed a
  number, and the copy lost its extension, so a styled `.ass` was read as SRT.
* **Subtitle size and position move one step at a time.** On mpv the panel
  showed Media3's numbers, coming back from Settings loaded Media3's size, held
  presses sped up to five and ten a step, and the position was kept per video
  height. Each engine now keeps one size and one position of its own, and
  neither can run the text off the bottom of the screen.
* **mpv's subtitles are the same size as Media3's at the same number.** mpv
  worked to an old default font size and drew them at a little over half the
  size. A size you had set on mpv is moved once, on upgrade, to the number that
  looks the same.
* **A film from another app no longer stops when an older player screen
  closes.** The old screen released the shared player as it went, which by then
  was the new film's.
* **Double tap, Skip intro and chapter jumps land exactly.** After the first drag
  of the timeline, every later seek snapped to a keyframe, seconds from where it
  was aimed.
* **On mpv, dragging the timeline moves the picture**, rather than showing the
  first frame and nothing more until release.
* **Taps during a slow seek count on from where it is going**, not from an old
  position report.
* **Play at the end plays the film again, on both engines** — from the play
  button in the bar, OK on a remote, a headset or remote's play key, and the
  picture-in-picture window. On mpv nothing restarted a finished film; on
  Media3 only the centre button did.
* **A subtitle found beside a stream is shown on both engines.** On mpv it never
  arrived.
* **A subtitle you download takes over from the one showing.** One with the same
  name as a subtitle already loaded -- the same release from two sources, or
  the same one twice -- left the old one playing, on both engines. One loaded
  from the device was added on Media3 and never switched on.
* **OpenSubtitles downloads use your account.** The username and password asked
  for at setup were never sent, so every download was anonymous: 5 a day
  instead of 20. When the day's downloads run out it now says so, and when they
  come back, rather than "That subtitle could not be downloaded".
* **Loading a subtitle from the device no longer reopens the film.** On mpv it
  could start again from the beginning, and both engines opened the file twice.
  The film now waits while you pick, and the subtitle is added the way a
  downloaded one is: on mpv without a pause, on Media3 at the same moment.
* **The next film is the next film.** After Next, or a shared link, the next
  film kept the last one's title, request headers and subtitle.
* **A stream error mid-film is treated as the stream's, not the engine's.** On a
  fixed engine any error offered to switch engines, which also kept the stream
  from being recovered.
* **Notification, lock-screen and headset controls survive a film being handed
  over** while another plays in the background.
* **mpv names the film in the notification, on the lock screen and in a
  television's "now playing"**, which were blank.
* **A launching app that sends its subtitles as a list of text no longer crashes
  the player.**
* **A film with sound but no picture is noticed.** Usually Dolby Vision
  profile 5 on a device without a Dolby Vision decoder, or a decoder that
  claims a video it cannot draw: it played the sound over a black screen for as
  long as anybody sat there. After five seconds of the film actually playing
  with nothing drawn, Auto moves to the other engine, and with an engine chosen
  the other one is offered. Profile 8 plays its HDR picture as before.
* **Dialogs on a remote open with their main button chosen,** so OK presses it.
  The focus was being handed to the panel the buttons sit in, and OK pressed
  nothing until an arrow had been pressed first.
* **Skip intro and credits keeps working for the whole film.** Anything that
  rebuilt the player — coming back to the app, a stream error, a subtitle
  attached, a change of engine — stopped the skip button for good, until the
  switch was turned off and on again. Two lookups for the same film could also
  answer in the wrong order and leave nothing to skip, and credits that run to
  the end were dropped when the film's length was not known yet.
* **On a remote, the skip button gets the focus** when it appears under the
  controls a film opens with, so OK skips the intro rather than pausing.
* **Recent keeps the file's real name.** Opening an entry again wrote it afresh
  under the identifier on the end of its link, so an expired link turned
  "Batman.2005.1080p.mkv" into "8787887" for good. The file name — from the
  server, or from the link itself — is kept once known, a launcher's title
  stands in only until it is, and the film's title from the info card is never
  put there. A film that played stays listed even if opening it again fails.
* **Recent lines up with the folders** below it.

## New

* **Settings → Home screen → Film posters in Recent**, off by default. A film
  watched with the info card naming it — or chosen by hand on the card — shows
  that film's poster beside its file name.

## Changed

* **Quick settings → "Skip intros and credits"** no longer says *experimental*;
  the settings screen and the readme still do.

# 4.1.0

Eight things reported from real use, fixed — and the two that were owed from
last month. Nothing was removed, and nothing about how a film reaches the player
has changed.

Every fix below was made for **both engines and both input methods** — Media3
and mpv, finger and remote — because that is the rule this project has worked to
since 3.0.

## The headline

**Three faults that only appeared while a subtitle was loading, and were one
fault underneath.** Attaching a subtitle rebuilds the file and reads it again,
and three separate things fell out of that: the film jumped back to a position
minutes old and refused to stay where it was dragged, the aspect-ratio button
stopped doing anything at all, and a newly loaded subtitle did nothing while the
previous one stayed on screen. All three are gone, and the cause is fixed rather
than each symptom.

**The app opens where you told it to.** *Start on → Home screen* was only ever
read when the folder list was being created from nothing, so every other way
back into the app — returning to it after a while, or anything that reached the
player directly — carried straight on with the last film instead. Power saving
made it happen more often on some devices rather than causing it.

**The licences are in the app.** The full text of all nine, under
**Settings → Licences**. A licence attached to a release only reaches somebody
who downloaded it from that page; these travel inside the APK wherever it goes.

## Fixed

* **Volume moves one step at a time.** A device offers a fixed number of volume
  steps — usually fifteen — so the swipe could only ever read 0, 7, 13, 20 and
  upwards, jumping in sevens while brightness beside it moved one at a time. The
  swipe now has its own scale of a hundred, with the engine making up the
  difference inside each of the device's own steps. The hardware keys are
  deliberately unchanged: those should agree with the panel the system shows.
* **The film stays where it is dragged to.** A source failing to load released
  the player without writing the position down, so the next one started from
  whatever had last been saved — often minutes behind.
* **The aspect-ratio button works after a subtitle loads.** It read the shape of
  the picture at the moment it was pressed, which during a rebuild is nothing at
  all, and wrote that nothing into the frame.
* **A newly loaded subtitle is the one that shows.** The choice was matched by
  name, and when the name did not match it gave up silently and left the
  previous subtitle selected. It now falls back to position in the list. Picking
  *None* once also stopped every subtitle loaded afterwards from being chosen,
  for the life of the player.
* **The introduction no longer fires over a playing film.** The two pointers
  shown on a first run were written when the player was the only screen; with a
  folder list in front of it they appeared over a film already playing, drew
  themselves cut off, and the first pointed at a button that is no longer how
  anybody starts.

## New

* **The buttons go where you want them.** *Settings → Reorder the buttons* lists
  the nine along the bottom of the player, top of the list being the leftmost.
  Arrows rather than dragging, because dragging does not exist on a remote, and
  a tick beside each to hide the ones you never use. The gear cannot be hidden,
  since it is the way back. Rotate, picture-in-picture and the loop button are
  listed even where this device does not show them, greyed and with the reason,
  so their place can be chosen in advance.
* **The timeline behind a lock.** *Settings → Timeline while locked*, off by
  default. With it on, tapping a locked screen shows how far through you are —
  played, left and the whole length — beside the padlock. The bar cannot be
  dragged: a lock that can be scrubbed by a pocket is not a lock.
* **Licences, in full, inside the app** — Settings → Licences.
* **An introduction worth reading** — four cards on the folder list, covering
  the things that cannot be discovered by looking: gestures, long presses, and
  the free key that turns the rest on. Back, Skip and Next, and
  **Settings → Show the introduction again** brings it back.
* **The controls decide how long to stay.** Three to thirty seconds, where it
  was fixed and not offered at all. The number is how long they are actually on
  screen: Media3 spends a further two and a quarter seconds fading them out
  once the time is up, and that is now taken off the front rather than added to
  the end, so fifteen seconds means fifteen rather than something closer to
  eighteen.
* **Double-tap seek starts at three seconds**, in steps of one, up to thirty. It
  was five to sixty in steps of five, so three and seven were not reachable.
* **The info card can wait up to a minute** before appearing, where fifteen
  seconds was the most it would take.
* **A hint where it is needed.** The empty folder list now says that the list
  comes from Android's own index of media, and points at *Settings → File
  access* for a folder that is missing from it.
* **Two APKs with fixed names** on every release —
  `just-player-pro-arm64-v8a.apk` and `just-player-pro-armeabi-v7a.apk` — so a
  download link, or a Downloader code on a television, keeps working from one
  release to the next.

## Changed

* **Quick settings → "Customise subtitles…"**, which is what it opens. It read
  *Subtitle*, which said nothing, while every row beside it is named for what it
  does.
* **Locking is the padlock.** Holding two fingers on the picture is no longer
  described anywhere, having proved unreliable. The padlock in the controls
  locks and unlocks, and holding OK does it on a remote.

# 4.0.0

Sixteen things the application could not do before, the bugs found while proving
each one works, and a screen to open all of them from.

Nothing was removed. If 3.0 did it, 4.0 still does it — the player is unchanged
behind the new screen, and every file that reaches it from another application
reaches it exactly as before.

Every feature below was built for **both engines and both input methods** —
Media3 and mpv, finger and remote — because that is the rule this project has
worked to since 3.0.

## The headline

**A home screen.** There was one way in and it was a file picker: *Play from →
Local file*, then whatever Android felt like showing you. Opening the
application now lands on the folders that actually hold videos, each with how
many and how much, and one press gets into them. What you were last watching is
at the top, the folders you use can be starred to the top, and there is a
search field for the times you know the name and not the folder.

It is where the application opens, on a fresh install and on an upgrade alike.
**Settings → Home screen → Start on → Last video** puts the old behaviour back.

**A way out of the player.** An arrow in the top left, beside the title. It does
what leaving does: back to the home screen when the film was picked there, back
to Stremio when Stremio handed it over. Nothing is remembered or guessed at to
manage that — the task stack already knows, and the arrow simply leaves.

**And a way on.** Next and previous, either side of play/pause, stepping through
the folder the film came out of — so a series is watched by pressing one button
at the end of each episode instead of going back to find the next one.

## New

* **The home screen** — a folder list, not a library: no scan to wait for and no
  database. It reads what Android already knows about and groups it, which is
  why it appears at once even on a box that struggles to draw a list at all.
* **Favourites** — a star on every folder row keeps the ones you use at the top.
  It is a button rather than a long press, so a remote reaches it by moving
  right rather than by holding something down and hoping, and the star follows
  the folder to wherever it has just moved so your place is not lost.
  Favourites travel with an export.
* **Search** by file name, across everything on the device, filtered as you
  type. The folder it is in is shown beside each result, because two files of
  the same name in two folders are otherwise one row repeated.
* **Sort, either way round** — folders by name, size, number of videos or date;
  files by name, date, size or length; and each order names its own two
  directions rather than offering "ascending" and leaving you to work out what
  that means for size. Remembered, and in the backup.
* **Next and previous**, either side of play/pause. They step through the folder
  the film was opened from, in the order that folder was being shown in — sorted
  newest first and started from the top, *next* means the second newest, not
  whatever comes next alphabetically. Whichever end you are at, the button for
  the direction there is nothing in is not drawn rather than drawn dead, and a
  film that belongs to no folder — an address, a search result, one another
  application sent over — has neither. The headphone and steering-wheel keys
  work too, and when the film's synopsis is on screen the two buttons move down
  beside the clock so the card is not covering them.
* **Play the next file automatically** *(off by default)*, under Settings →
  Playback. When a film ends the next one in the same folder starts. A sleep
  timer set to stop at the end of the film still stops there: it was set
  deliberately, for tonight, and this is a standing preference.
* **A frame from every file on the device**, beside its name in a folder and in
  search results. Taken from the media store where it already has one and
  decoded where it does not, on three threads at the lowest priority the system
  offers — so a folder fills in quickly without ever taking a core the film
  wants. Held in memory and never fetched twice; nothing is decoded for a row
  that has scrolled away, and nothing at all for an address on the internet.
* **Folders that share a name say where they are.** A phone with two WhatsApp
  accounts has five directories called "WhatsApp Video", four of them under a
  folder called "Media" — so the parent tells you nothing. Each one now carries
  the least of its path that tells it apart from the others.
* **An address button** on the home screen, opening the same box the player's
  *Play from → URL* has always used. It matters most on a television box, where
  the media store is often close to empty and everything arrives over a network.
* **The player's own Open button leads here too.** *Play from → Local file* used
  to hand you Android's document picker, which is adequate with a finger, poor
  with a remote, and has never known which of your folders hold films. It now
  opens the same folder list, with the same search and the same sort. **File
  access** still decides, and it starts on its new *Home browser* setting;
  *Auto*, *Storage Access Framework*, *MediaStore* and *Legacy* are all still
  there and are exactly what they were. *Auto* now means the folder list as
  well, except on a television box below Android 11 — the media store on those
  is frequently empty, and only a browser that reads the disk directly finds
  anything at all.
* **The back arrow in the player**, reachable by finger and by remote.
* **Start on** — *Home screen* or *Last video*, in Settings under Home screen.
* **Ask before resuming** now works over the home screen too, so the offer to
  carry on with the last file is still there and can still be switched off. It
  no longer offers a file it cannot name — a deleted one used to come back as a
  row of digits.
* **The accent colour applies at once**, on the home screen as it already did on
  the player and in settings. The loop button does too, where it used to say
  "needs a restart" and mean it.
* **A local file shows the whole bar as held.** Nothing is being fetched, so the
  band that says how much is here is the whole of it rather than creeping along
  a little way ahead of the picture as though it were still downloading.
* **The update check answers in a box**, saying which version you have and which
  is published, rather than a toast that slides away behind your finger. Where
  there is a newer one it offers the right build for this device, the page, or
  nothing at all.

## Fixed along the way

* **A film another application sent is the one offered to resume.** Watch
  something through Stremio or Nuvio, come back to Just Player Pro, and it
  offered the last film *you* had opened here — a different film entirely, from
  whenever you last used the home screen. The player kept two records of where
  it was up to, one for films it opened itself and one to hand back to whoever
  had sent a film over, and only the first was ever consulted. It now writes
  both, so the number the sender gets back is untouched and the film still turns
  up here, at the minute you left it.
* **The last video is offered by its real name.** A film handed over by Stremio
  or Nuvio arrives as a link ending in an identifier, and the launcher sends the
  real name along beside it — which the player put across the top of the screen
  and then threw away. *Play last video?* offered
  `713424c6-f0b8-4baf-a82a-804b21916c8b`, and the recent list was a column of
  those. The name on the title bar is now the name that is kept. Identifying the
  film can still fill in a name where nothing else knows one, but it no longer
  replaces one: it answers with the name of the programme, and "Silo" is not an
  answer to which episode you were watching.
* **The two engines agree about resuming.** A half-watched film opened from a
  list came up on its last frame under Media3 and carried straight on under
  mpv — the same row, the same file, the same device. The libraries differ:
  Media3 builds a player paused and mpv builds one playing, and the player had
  never said which it wanted. It says so now, and both play. Choosing a film is
  asking to watch it; the place it resumes from is still exactly where you left
  it. This applies wherever a film is opened — a folder row, *play the last
  video?*, next and previous, and a film another application sends.
* **A film watched to the end starts again from the beginning.** It used to be
  remembered as sitting on its last frame, so opening it showed a still and a
  play button rather than a film. With *play the next file automatically* turned
  on it was worse: every already-watched file in the folder ended the instant it
  loaded, so one ending walked through the folder at speed until it reached
  something nobody had finished.
* **Play, previous and next sit on the middle of the screen.** They were a
  single centred row, and the delete button held its place at the left of that
  row even while invisible — so with previous and next both showing, the whole
  group sat a button's width right of centre. In landscape the picture either
  side hid it; in portrait it looked like the controls had slipped. The row is
  two equal halves either side of the play button now, so the play button cannot
  move whatever else is on show.
* **Every button in the bottom bar is reachable in portrait.** Eight buttons at
  the smallest size a finger can be asked to hit is wider than an upright phone
  has left once the clock has had its share, so four of them — settings and the
  padlock among them — were cut off the end of the screen with nothing to say
  they were there. The strip scrolls now, with a fading edge to say so. Nothing
  changes in landscape, where all eight fit.
* **The controls leave the same room at both ends.** A phone with a camera cut
  into one edge reports that edge as out of bounds and the other as free, and
  the player did as it was told: in landscape the seek bar started a camera's
  width in from one side and ran flush to the other, the back arrow sat away
  from the corner, and the button row stopped short. Correct, and it reads as a
  fault. Both ends now take the larger of whatever has to be avoided at either —
  a camera, a navigation bar that moves to the side in landscape, the curve of a
  waterfall screen — so nothing sits under an obstruction and nothing is
  lopsided, whichever way the phone is turned. Where there is nothing to avoid,
  which is portrait on most phones and every television, the number is zero and
  nothing moves. The picture itself is not inset: it still fills the screen. The
  band behind the status bar is full width too, rather than stopping short of a
  navigation bar and leaving the clock on bare picture at one corner.
* **The subtitle results are kept while the file is open.** Several releases of
  the same film sit in that list and only the name tells them apart — so picking
  the wrong one is normal. Getting back to the list meant identifying the film
  again and asking every source again: two dialogs and a network round trip to
  undo one tap. Pressing *Search online subtitles…* a second time now shows the
  list that is already in hand, with *Search again* still at the top of it for
  when the film itself was wrong.
* **The series pickers have a way back.** Identifying an episode is three
  questions deep — which programme, which season, which episode — and answering
  one of them wrongly used to mean cancelling out to the film and typing the
  title again, because Cancel was the only thing on offer. There is a *Back*
  button on the season and episode lists, and it costs nothing: the lists are
  already in hand by then.
* **Settings knows where it was opened from.** Its up arrow named the player as
  its parent, which was the only possible answer while the player was the only
  other screen. From the home screen it would have started a player nobody asked
  for.

## What changed underneath, and why it is worth testing

The player's launch mode changed from `singleTask` to `singleTop`. `singleTask`
pulled every launch into this application's own task, which was invisible while
the player was the only screen — with a home screen underneath it, a film sent
over from another application would have landed on top of the home screen and
Back would have gone to the folder list instead of back to the sender.

`singleTask` also guaranteed there was only ever one player. That guarantee is
now made explicitly in the player itself rather than by the manifest, because
one case genuinely broke without it: with *keep playing the sound* switched on,
a film started here goes on playing after its window is gone, and a second film
arriving from elsewhere would have played over the top of it.

## Known limits

* The home screen lists what Android's media store knows about. Folders with a
  `.nomedia` file in them are not in it. Reaching those needs *All files
  access*, which is the most heavily restricted permission on the platform, and
  this application does not ask for it — those files still play through *Play
  from → Local file*.
* Thumbnails are for files, not folders. A frame per file is cheap when the
  media store already has one and is only ever taken once; a frame per folder
  would mean decoding one on the very first screen, before anything has been
  asked for. Files on the device only — fetching a film over a connection to
  look at one picture of it is not a trade worth making.
* The home screen needs permission to see videos. Without it the screen says so
  and offers to ask again; the player itself is unaffected and opens files one
  at a time as it always has.
* The delete button that appears as a film ends belongs to files the player has
  write access to — one opened through *Storage Access Framework*, or a plain
  path. A file opened from the home screen arrives through the media store,
  which grants no such thing, so the button stays away.

## Which APK

One per architecture, plus a universal one that contains all four and is about
four times the size. Almost every phone, tablet and television made since 2017
is **arm64-v8a**. If in doubt, take the universal one.

---

# 3.0.0

Twelve things that were asked for, the bugs found while proving each one works,
and a licence that finally says what this project actually wants.

Nothing was removed. If 2.0 did it, 3.0 still does it.

Every feature below was tested on a device **on both engines and under both
input methods** — finger and remote — before it shipped. Where that is not true
of something, it says so.

## The headline

**The player stops interrupting itself.** Three separate things used to throw
the film away and open it again: nudging the subtitle delay by a tenth of a
second, walking into the settings screen and back, and changing the audio delay
in either direction. On a local file that is a stutter. On a stream it is a
spinner, a stall, and the film starting over — for a setting that needed none of
it. All three are gone, and the places where a reopen is genuinely unavoidable
now say so in the row that causes it.

**Sound you can move, and sound that keeps going.** An audio delay on both
engines, ±5 seconds either way, remembered per file — and, if you ask for it, a
player that carries on playing when the screen goes off or the app is put away.

## New

* **Audio delay** — ±5 s either way, per file, holding an arrow to move it
  quickly. mpv has such a property; Media3 has nothing of the kind, so the delay
  is applied to the clock the audio renderer reports, which is the clock the
  picture follows. It is reachable from the audio button as well as the quick
  panel, because that is where somebody fixing the sound will look for it.
* **Subtitle delay in the quick panel too**, beside the audio delay, still in the
  subtitle panel where it has always been, and the two never disagree.
* **Playback speed per file** — a documentary left at 1.25× opens at 1.25× next
  time, however many films at normal speed came in between.
* **Keep playing the sound** *(off by default)* — the screen can go off, or the
  player be put away, and the sound carries on. Picture-in-picture still wins on
  Home when that is switched on.
* **Preview while seeking** *(on by default)* — dragging the bar shows the frame
  you are heading for. Files on the device only: doing it over a connection
  would mean fetching the film a second time to look at pictures of it.
* **A warning before a file stalls the device.** A 4K file on hardware that
  cannot manage it does not fail — it plays the sound, never shows a picture, and
  has to be killed from the recents list. The decoders are now measured against
  what is about to play, and a file beyond them offers *play anyway*, *try the
  other engine* where the other engine has a real chance, or *close*. Asked once
  per file, with a *do not warn me again*, and a switch in settings to bring the
  warnings back.
* **Network speed on the top line** — `1280×720 · H.264 · 25 fps · AAC · mpv ·
  109 KB/s` — counted from the bytes that actually arrive rather than from a
  bandwidth estimate, which goes on claiming a number long after the downloading
  has stopped. Streams only; a file on the device is given none.
* **Export and import** — settings, keys and addons, history, and the per-file
  delays and speeds, written to one file through the system picker. The export
  asks which parts to include, so a file can be handed to somebody else without
  your keys in it; the import takes whatever the file holds. Folder permissions
  belong to one installation and cannot travel, and the dialog says so rather
  than failing quietly later.
* **Open a subtitle you already have** — a row in the subtitle picker, rather
  than a long press nobody finds.
* **Any number of folders the player may read.** There was one, and granting a
  second silently replaced the first — so a library split across internal storage
  and a card could never work: whichever half was granted second was the only
  half searched for the next episode or a subtitle sitting beside the film.
* **A delay that moves as fast as you need it to.** Holding the arrow
  accelerates: ten seconds is about a second and a half of holding rather than a
  hundred presses. Both delays, both engines, finger or remote.
* **A green tick against every key that is set.** A key is never shown back once
  entered, so the screen used to look identical whether one had been typed in or
  never had.
* **Settings say which of them reopen the file.** Five do — engine, buffering,
  decoder priority, tunneling, Dolby Vision mapping — because they are decided
  when the player is built. Each of those rows says so now. Everything else
  applies to the film already playing.

## Fixed along the way

* **A downloaded subtitle was listed as a row of digits.** You picked
  `Inception.2010.1080p.BluRay.DTS.x264-CtrlHD` and the picker showed
  `1000161164`. The release name was filed under the address the file arrived at
  — and every subtitle is rewritten as UTF-8 on the way in, which gives it a
  different address, so the name was never found again and the last part of the
  new address was shown instead. The name follows the file now.
* **On mpv, a subtitle that would not load said nothing at all.** Media3 reports
  a load failure; mpv's `sub-add` reports nothing a caller can read, so a file it
  could not open — no permission, a dead link, a format it will not parse — left
  the picker looking exactly as though nothing had been asked. It now counts the
  track list either side of the command and says the same sentence the other
  engine says.
* **On mpv, changing the speed did nothing for about twelve seconds.** The
  property took the new value immediately and the sound went on at the old one:
  mpv rebuilds its audio chain only at a playback restart, and set from a panel
  that pauses the film to show itself, that restart could be a long way off. A
  zero-length seek is a restart that does not move.
* **A remembered subtitle delay was restored on one engine only.** It was kept
  per file and put back on Media3; on mpv the file opened at zero every time.
* **The buffering spinner vanished with the controls.** The moment you most want
  to know the film is still loading is exactly the moment you have pressed Back
  to get the furniture out of the way.
* **Leaving settings restarted the film.** It is held at the frame it was on now
  — paused for the trip if it was playing, left alone if it was not — and only
  the five that cannot be applied to a running player reopen anything.
* **The subtitle and audio language order used to arrive by accident**, carried
  in on that restart. It is handed to the track selector directly, so it applies
  without reopening anything.

## Licence

**Just Player Pro is now under the GNU General Public License v3.0.** It was
previously the Unlicense, inherited from upstream, which granted everyone the
right to take it, close it and sell it without so much as a mention — not
something anybody had decided on purpose.

Nothing about using the app changes. What changes is what a fork owes: the code
can be changed and rebuilt for whatever you need, and a version handed to
somebody else has to come with its source under the same terms, so the next
person gets what you got.

* Parts inherited from [Just Player](https://github.com/moneytoo/Player) remain
  available from upstream under the Unlicense. The work done here is GPL.
* The name and the logo are not covered by the licence — fork the code and give
  the fork its own name and icon, so people can tell which one they installed.
* **THIRD-PARTY-NOTICES.md** now lists every bundled component, its licence and
  where its source can be had. The app ships mpv, FFmpeg, libass and libplacebo
  as native libraries, all LGPL, and carried no licence text for any of them
  before this release.

Releases are signed with one key, and its fingerprint is published in the README,
so any build claiming to be this one can be checked with `apksigner`.

## Known limits

* On mpv, 2× on 1080p60 film asks for 120 frames a second of decoding, which
  ordinary phone hardware cannot do — playback runs at whatever it manages. At 30
  fps it reaches 2× exactly. Media3 drops frames instead and keeps the clock.
* The Media3 audio delay costs a moment of catching up after a seek: the picture
  and the sound start a seek together, so one of them has to move. mpv avoids
  this by seeking the two streams to different places, which a Media3 media
  source cannot do.
* Seek previews are decoded from the file and need a container that can be
  indexed — mp4 and mkv are fine, a raw transport stream often is not.
* Keeping the sound going has no foreground service behind it, so Android may
  reclaim the app under memory pressure during a long screen-off listen.

## Which APK

One per architecture, plus a universal one that contains all four and is about
four times the size. Almost every phone, tablet and television made since 2017
is **arm64-v8a**. If in doubt, take the universal one.

---

# 2.0.0

A year's worth of things I kept meaning to fix, plus the parts of the other
Just Player and mpv forks that were worth having.

Nothing was removed. If 1.0 did it, 2.0 still does it.

## The headline

**The same player whichever way you are driving it.** A pile of behaviour used
to be switched on by asking whether the device was a television, when what it
actually depended on was whether a key had been pressed rather than a finger.
Holding the frame button to zoom, keys reaching the player at all, back closing
the controls, lifting the lock, whether the settings button was live before a
file was open — all of it was television-only, so a phone with a remote plugged
into it got the wrong answer, and so did a television with a touchscreen. They
are unconditional now. What is left of the television test is the handful of
things a television genuinely cannot do: it has no rotation, no day-and-night
setting, no document picker, and it reports a headphone unplug that never
happened.

**The same player whichever engine is playing.** Several differences that had
been there since the second engine was added are gone: mpv was told which
subtitle language to prefer and Media3 was not; a drag on the seek bar finished
in a different place on each; a subtitle handed over by another app was listed
on both and switched on by one; mpv reported almost nothing about a track while
Media3 reported everything.

## Fixed along the way

* **Every HLS stream died the moment it started, on the Media3 engine.** The
  player opened, showed the title, and sat at 00:00 — no error, no dialog,
  nothing to say the stream had gone. ExoPlayer here is a patched build kept in
  the repository; the rest of Media3 comes from Maven, and the two had drifted
  a version apart, so `HlsMediaSource` called a method that no longer existed
  and the playback thread was killed by `NoSuchMethodError`. DASH and
  SmoothStreaming were broken in the same way by different missing methods.
  They are back in step, and a test now reads every Media3 module and checks
  each call it makes into the others is really there — the answer costs a
  second at build time instead of a black screen at midnight.
* **On the mpv engine, a file that would not open said nothing at all.** No
  error, no dialog, no message — the player opened, showed the name, and sat at
  00:00 for as long as you left it. An expired debrid link, a dead host, a 403,
  a file it had no permission to read: every one of them looked exactly like a
  file that was merely slow. It now says so, and says which: a refused request
  reads "The server refused the request. A link from a debrid service may have
  expired", a host that cannot be reached says that instead.
* **The quick panel could not be driven with a remote.** It opened with the
  focus nowhere at all: the rows are laid out a frame after the panel appears,
  the one attempt to focus them came before that and was dropped, and so every
  arrow press afterwards went nowhere. Back was the only way out. It waits for
  the rows now, on both panels.
* **The mpv engine could not open an https address at all.** It does its own
  TLS and knows nothing of Android's trust store, so every stream over https —
  which today is every stream — failed the handshake and then went looking for
  youtube-dl, which is not on a phone either. What you saw was a stream that
  never started, on one engine, with no reason given. It is given the device's
  own certificates now.
* **An HLS link with its own mime type was refused.** A browser, Stremio or
  anything else that sets a type sends `application/x-mpegURL`; the app claimed
  only `video/*` and so was not offered at all. The `.m3u8` path patterns only
  ever helped when nobody set a type.
* **A subtitle handed over as a file path went missing without a word.** Under
  scoped storage a `.srt` on shared storage is not a media file, so mpv said
  "Permission denied" and Media3 listed a track with nothing in it. A copy is
  taken through the content resolver, which honours whatever the intent granted.
* **Sidecar subtitles never reached mpv at all.** They were added immediately
  after `loadfile`, which only asks for the file — it is opened later, and the
  track list is built then, so the addition applied to nothing.

* **The app no longer disappears mid-film.** A brace written the way desktop
  Java accepts and Android does not meant the release-name parser failed to
  load the first time anything touched it — which is as a file opens, on the
  thread that works out what you are watching. The process died with nothing
  said. That one bug accounts for the player vanishing, for subtitles that were
  there a second ago and then were not, and for Change title closing
  everything. Parsing a name can no longer throw, and a background thread can
  no longer take the app down with it.
* **The subtitle position slider does something on Media3.** It had no effect
  at all on any subtitle carrying its own placement.
* **Subtitles stay on the picture** on both engines instead of sliding into the
  letterbox and being drawn on black, or off the frame entirely.
* **The theme colour list shows colours**, once, rather than a list of names
  with the colours hiding behind it.
* **The clock no longer sits on top of the title.**
* **Locking has its own control again**, so the plain hold can be double speed
  without one of them losing out.
* **The update check says which of the three things happened**: newer build,
  nothing newer, or could not ask. And it names the version it found.
* **The setup page tests addons**, not only keys, and probes one before saving
  it rather than taking the URL at its word.

## Playback

* **Video quality.** A stream served as a ladder of bitrates, or a file with
  more than one video track, now gets a list with Auto at the top.
* **Ten scaling modes, each with its own icon** — Default, Crop, Stretch, then
  16:9, 4:3, 16:10, 2:1, 2.35:1, 2.39:1 and 5:4, stepped through from the frame
  button with free zoom on a long press, on any device. There were three icons
  before, chosen from the resize mode, so all seven forced ratios showed the
  same picture: the button told you it was doing something to the shape but
  never which.

  Default is the film's own shape, and a ratio forced on one film belongs to
  that film. It used to be kept for the app as a whole, so squeezing one badly
  authored file into 2.35 left every film afterwards squeezed into 2.35, and the
  only way back was to press the button round the whole cycle.

  Two ways it drew the wrong shape are gone with it. Coming back from the
  settings screen restored the picture from the saved resize mode, which
  describes only the first three steps, so the step said 4:3 while the picture
  said something else and every press after that moved on from a position that
  was not the one on screen. And a forced ratio works by telling the frame what
  shape to be, which nothing ever told it to stop doing — so coming back round
  to Default, Crop or Stretch left the frame still drawing the last ratio forced
  on it, until the player was reopened.
* **Landscape, portrait or auto-rotate** — three plain choices in place of
  "video orientation" and "device orientation", which describe how the player
  decides rather than what you get. The choice survives closing the app now,
  too: it was written by number and read back by position in the list, and the
  two stopped matching when a third mode was added in the middle, so picking
  auto-rotate saved a 3 and came back as whatever happened to be fourth.
* **Live streams play** — HLS live, HLS on demand and DASH, on Media3, on mpv
  and on Auto. The crash above was every one of them.
* **Sleep timer**, by minutes or at the end of the file, fading out over the
  last thirty seconds instead of cutting.
* **Hold the picture for double speed.** One gesture used to have to be both
  that and the lock.
* **A clock on screen** while the controls are up.
* **Volume keys can change the film** rather than the ringtone.
* **The arrows seek by the step set in Settings**, not a fixed ten seconds.
* **Seeks land in the same place on both engines.** Media3 snaps to the nearest
  keyframe while dragging, because landing exactly costs a decode of everything
  since the last keyframe; mpv was exact. It is told the same thing now.
* **mpv runs cooler.** It was asking for `auto-safe` hardware decoding, whose
  only method here hauls every decoded frame back through main memory before
  handing it to the GPU. It asks for the zero-copy path first now, with the
  copying one and software decoding behind it, so nothing that played stops
  playing. Measured on the same 1080p film, on the same device, over the same
  seven minutes.

## Subtitles and languages

* **Subtitles handed over by another app are kept.** Stremio, Nuvio and the rest
  each pass them in a slightly different shape — an
  array of Uri, a list of Uri, an array of plain strings, a list of strings, or
  one on its own. Only the first was being read, so a subtitle sent by one app
  arrived and one sent by the next was dropped without a word. All of them are
  read now, along with the several spellings of the name and language keys.
  The one the launcher asked to have on is switched on under both engines, and
  carries its name and language into the picker.
* **A language order, not a single language.** `jpn, eng, spa`, and the first
  one the file actually has is the one that opens. One list for audio, one for
  subtitles, both read by both engines.
* **Media3 honours the subtitle language too.** It never had, so the same file
  opened with subtitles on one engine and without them on the other.
* **It asks which film before it searches.** Turning "Search subtitles
  automatically" off says: do not go and find subtitles without me. Pressing the
  button then went straight to a search anyway, because the film had been
  identified as it opened and the answer was sitting there — so there was no way
  to say which film you wanted subtitles for. The box comes up every time now,
  and **Search again…** sits at the top of the results, because a dialog button
  at the bottom is not where anybody looks when the list is plainly for the
  wrong film.
* **It says so when a subtitle will not load.** ExoPlayer disables the renderer
  internally and the track list goes on reporting the track as selected and
  supported, which is why the picker said "Playing now" over a blank screen.

## Skipping intros and credits

* **Chapters first, databases second.** A file whose chapters name an intro or
  the credits has told you exactly where they are, at the right timings for the
  cut you actually have — read from mpv directly, and parsed out of the Matroska
  container for Media3, which has no chapter API of its own. Only when there are
  none does it ask the internet. Which also means a file full of perfectly good
  chapter marks no longer has to be identified online before it will offer to
  skip anything.
* **Sources merged, not stacked.** Markers from chapters, IntroDB, TheIntroDB,
  SkipDB and AniSkip are clustered by overlap; the most corroborated cluster
  wins, ties break by source reliability, and precise bounds beat placeholder
  ones.
* **The button comes back if you seek into the segment again**, which is the
  moment you are most likely to want it — it used to strike a skipped segment
  off the list for good.
* **Undo lasts three seconds**, by the clock. It was eight seconds of playback,
  which is long enough that the button is still sitting there well after you
  have stopped thinking about it — and counting in playback time means a paused
  film never counts at all, so pausing just after a skip left the offer up for
  as long as you left it.

## Knowing what you are watching

* **Titles pulled out of links.** Query strings and tokens are dropped, the last
  path segment that looks like a name rather than an id is taken, and the
  percent-encoding is undone — twice, where a name has been through two
  services. What is left is parsed properly: brackets anywhere rather than only
  at the front, checksums, release groups, resolutions, codecs and sources come
  out; `S01E02`, `1x02`, `EP1089`, `Episode 12`, `Season 3` and the anime
  `Title - 08` form all go in, along with an episode title where there is one.
  Whatever the launching app called it wins over the address.
* **A second line under the title** — `3840×2160 · HEVC · HDR · E-AC-3 5.1 ·
  Media3` — built from the tracks the player settled on rather than from the
  file, which is the quickest way to notice a device quietly falling back to
  something lesser. It ends with the engine, which on Auto is the only way to
  know which one a file landed on.
* **Tracks described properly, identically on both engines.** Resolution,
  channel layout, codec, sample rate, bit rate, and whether a track is forced,
  for the hard of hearing, or an audio description. Two English soundtracks are
  no longer two identical rows.
* **The card shows the poster, not a frame from the episode.** A still is a
  frame out of the middle of the thing you are watching, which over a paused
  film reads as a second screenshot, and which for half the episodes ever made
  is a dark corridor.
* **A title chosen by hand stays chosen.** Identification reads the file name,
  which is a guess, and correcting it used to last only until the file was
  identified again — which happens on its own, from that same file name, and put
  the guess straight back. What you choose wins from now on, for that file,
  until you change it again.
* **One title, or two.** The card and the subtitle search share a title by
  default, so correcting either corrects both — they are both answers to "what
  is this?". Turned off, they are independent: the card can show one film while
  subtitles are searched for another.
* **How solid the card sits over the picture is a slider**, from nothing at all
  to opaque. Half transparent reads well over most films and badly over a few: a
  dark scene behind pale text, or a busy one behind the synopsis.
* **A second film handed over while the player is still open is the film that
  gets described.** Another app sending a video to a player already in memory
  left everything belonging to the one before it on screen — the title across
  the top, the poster and synopsis, the intro markers, even the subtitles its
  launcher had handed over. A different address playing, and the previous film
  described underneath it.

## Interface

* **Panels along the edge, not boxes in the middle.** The track lists and both
  settings panels slide in along the trailing edge at full height, all the same
  width, barely dimming the film — because what is being chosen is almost always
  a decision about what is on screen at that moment.
* **Errors in words**, with the details behind a button: shareable, or shown as
  a code a phone can scan when there is nothing on the device to share to.
* **Check for updates** in Settings. It asks the releases page and offers to
  fetch a newer build, preferring the one built for this device's architecture
  over the universal one. Never automatic; nothing reaches the network on its
  own.
* **While locked, the volume keys still work.** A lock is there to stop a pocket
  changing the film, and a pocket does not press volume buttons.
* **Ask for the info card** from the quick panel rather than waiting for a
  pause, and read the setting to find out what it does rather than turning it
  on to see.
* **Test keys and addons** from Settings, on demand.
* **An About row** with the version and a mark that opens the repository.
* **Copy link** in the quick panel, for the address of what is playing — which
  any other way means going back to whatever opened the player, and for a link
  handed over by another app that is often nowhere at all.
* **Two pointers on a first run**: where the files are, then where the key goes.
  Everything the player knows about a film comes from one free TMDB key that
  somebody has to paste in, and nothing said so — an empty info card and a
  subtitle search that finds nothing look like a broken player rather than an
  unfinished setup.
* **A remote can reach the second button on a row.** Right from "Show info card"
  lands on its search button, which a plain direction search never does: a
  direction search only offers views beyond the rectangle of the one that has
  the focus, and that button sits inside it.
* **OK presses what it has highlighted.** With the controls hidden the player
  handled every key itself and offered none of them to the view holding the
  focus — right for a player with nothing on it, wrong the moment something is.
  A highlighted skip button looked ready and paused the film instead. Back had
  the same trouble while a first-run pointer was up, and walked out of the
  player: from Android 13 it is not a key event at all, and the registration the
  activity already had never ran either.

## Which APK

One per architecture, plus a universal one that contains all four and is about
four times the size. Almost every phone, tablet and television made since 2017
is **arm64-v8a**. If in doubt, take the universal one.

## Thanks

The README names the three this leans on hardest. Here is the rest of it, so
every borrowing is written down beside what it gave:

* **[Just Player](https://github.com/moneytoo/Player)** by Marcel Dopita — the
  player core, the gesture controls, the file handling and the Android TV
  behaviour. The foundation, still.
* **[just-player-plus](https://github.com/wasky/just-player-plus)** by Michal
  Wolski — the subtitle settings panel, custom subtitle fonts, the Outline &
  shadow edge style, the Medium typeface, MicroDVD and MPL2 support, and the TV
  back-button behaviour.
* **[Morveus/just-player-plus](https://github.com/Morveus/just-player-plus)** —
  subtitle delay applied at render time, which is the reason negative delays
  move embedded MKV subtitles earlier rather than just shortening them.
* **[Just+ Player](https://github.com/just-plus-player/just-plus-player)** — the
  most feature-complete Just Player fork going, and worth a look in its own
  right.
* **[mpvNova](https://github.com/Laskco/mpvNova)** (MIT) — how a launcher's
  subtitles and start position are taken off an intent, and that a
  `content://` handed to a native player has to be turned into something it can
  actually open.
* **[mpvEx](https://github.com/marlboro-advance/mpvEx)** and
  **[mpvRex](https://github.com/sfsakhawat999/mpvRex)** (Apache 2.0) — the shape
  of a release-name parser, itself after
  [kahari-parser](https://github.com/GizmoH2o/kahari-parser); and the decoder
  fallback order that turned out to be the whole of the difference in battery
  and heat on the mpv engine here.
* **[mpvRx](https://github.com/Riteshp2001/mpvRx)** (AGPL, so read rather than
  used) — the several shapes a launching app can put subtitles in, all of which
  now get read. Nothing was copied from it; the idea is theirs and the code here
  is not.
