<div align="center">

<img src="docs/logo.png" width="128" alt="Just Player Pro">

# Just Player Pro

### Two engines · Two platforms · It plays anything you throw at it

Media3/ExoPlayer and a full build of mpv ship inside one app, and the player moves between them on
its own — so a file one cannot decode is handled by the other instead of failing. The same build is
driven by a finger on a phone or by a D-pad from across the room, and behaves the same either way.

[![Release](https://img.shields.io/github/v/release/Zain-Imam/just-player-pro?color=F4601E&style=flat-square)](https://github.com/Zain-Imam/just-player-pro/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Zain-Imam/just-player-pro/total?style=flat-square&color=F4601E&label=downloads)](https://github.com/Zain-Imam/just-player-pro/releases)
[![Android](https://img.shields.io/badge/Android-7.1%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#building)
[![Engines](https://img.shields.io/badge/engines-Media3%20%2B%20mpv-4C8BF5?style=flat-square)](#the-two-engines)
[![Platforms](https://img.shields.io/badge/platforms-touch%20%2B%20remote-2EA043?style=flat-square)](#two-platforms)
[![Decoders](https://img.shields.io/badge/mpv%20decoders-501-9C6ADE?style=flat-square)](#about-the-claim)
[![Licence](https://img.shields.io/badge/licence-GPL--3.0-8A8A8A?style=flat-square)](LICENSE)



https://github.com/user-attachments/assets/8c4cc597-23fa-4702-bf5a-f140599cddb4



<img src="docs/screenshots/01-touch-and-tv.jpg" alt="The same build on a television and on a phone: a paused film with its info card on the TV, the poster wall on the phone">

<table>
<tr>
<td width="33%"><img src="docs/screenshots/02-library.jpg" alt="Home and folder poster grids, with Online Recents search and poster progress"></td>
<td width="33%"><img src="docs/screenshots/09-appearance.jpg" alt="One frame in the Classic, Glass and Material You styles"></td>
<td width="33%"><img src="docs/screenshots/08-online-setup.jpg" alt="The poster wall on a TV and the setup form on a phone, with credential fields empty"></td>
</tr>
<tr>
<td width="33%"><img src="docs/screenshots/11-theme-and-colours.jpg" alt="The home screen in the dark and the light theme, the theme colour picker, and the home screen in green"></td>
<td width="33%"><img src="docs/screenshots/12-film-info-and-ratings.jpg" alt="A film's page with its scores and cast, the info card with the same scores, and the screen that orders the rating sites"></td>
<td width="33%"><img src="docs/screenshots/13-subtitle-style.jpg" alt="Subtitles in yellow over a film, with the subtitle panel open on its text colour"></td>
</tr>
<tr>
<td width="33%"><img src="docs/screenshots/16-websites.jpg" alt="A YouTube video playing with its Quality list open, and the Integrations page with YouTube and other sites ready"></td>
<td width="33%"><img src="docs/screenshots/21-network-servers.jpg" alt="Network servers with Discover DLNA servers and Add server, favourite files and folders, and a browsed DLNA folder"></td>
<td width="33%"><img src="docs/screenshots/24-tracking.jpg" alt="Sintel marked Watched beside the WeTrakr, Simkl and AniList connection options"></td>
</tr>
</table>

</div>

---

## New in 5.5.0

- Discover DLNA servers on your local network, search network folders, and save files or folders as favourites.
- Search your device library and Online Recents from Home. Turn on **Show poster progress** to see where you left off.
- Sync watched movies and episodes with WeTrakr, alongside Simkl and AniList.
- Export network connections, favourites and supported tracking accounts in a passphrase-protected backup.
- Try experimental Dolby Vision to HDR10+ conversion in Media3 on compatible displays. Enable it in **Settings → Advanced**.

<details>
<summary>5.5.0 screenshots</summary>

<table>
<tr>
<td width="33%"><img src="docs/screenshots/5.5.0/01-search-and-progress.png" alt="Home search results and poster progress"></td>
<td width="33%"><img src="docs/screenshots/5.5.0/02-network-servers-and-favourites.png" alt="Saved network servers and favourite folders"></td>
<td width="33%"><img src="docs/screenshots/5.5.0/03-dlna-browsing.png" alt="Browsing videos on a local DLNA server"></td>
</tr>
<tr>
<td width="33%"><img src="docs/screenshots/5.5.0/05-encrypted-backup.png" alt="Backup options for settings, network connections and tracking accounts"></td>
<td width="33%"><img src="docs/screenshots/5.5.0/06-wetrakr-tracking.png" alt="WeTrakr in the tracking settings"></td>
<td width="33%"><img src="docs/screenshots/5.5.0/07-home-display-settings.png" alt="Home display settings including poster progress"></td>
</tr>
</table>

</details>

[Full 5.5.0 release notes](docs/5.5.0-release-notes.md)

Built on [Just Player](https://github.com/moneytoo/Player) by Marcel Dopita, whose strengths are
kept intact: no ads, no tracking, barely any permissions, and playback that hands the bitstream
straight to the device's decoders.

It installs as a separate app (`app.justplayerpro.android`), so it can sit alongside any other
player you already use.

> Built from real use rather than from a roadmap: things land when they are worth shipping, and
> each one is tested on a device before it is released. There is no support desk behind it — issues
> and pull requests are read, and nothing is promised beyond that.

<details>
<summary>📸 More screenshots</summary>

### Playing a film

<img src="docs/screenshots/04-playback.jpg" alt="A film playing on a phone, with the details line under its title">
<img src="docs/screenshots/05-quick-settings.jpg" alt="The quick settings panel beside the picture">
<img src="docs/screenshots/19-film-details.jpg" alt="Film details beside a playing film: poster, date, genres, scores from five sites and the story">
<img src="docs/screenshots/20-look.jpg" alt="The Look panel stepping to the Glass style with the player redrawn behind it, and the info card shown live while its background is changed">
<img src="docs/screenshots/22-title-logo.jpg" alt="Sintel's title logo in the player, with the clock and battery shown in the second view">
<img src="docs/screenshots/14-controls.jpg" alt="Moving a button in Buttons and their order, the result, and a setting found by search">
<img src="docs/screenshots/18-screen-off.jpg" alt="The player's controls in the notification shade, with the film's picture, name and year">

### Titles and subtitles

<img src="docs/screenshots/06-info-and-subtitles.jpg" alt="An info card with the film's scores over a paused film, and subtitles found across several sources">
<img src="docs/screenshots/07-identify.jpg" alt="Picking which film a file is from a grid of posters, and changing it from the film's page">

### YouTube and other sites

<img src="docs/screenshots/16-websites.jpg" alt="A YouTube video playing with its Quality list open, and the Integrations page with YouTube and other sites ready">

### Finding and keeping things

<img src="docs/screenshots/03-search.jpg" alt="Searching Online Recents by filename, Film info, and the menu opened by holding a recent item">
<img src="docs/screenshots/15-folder-views.jpg" alt="One folder as a list, as a gallery and as cards">
<img src="docs/screenshots/23-home-sections.jpg" alt="Home section switches and display settings, including Show poster progress">
<img src="docs/screenshots/17-watched.jpg" alt="Recent with green ticks on watched films, and a film's page marked Watched with an Unwatch button">
<img src="docs/screenshots/10-backup-and-history.jpg" alt="Settings categories, protected backup options, and Settings in Arabic">

</details>

## 🔭 Overview

**Just Player Pro** plays the video files you already have — on a phone, a tablet or a
television — with no library to build, no account to make and no advertising.

It opens on what you played last and the folders that actually hold videos, as a list, a
gallery or cards, hands the bitstream straight to the device's decoders, and carries a second
engine for the files the first one cannot manage.
Where you want more than playback it will look a film up for its title, poster and
synopsis, search several sources for subtitles, skip past intros, play YouTube and other sites,
and keep track of what you have watched with Simkl, AniList or WeTrakr — each of those optional, and
none of it touching the network until you ask.

## ✨ Key features

| | Feature | What it does |
|---|---|---|
| ⚡ | **Two engines, one app** | Media3 hands the bitstream to the device's own decoders. A bundled mpv carries 501 of its own. On *Auto* the player starts on Media3 and moves to mpv for a file Media3 cannot take |
| 🌐 | **YouTube and 1,800 other sites** *(optional)* | Share a link from YouTube or a browser, or paste one. yt-dlp finds the video and either engine plays it, with a Quality button, audio only, the site's captions and playlists. A download in Settings → Integrations (about 13 MB, so the app itself stays small), kept up to date from yt-dlp's own releases |
| ☁️ | **Network servers** | Browse WebDAV, SMB, SFTP, FTP and DLNA from Home. Search folders, star favourites and pick up played files from Online Recents |
| 📺 | **Touch and remote, one build** | The same APK on a phone, a tablet and an Android TV. Every control a finger reaches, a D-pad reaches |
| 🏠 | **A home screen for your films** | What you played online and on the device, then the folders that hold videos, as a list, a gallery or cards. Search titles and filenames, pin a film, or show playback progress under its poster |
| 🎵 | **Music from your device** | Turn on Audio on Home to browse songs, including M4A. Start a song to play through its folder with Previous, Next and Shuffle |
| ✅ | **What you have watched** | A green tick in Recent and Mark as watched in Film info, at 95% or wherever you set it. Sync with Simkl or WeTrakr, or send anime episode progress to AniList |
| 🔒 | **Sound with the screen off** | Films and streams play on behind the lock screen, with the player's controls, poster and title in the notification shade and on the lock screen |
| 🎨 | **Three looks, eleven colours** | Classic, Glass or Material You for the player, with eleven accent colours and a choice of Dark, Black AMOLED, Light or system theme for the app |
| 🖼 | **Previews while seeking** | Drag the bar, or hold an arrow on a remote, and the frame you are heading for follows along. Files and streams alike |
| 🎬 | **Info card while paused** | Poster, title, season and episode, date, rating and synopsis, centred on the picture and sized to it. With a free MDBList key, IMDb, Rotten Tomatoes, Metacritic and more as well. More opens Film details at the side: the whole synopsis, cast, scores and the next episode |
| 🔍 | **Identify what you are watching** | A release name becomes a title through TMDB, with AniList's help for anime. When it is unsure it asks; pick from a grid of posters, then jump straight to an episode |
| 💬 | **Subtitles from several sources** | OpenSubtitles, SubDL, Wyzie and any Stremio addon you add, in over 100 languages. SRT, ASS, VTT, SAMI and more, inside the file or beside it, in eight colours or your own font. The one you pick is remembered for that film |
| ⏩ | **Skip intros and credits** *(experimental)* | Chapter marks where the file carries them; where it does not, community timings from IntroDB, TheIntroDB, SkipDB and AniSkip |
| ⚙️ | **Settings you can search** | Eleven sections that show what they are set to, a search box on every page, two panes on a TV. Keys can be typed on your phone through a PIN-gated page |
| 🌍 | **Nineteen languages** | English plus Spanish, Portuguese, French, German, Russian, Ukrainian, Polish, Italian, Turkish, Arabic, Hindi, Indonesian, Chinese (both scripts), Japanese, Korean, Vietnamese and Persian, worded to fit the same screens |
| 💾 | **Export and import** | Back up settings, history, per-file preferences, network connections and supported tracking accounts. Protect sensitive exports with a passphrase |
| 🛡 | **Stays offline until you ask** | No ads, no tracking, no account needed, barely any permissions. Every online feature waits until you turn it on |

## Download

Grab the newest build from **[Releases](https://github.com/Zain-Imam/just-player-pro/releases/latest)**.

| APK suffix | For |
|---|---|
| `-arm64-v8a.apk` | Most phones, tablets and newer TV boxes |
| `-armeabi-v7a.apk` | 32-bit devices, including many TVs |
| `-x86_64.apk` · `-x86.apk` | Emulators and x86 devices |
| `-universal.apk` | All four architectures if you are unsure |

Android 7.1 or newer. The mpv engine additionally needs Android 8.0 and is offered only there.
For an in-place update, use the same APK suffix as your installed build.

### On a television

Open **[Downloader by AFTVnews](https://www.aftvnews.com/downloader/)** and type the code:

| Code | For |
|---|---|
| **`1728018`** | Almost every TV box and stick |
| **`4999398`** | Older 32-bit boxes |

Both always fetch the newest release.

Every version, and what was fixed in each, is in [RELEASE_NOTES.md](RELEASE_NOTES.md).

---

<details>
<summary><b>Two engines, and how the player chooses between them</b></summary>

## The two engines

| | Media3 / ExoPlayer | mpv |
|---|---|---|
| Decoding | the device's own hardware decoders | the device's where it has one, its own 501 where it does not |
| Best at | smoothness, battery, TV boxes | anything the device has no decoder for |
| Version here | 1.11.1 (patched aars — see [Building](#media3-is-pinned-to-the-aars-and-cannot-be-raised-on-its-own)) | 0.41.0 with FFmpeg n8.1 |

Both engines reach for the chip first. mpv asks for the zero-copy path before the copying one, which
on a 1080p film is the difference between about 1.5 processor cores and about 0.95 — measured, on
the same file, over the same seven minutes. Media3 is still the lighter of the two, at about 0.8,
because it never touches the frame at all.

**Media3** is the default. It hands the bitstream straight to the device's decoders and renders
zero-copy onto a `SurfaceView`, which is why it plays smoothly on TV boxes where GPU-rendering
players stutter, and why it is the one that does tunneled playback and display frame-rate matching.
It is also the one that handles adaptive streams properly, choosing a rendition to suit the device.

**mpv** carries its own decoders — **501 of them** — so it does not care what the device supports.
10-bit and 4:2:2 H.264, interlaced video, VC-1, RealVideo, Cinepak, Indeo, ProRes, DNxHD, FFV1,
HuffYUV, styled ASS subtitles, DTS, TrueHD, Musepack, APE, ATRAC3, QDM2 — all of it decodes in
software on any device. It streams over https like anything else, having been given the device's own
certificates, without which it could not open a TLS address at all.

**Auto** (the recommended setting) starts every file on Media3 and switches to mpv only when Media3
reports it cannot play the video. Nothing is tried twice, and the switch keeps your position. Pick
one by hand instead and it stays picked — and if that engine cannot play something, the player
offers you the other one rather than just failing.

Live streams work on both: HLS live, HLS on demand and DASH all play, on either engine and on Auto.

### About the claim

"Plays anything" is a large thing to say, so here is exactly what backs it:

* The bundled mpv reports **501 decoders** and essentially the whole FFmpeg demuxer set — the same
  library VLC and mpv on the desktop use. This is not a cut-down build.
* The only two codecs checked for and *not* found in mpv are **AMR-NB and AMR-WB**, the narrowband
  speech codecs — and those are exactly the ones Android's own decoders have always provided, so
  Media3 covers them. The two engines complement each other rather than overlap.
* Container support comes from FFmpeg's demuxers: MKV, MP4, AVI, TS, FLV, OGG, WMV/ASF, RM, VOB,
  M2TS, WebM, and the long tail of formats nobody has opened since 2004.

The honest exception: **DRM-protected streams** (Widevine and friends) are not supported by either
engine here, and nothing in this app tries to work around that.


</details>

<details>
<summary><b>Touch and remote: one build, driven either way</b></summary>

## Two platforms

One build, driven either way, behaving the same both ways. What a key or a touch does never depends
on what kind of device this is. Only Settings and the home screen spread out wider on a television.

| | Phone and tablet | Television and set-top box |
|---|---|---|
| Show the controls | Tap the picture | Up or Down |
| Seek | Drag across, or double tap a third of the screen | Left and Right; on the timeline the step grows as you hold |
| Volume and brightness | Drag up or down, left half or right | The device's own keys, past 100% for the boost |
| Pick a track or a setting | Tap a row | Arrows and OK — every panel takes the focus as it opens |
| Zoom the picture | Pinch, or hold the frame button | Hold the frame button, then the arrows |
| Lock the screen | The padlock in the controls | Hold OK |

Layouts are in dp and sp throughout and reflow rather than clip, so portrait, landscape, tablets and
televisions all get the same build. The detail — and what a television genuinely cannot do — is in
[Televisions and remotes](#televisions-and-remotes).


</details>

<details>
<summary><b>Titles, posters and info cards</b></summary>

## Knowing what you are watching

<div align="center">
  <img src="docs/screenshots/07-identify.jpg" alt="Picking which film a file is from a grid of posters, and changing it from the film's page">
  <img src="docs/screenshots/12-film-info-and-ratings.jpg" alt="A film's page with its scores and cast, the info card with the same scores, and the screen that orders the rating sites">
</div>

A release filename goes to TMDB and comes back as a title, year, rating, poster and synopsis. When
the guess is wrong — and with a name like `Silo` it will be — the **search button on the info card
row** asks again, and what you choose there is what sticks, for that file, from then on.

Anime names are checked against AniList as well, which knows the romaji, Japanese and alternative
titles TMDB often lacks. And when a match is unsure, a small **Which film is this?** chip shows while
paused and opens the search already filled in.

* **Titles pulled out of links, not just filenames.** Query strings and tokens are dropped, the last
  segment that looks like a name rather than an id is taken, percent-encoding is undone (twice,
  where a name has been through two services), and what is left is parsed: brackets, checksums,
  release groups, resolutions, codecs and sources come out, `S01E02`, `1x02`, `EP1089`,
  `Episode 12`, `Season 3` and the anime `Title - 08` form all go in. Whatever the launching app
  called it wins over the address.
* **Info card while paused** — poster, title, season/episode, date, rating and synopsis, centred on
  the picture and sized to it, so on a letterboxed film it stops where the picture stops. It hides
  itself during seeking, menus, dialogs, PiP and lock, and the centre controls step aside into the
  time row while it is up. **How solid it sits over the picture is a slider**, from invisible to
  opaque. With a free [MDBList](https://mdblist.com) key it also carries the film's scores from
  IMDb, Rotten Tomatoes (critics and audience), Metacritic, Trakt, Letterboxd and MyAnimeList, each
  by its own logo. Every site has its own switch and its place in the order, and so does the card.
  On an episode it can show that episode's own TMDB score instead of the whole show's.
* **One title, or two.** The card and the subtitle search normally share a title, so correcting
  either corrects both. Turn that off and they are independent — the card can show one film while
  subtitles are searched for another.
* **Identity survives regenerated links** — debrid URLs expire, so a file is remembered by path and
  filename as well as URL. Re-opening the same film through a fresh link keeps its identity, its
  subtitles and its skip markers.
* **A film handed over while the player is still open is the film described.** Another app sending a
  second video to a player already in memory used to leave the title, poster, synopsis and markers
  of the one before it on screen. Both ways in now do the same work.
* **Recent, with real titles.** The home screen shows what you played last, newest first, with the
  film's name and playback progress. Recent can hold up to 50 online and 50 on-device entries.
  The Audio switch also controls whether songs appear in Recent. Hold an entry, or hold OK on a
  remote, to pin it to the top (up to half of what the row shows), start it over, open its page or remove it. A
  film gets its name there after 30 seconds of play (or whatever you set, from 10 seconds to 5
  minutes), and until then its page asks **Is this …?** so one tap names it straight away. An
  episode's card has its season and number on it, since every episode shares the show's poster.
* **A page for every film.** Poster, synopsis, the cast (a show's own, not one episode's), its
  scores, where you stopped and the file it came from, with **Copy link** for a film from a link
  and **Change it** for when the match is wrong. The new title follows it back to Recent.
  **Remove film details** takes a wrong match away altogether: the video goes back to its plain
  name and picture, and is not matched again until you pick a film.


</details>

<details>
<summary><b>Network servers, YouTube and what you have watched</b></summary>

## Network servers

Open **Network servers** from Home on a phone or TV. Choose **WebDAV**, **SMB**, **SFTP** or **FTP**,
enter the address and any credentials, and give the connection a name if you like. Saved servers
can be edited or removed from the same screen.

Use **Discover DLNA servers** to find media servers on your local network. Search within a network
folder or its subfolders, and star a file or folder to keep it near the top of **Network servers**.

Open a folder and pick a video to stream it with Media3 or mpv. When the server supports seeking,
you can jump to a different point without downloading the whole file first. Played network files
appear in **Online Recents**.

## YouTube and other sites

<div align="center">
  <img src="docs/screenshots/16-websites.jpg" alt="A YouTube video playing with its Quality list open, and the Integrations page with YouTube and other sites ready">
</div>

Share a link from YouTube, a browser or any app, or paste one with the link button, and
[yt-dlp](https://github.com/yt-dlp/yt-dlp) works out the video, its qualities, captions and audio
languages. Either engine then plays it like any other stream.

* **An optional download, not part of the app.** Settings → Integrations → **YouTube and other
  sites** fetches yt-dlp and a Python to run it, about 13 MB, so the app stays small for everyone
  who never needs it. yt-dlp keeps up with the sites by updating itself (or tells you, or waits
  for **Update now**), so a site changing does not wait for a new release of the player.
* **Quality and sound.** A **Quality** button lists every quality the site offers and **Audio
  only**; **Starting quality** picks one for you. Dubbed audio sits under the Audio button, each
  by its language, and the site's captions under the subtitle button, the ones in your Settings
  languages picked for you.
* **Playlists.** A YouTube playlist or a YouTube Music list plays through in order, with a
  **Queue** button to jump around; private and deleted videos are passed over. The whole list is
  one card in Recent that carries on where you stopped.
* **Sparing with YouTube.** A video's answer is kept as long as its links work, captions are
  fetched once, and a "confirm you're not a bot" check pauses YouTube for five minutes instead of
  asking again, so its limits rarely get in the way.
* **What does not play.** A video protected by DRM says so, and sites that only show videos to a
  signed-in account (Instagram, Reddit) fail with a short message.

## Watch tracking with Simkl, AniList and WeTrakr

<div align="center">
  <img src="docs/screenshots/24-tracking.jpg" alt="Sintel marked Watched beside the WeTrakr, Simkl and AniList connection options">
</div>

* **A tick for what you have watched.** A film counts as watched at 95%, or wherever you set it
  between 50 and 100% in Settings → Integrations, where a switch also turns it off. Recent and the
  folders show a green tick, and Film info has **Mark as watched** and **Unwatch**. A live stream
  is never counted.
* **[Simkl](https://simkl.com), if you use it.** Connect it in Settings → Integrations: on a phone
  Simkl's own page opens in the browser, on a TV you type a code at simkl.com/pin. What you watch
  is then reported as you watch it, and Simkl marks a film watched at your own percentage. What
  Simkl has as watched gets the tick too, and a film only planned or dropped there does not.
* **Unwatch takes back only what this app marked**, and puts a film back on the Simkl list it was
  on before. Something watched elsewhere says *Watched on Simkl*, and is changed on Simkl itself.
* **[AniList](https://anilist.co) for anime.** Connect it in Settings → Integrations, on the phone,
  or from a computer through *Set up from your phone* on a TV. Episode progress is sent only for an
  anime matched by its ID, never goes down, and never touches an entry marked Completed or Dropped;
  Unwatch undoes only this app's own change.
* **[WeTrakr](https://wetrakr.com) for movies and episodes.** Select WeTrakr in Settings → Integrations
  and enter the displayed code at wetrakr.com/activate. The connected row shows your account name.
* **Account backups are optional.** Sign-in stays on the device by default. To transfer a supported
  tracking session, select **Tracking accounts** when exporting a passphrase-protected backup.

</details>

<details>
<summary><b>Subtitles: search, delay, styling, skip markers</b></summary>

## Subtitles

<div align="center">
  <img src="docs/screenshots/06-info-and-subtitles.jpg" alt="An info card with the film's scores over a paused film, and subtitles found across several sources">
  <img src="docs/screenshots/13-subtitle-style.jpg" alt="Subtitles in yellow over a film, with the subtitle panel open on its text colour">
</div>

* **Online search and download** from OpenSubtitles, SubDL and Wyzie, in any of over 100 languages.
  A source that has no subtitles in the chosen language is simply skipped.
* **Every common format, inside the file or beside it.** SRT, ASS, WebVTT, TTML, SAMI, SubViewer,
  MicroDVD and MPL2 on both engines, including VTT stored inside an MKV or WebM the way FFmpeg
  writes it. Picture subtitles (PGS, VobSub) play inside a file on both, and as separate files on
  mpv, which *Auto* switches to for them.
* **SAMI subtitles** keep their language tracks, colours and styled text on both engines.
  The video can start while a large `.smi` file is prepared. Use **Allow access to subtitle folder**
  in the subtitle menu if Android limits access to files saved beside your videos.
* **Your pick is remembered.** For each film, on both engines, Off included, and it carries on to the
  next episode. A subtitle you chose wins over the ones the launching app sends.
* **Customise subtitles.** Adjust text opacity and outline thickness, or turn on a background box
  with its own colour and opacity. Media3 supports rounded corners. mpv uses square corners.
* **Out of the way of the controls.** Subtitles move up while the controls show and back down when
  they hide. One switch in Settings turns that off.
* **Open one you already have** — a row in the subtitle picker opens the file picker, so a subtitle
  sitting on the device can be loaded directly. On Android TV, the picker can also open an installed
  file explorer that supports choosing subtitle files.
* **Any number of folders** — the player can be given several places to read from, so a library
  split across internal storage and a card is searched in both for the next episode or a subtitle
  beside the film. Granting a second folder no longer silently replaces the first.
* **A delay that moves as fast as you need it to** — holding the arrow accelerates, so ten seconds
  is about a second and a half of holding rather than a hundred presses.
* **Adjusting it never reopens the file.** The delay is applied to the running player on both
  engines, so nothing re-buffers, nothing stalls, and the number follows the arrow as it is pressed.
  It sits in the subtitle panel and in the quick panel, beside the audio delay.
* **Custom Stremio subtitle addons** — up to five, each verified against a known film before it is
  saved, so a broken addon is caught when you add it and not when you need it. Addon 1 comes
  pre-filled with the official OpenSubtitles addon and works as-is.
* **It asks which film before it searches** when automatic search is off — because turning that off
  means *do not go looking without me*, and the answer it guessed as the file opened is not always
  the one you want subtitles for. **Search again…** sits at the top of the results, too, for when
  the list is plainly for the wrong film.
* **Downloads keep your place.** The new track is selected automatically, even if another result
  has the same display name.
* **Named by release, not by file** — a downloaded subtitle appears under the provider's release
  name rather than the filename it happened to be saved as.
* **It says so when one will not load.** A subtitle that fails is reported instead of the picker
  quietly claiming it is playing.
* **A subtitle button that is always available** — it no longer greys out when a file has no
  subtitle tracks; it offers to search online instead.
* **Position works on both engines, and stays on the picture.** The slider used to do nothing at
  all on Media3 for a subtitle carrying its own placement — every ASS file and a good many converted
  SRTs — and on mpv it pushed the text off the edge of the frame, where it was clipped away rather
  than moved. Both now place the line inside the picture and never in the letterbox, and a cue the
  file deliberately put at the top is left there.
* **Styling works on both engines** — size, position, edge style, typeface, eight text colours and
  a font of your own are translated into
  mpv's own vocabulary (`sub-pos`, `sub-scale`, `sub-ass-override`…) so the sliders mean the same
  thing whichever engine is playing, including below the default position.
* **Subtitles handed over by another app are kept.** Stremio, Nuvio and the rest each pass them in a
  slightly different shape — an array of Uri, a list of Uri, an array of plain strings, a list of
  strings, or one on its own — and all of them are read, along with the several spellings of the
  name and language keys. The one the launcher asked to have on is switched on, under both engines,
  and carries its name and language into the picker.
* **A language order rather than a single language** — `jpn, eng, spa`, and the first one the file
  actually has is the one that opens. There is one for audio and one for subtitles, and both engines
  read the same list.

### Skipping intros and credits

*Experimental.* The online markers are community timings for some release of the film, not
necessarily yours, so a button can be a few seconds out or missing. Chapter marks in the file itself
are exact.

* **Chapters first, databases second.** If the file has chapters naming an intro or the credits,
  those are used — read from mpv directly, and parsed out of the Matroska container for Media3,
  which has no chapter API of its own. Otherwise the online markers are used.
* **Sources merged, not stacked** — markers from chapters, IntroDB, TheIntroDB, SkipDB and AniSkip
  are clustered by overlap; the most corroborated cluster wins, and ties break by source
  reliability. Precise bounds beat placeholder ones.
* A **Skip intro / Skip credits** button appears only while a marker is live. It takes focus, so OK
  on a remote presses it, and it offers to **undo** the skip for three seconds afterwards.


</details>

<details>
<summary><b>Everything in the player: panels, playback, settings, themes</b></summary>

## Everything to hand

<div align="center">
  <img src="docs/screenshots/05-quick-settings.jpg" alt="The quick settings panel beside the picture">
  <img src="docs/screenshots/19-film-details.jpg" alt="Film details beside a playing film: poster, date, genres, scores from five sites and the story">
  <img src="docs/screenshots/20-look.jpg" alt="The Look panel stepping to the Glass style with the player redrawn behind it, and the info card shown live while its background is changed">
</div>

One tap of the gear brings the quick panel in along the edge: speed, audio delay, subtitle delay,
engine, info card, skip markers, buffering, sleep timer, the track pickers, the film's address on
the clipboard, and a way into the full settings screen. The rows you change with arrows sit
together, above the rows you press. The audio button has a panel of its own too, so the sound's
delay is where somebody adjusting the sound would look for it. Panels come in **along the trailing edge at full height**, all the
same width, barely dimming the film — because what is being chosen is almost always a decision about
what is on screen at that moment.

* **The button strip is yours to arrange.** *Settings → Reorder the buttons* moves the nine along
  the bottom into whatever order you want, and hides the ones you never use. Arrows rather than
  dragging, so it works identically with a thumb and a D-pad. The gear cannot be hidden, since it is
  the way back.
* **A timeline behind the lock**, if you want one. Off by default, a locked screen shows only the
  padlock — as it always has. Switched on in settings, a tap also shows how far through you are:
  played, left, and the whole length. The bar is there to read, not to drag.
* **Tracks described properly.** Resolution, channel layout, codec, sample rate, bit rate, and
  whether a track is forced, for the hard of hearing, or an audio description — in one fixed order,
  identically on both engines, so two English soundtracks are never two identical rows.
* **A second line under the title** saying what is actually playing: `3840×2160 · HEVC · Dolby
  Vision · 23.98 fps · E-AC-3 Atmos 5.1 · mpv · ↓ 2.1 MB/s`, the same on both engines, built from
  the tracks the player settled on rather than from the file, ending with the engine — which on Auto is the only way to know which one a file landed on —
  and, for a stream, how fast it is arriving. The speed is counted from the bytes that actually
  come in rather than from a bandwidth estimate, and a file on the device is given none.
* **Video track picker** — a stream served as a ladder of bitrates, or a file carrying more than one
  video track, gets a list with Auto at the top.
* **Ten scaling modes, each with its own icon** — Default, Crop, Stretch, then 16:9, 4:3, 16:10,
  2:1, 2.35:1, 2.39:1 and 5:4, stepped through from the frame button with free zoom on a long press.
  Default is the film's own shape; a ratio you force belongs to that film and does not follow you to
  the next one.
* **Landscape, portrait or auto-rotate** — three plain choices, not a description of how the player
  decides.
* **Errors in words**, with the details behind a button — shareable, or shown as a code a phone can
  scan when there is nothing on the device to share to.

### Playback

<div align="center">
  <img src="docs/screenshots/04-playback.jpg" alt="A film playing on a phone, with the details line under its title">
  <img src="docs/screenshots/18-screen-off.jpg" alt="The player's controls in the notification shade, with the film's picture, name and year">
</div>

* **Adaptive buffering** — the same device-aware profiles applied to *both* engines, so they buffer
  alike. The profile is picked from device memory, battery level and whether the source is a live
  stream: `device-low` (30s/120s), `device-balanced` (50s/300s), `device-high` (60s/600s) or
  `live-stream` (5s/15s). Back buffer is held at 25% of the forward buffer at every tier.
* **Audio delay** — ±5 seconds either way, per file, on both engines. mpv has the property; Media3
  has no such thing, so the delay is applied to the clock the audio renderer reports, which is what
  the picture follows. Holding an arrow accelerates, and the number is remembered against the file.
* **Playback speed per file** — a documentary watched at 1.25× opens at 1.25× next time, however
  many films at normal speed came in between. The last speed chosen is still what an unwatched file
  opens at.
* **Sound with the screen off** *(off by default)* — the screen can go off, or the player be put
  away, and the sound carries on, streams too: a foreground service keeps the connection open,
  which Android 15 otherwise cuts within seconds. The notification shade and the lock screen show
  the player's controls with the film's poster and name; tapping them brings the player back.
  Picture-in-picture still wins on Home when it is enabled.
* **Preview while seeking** *(on by default)*. Dragging the bar, or holding an arrow on a remote,
  shows the frame you are heading for in a bubble that follows along, and the film only jumps when
  you let go. Streams too: it reads just the pictures it needs, not the film.
* **A warning before a file stalls the device** — the decoders are measured against what is about to
  play, and a file beyond them offers *play anyway*, *try the other engine* where the other engine
  has a real chance, or *close*. Once per file, with a *do not warn me again*.
* **Volume past 100%**, up to 150%, through a `LoudnessEnhancer` on Media3 and mpv's own volume on
  mpv. Swipe or press past 100 and it carries on one step at a time, shown in red. The **Volume
  boost** setting adds the gain quietly instead, and the scale stays 0–100.
* **Picture-in-picture on Home** — pressing Home drops the film into PiP instead of pausing it.
* **Double-tap seek step** is configurable, and the arrows on a remote use the same setting rather
  than a fixed ten seconds.
* **Hold the picture for double speed**, let go to drop back.
* **Play the next file automatically** *(off by default)* — when a film ends, the next one in the
  same folder starts. A sleep timer set to stop at the end of the film still stops there.
* **Sleep timer** — a set number of minutes or at the end of the file, fading the sound out over the
  last thirty seconds rather than cutting it.
* **Ask before resuming** — the last file is offered rather than started, and declining keeps it
  remembered.
* **When a film has a saved place** — resume it, start from the beginning, or ask each time. **Step
  back after a long pause** rewinds 5 to 30 seconds when you come back, and **Ask before the next
  episode** stops after three in a row with nothing pressed.
* **Picture shape and zoom.** Hold Resize for 21:9, 32:9, 1:1, custom ratios and manual zoom.
  Hold a custom ratio to remove it. Pinch to zoom and drag with two fingers to pan. On a remote,
  use Up and Down to zoom and Left and Right to pan. **Even volume** levels quiet voices and loud
  scenes on Media3.
* **Film details** beside the picture, from Quick settings or the paused card's More: the whole
  synopsis, cast, each site's score with its logo, and the next episode of a show.
* **A clock and the battery** in the corner, with the controls or all the time, in 12 or 24 hours;
  **keep screen on** while playing; and **volume keys that change the film rather than the
  ringtone** when that is what you want.
* **Check for updates** — an entry in settings that asks the releases page whether there is a newer
  build and opens its download in the browser. Never automatic; nothing reaches the network on its own.

### Settings you can search

<div align="center">
  <img src="docs/screenshots/10-backup-and-history.jpg" alt="Settings categories, protected backup options, and Settings in Arabic">
</div>

Eleven sections, each showing what it is set to before you open it, and a search box on every page
that finds a setting by name. On a television the sections sit on the left and their settings on
the right. Every switch says what it currently does rather than what it is called, and the few
choices that are hard to picture show a small sketch of the result. **Test keys and addons** checks every service on demand rather than only as a key is typed
in: one that stopped answering last week still looked fine until the evening it was needed.

* **A green tick against everything already set** — a key is never shown back once entered, so
  without one the screen looks identical whether a key was typed in or never was.
* **Leaving settings does not restart the film.** It is held at the frame it was on for the length
  of the trip, and only the handful decided when a player is built — the engine, the buffering, the
  decoders, tunneling, Dolby Vision mapping — reopen the file. Each of those rows says so.
* **Export and import** lets you choose which settings, keys, history, per-file preferences,
  network connections and tracking accounts to include. Sensitive exports use passphrase
  protection. Import shows a preview before applying the backup. Grant folder access again on the
  new device when Android prompts you.

### Make it yours

<div align="center">
  <img src="docs/screenshots/09-appearance.jpg" alt="One frame in the Classic, Glass and Material You styles">
  <img src="docs/screenshots/11-theme-and-colours.jpg" alt="The home screen in the dark and the light theme, the theme colour picker, and the home screen in green">
  <img src="docs/screenshots/15-folder-views.jpg" alt="One folder as a list, as a gallery and as cards">
</div>

**Three player styles**: Classic, Glass (frosted bands over the picture) and Material You. **Eleven
accent colours**, orange by default, run through whichever style you pick: the controls, the seek
bar and every highlight. The launcher icon stays orange. The first start asks for both, and the
picture changes as you choose. Home, Settings and the film pages are dark by default. On phones
and tablets you can choose Black AMOLED, Light or the system theme. TVs offer Dark and Black AMOLED.
**Settings → Appearance → Hide status bar** keeps the status bar hidden while playback controls
are visible.

* **Title logo, clock and battery.** Show the film's or show's logo in the top bar when one is
  available. In **Look and info card**, set the clock and battery to appear with the controls or
  stay visible during playback.
* **Folders as a list, a gallery or cards** — a button inside a folder switches between them, the
  same choice as Settings → Home screen, and new installs start on cards. A folder's own picture
  comes in four looks: the picture whole in the middle, square, a mosaic, or a plain folder in your
  theme colour. Long names stop at two lines so the cards line up.
* **Section switches.** Show or hide Home sections with one tap. The row itself can be hidden in
  **Settings → Home screen → Section switches**.
* **Bottom control bar.** Use the arrow to show or hide the button strip. The strip scrolls
  horizontally when the buttons need more room. In **Settings → Appearance → Buttons and their
  order**, choose **Always open**, **Remember open or closed**, or **Start closed**.
* **Tap the timeline to seek there** — anywhere *on* the line, and nothing outside it. The stock bar
  accepted a press anywhere in a 48dp band the height of the whole bottom bar.
* **The buffered band stays visible while you drag.** Media3 discards its buffer on a seek outside
  what it holds, so the white band used to vanish the moment a drag began; it is now held for the
  length of the drag.

### Set up from your phone

<div align="center">
  <img src="docs/screenshots/08-online-setup.jpg" alt="The poster wall on a TV and the setup form on a phone, with credential fields empty">
</div>

Typing an API key with a remote is miserable, so settings offers a PIN-gated page on your local
network instead. Open the address on a phone, enter the PIN shown on the television, and type the
keys and addon URLs on a real keyboard.

### Inherited from upstream

Nothing was removed. Every setting the projects this builds on shipped is still present and works:
file access mode, preferred audio language, display frame-rate matching, PiP, skip silence, repeat,
custom subtitle fonts, decoder priority, tunneled playback and Dolby Vision profile 7 mapping —
along with the gesture controls, the SAF/MediaStore file handling, the Android TV behaviour and the
subtitle settings reachable by long-pressing the subtitle icon.

Subtitle delay is applied at render time, so negative delays actually move embedded MKV subtitles
earlier rather than just shortening them, in 100 ms steps with a `+` prefix on positive values.


</details>

<details>
<summary><b>Televisions and remotes</b></summary>

## Televisions and remotes

The app is built to be driven entirely with a D-pad, and — as of 2.0 — to behave *identically*
whichever is being used. A pile of things used to be switched on by asking whether the device was a
television, when what they actually depended on was whether a key had been pressed: holding the
frame button to zoom, keys reaching the player at all, back closing the controls, lifting the lock,
whether the settings button was live before a file was open. A phone with a remote plugged into it
answered no to that question and got the wrong behaviour. They are all unconditional now.

What is left of the television test is the handful of things a television genuinely cannot do: it
has no rotation, no day-and-night setting, no document picker, and it reports a headphone unplug
that never happened.

* Every screen it adds — the quick panel, the track pickers, the search results, the poster
  picker, the addon settings — takes focus when it opens and is navigable with arrows, because a
  list that nothing has focused ignores a remote completely.
* **A second button on a row is reachable.** Right from the info-card row lands on its search
  button — which a plain direction search will never do, because that button sits *inside* the
  rectangle of the row that has the focus.
* The skip button is focusable and OK presses it. The info card deliberately is not, so it can never
  swallow a press meant for the controls.
* Dialogs open with a button already focused — the confirming one, except where agreeing by
  accident would delete a file, where Cancel has focus instead.
* Settings that belong to one engine are disabled, and say so, rather than silently doing nothing.
* The lock can be lifted by a key or by a long press on the picture, on any device. While locked,
  the volume keys still work: a lock is there to stop a pocket changing the film, and a pocket does
  not press volume buttons.
* Where a value could have been hard-coded for one input method it is not. The arrows seek by the
  step set in settings, the same step the double tap uses.
* Things a finger does by holding have a remote way too: holding OK on the title shares the film's
  link, Undo after removing from Recent takes focus, Quick settings has a Brightness row, and a
  locked player tells you to hold OK.
* Signing in to Simkl on a television shows a code to type at simkl.com/pin on any other device,
  rather than a browser the television may not have.

Layouts are in dp and sp throughout and reflow rather than clip, so the same build is used on
phones in either orientation, on tablets, and on televisions.


</details>

<details>
<summary><b>The few settings that belong to one engine</b></summary>

## Settings that belong to one engine

Most things work identically on both. These settings belong to Media3, and the settings screen
disables them and says so when mpv is selected:

* Tunneled playback
* Display frame-rate matching
* Skip silence
* Dolby Vision profile 7 → HEVC mapping
* Experimental Dolby Vision → HDR10+ conversion

Custom subtitle *fonts* are also Media3-only; mpv uses its own font handling. The system equalizer
hook is Media3-only too, because mpv opens its own audio output and exposes no session to attach to.

Everything else — decoder priority, subtitle size, position, edge style, typeface and embedded
styles, volume boost, PiP, gestures, chapters, skip markers, online subtitles — works on both.


</details>

<details>
<summary><b>Every gesture, control and key</b></summary>

## Using it

### On the picture

| Gesture | What it does |
|---|---|
| Tap | Show or hide the controls |
| Double tap, left or right third | Jump back or forward. The step is yours to set in Settings |
| Double tap, middle | Play or pause |
| Drag up and down, **left** half | Brightness |
| Drag up and down, **right** half | Volume — keep going past 100% for the boost |
| Drag left and right | Scrub through the film |
| Long press | Hold for double speed; let go to drop back. While locked, it unlocks |
| Pinch | Zoom the picture |

### On the controls

| Control | What it does |
|---|---|
| Play/pause, far left of the clock | Play or pause |
| The big play button, in the middle | Play or pause. It sits on the centre of the screen and stays there, whatever else is showing |
| Previous and next, either side of it | Move through the folder in its current sort order. For songs opened from Home, the same buttons follow the shuffled order when Shuffle is on |
| The clock | Tap it to swap between time remaining and total running time |
| The timeline | Tap anywhere **on the line** to seek there; drag the circle to scrub |
| Subtitle button | Pick a track, or search online for one |
| Subtitle button, long press | Subtitle size, position, delay, edge, typeface and background box |
| Audio button | Pick a soundtrack, on files with more than one |
| Shuffle | Shuffle the songs in the current folder. Move or hide this button in **Buttons and their order** |
| Resize button | Step through the available picture shapes |
| Resize button, long press | Open the full list of ratios, add a custom ratio or start manual zoom |
| Rotate button | Landscape, portrait or auto-rotate |
| Gear, one tap | Quick panel: speed, engine, info card, skip markers, buffering, sleep timer, tracks, copy link |
| Gear, long press | The full settings screen |
| Padlock | Lock the controls against accidental touches |
| Folder | Open another file |

### With a remote

| Button | What it does |
|---|---|
| Up / Down | Show and hide the controls |
| Left / Right, controls hidden | Jump back and forward by the step set in Settings — the same one the double tap uses |
| Left / Right, **on the timeline** | Drag the scrubber. A press is one second; hold it and the step grows, so you can cross a film and still stop on the second you want |
| Left / Right, **on a row with a second button** | Move onto that button, and back off it |
| OK, on the timeline | Play or pause |
| OK, on a button | Press it |
| Back | Hide the controls; again to leave |
| Back or OK, while locked | Unlock |
| Volume, while locked | Still changes the volume: the lock is for pockets, not for buttons |
| Media previous / next, on a headset or a wheel | Step to the file before or after this one in its folder |

The Skip intro and Skip credits buttons take focus while they are on screen, so OK skips without
hunting for them.

Every one of these works the same on a phone with a keyboard or a remote plugged into it as it does
on a television, and every gesture works the same on a television with a touchscreen. Nothing is
switched on by asking what kind of device it is.

### Setting up the online features

Everything online hangs off **TMDB**, which turns a file name into a title the subtitle and skip
databases understand. The key is free: themoviedb.org → Settings → API. Paste it into
**Settings → Online** and it is checked before it is kept, so a typo is caught there rather than
looking like an empty search later. On a first run the player points you at the settings button and
says so.

Subtitles work with no key at all — a Stremio addon comes set up and ready. OpenSubtitles, SubDL and
Wyzie keys are optional and simply add more to choose from. You can add up to five addons of your
own under **Custom subtitle addons**; each is tested against a known film before it is saved.

Scores from other sites need an **MDBList** key, also free: mdblist.com → Preferences → API. Turn
on **MDBList ratings** in **Settings → Online**, paste the key, and it is tested as you save it.

YouTube and other sites need the yt-dlp download in **Settings → Integrations**, and the same page
connects **Simkl**. Neither needs a key of your own.

Two switches worth knowing:

* **Identify files** — automatic by default, which is what fills the info card, the skip markers
  and the titles in history. Set it to *Only when I ask* and nothing reaches the network until you
  say so.
* **Search subtitles automatically** — off by default, so a search only happens when you ask for
  one, and it asks which film first.


</details>

<details>
<summary><b>Building from source</b></summary>

## Building

```sh
./gradlew :app:assembleLatestUniversalRelease
```

The APK lands in `app/build/outputs/apk/latestUniversal/release/just_player_pro.apk`.

Per-architecture builds, which are roughly half the size because they carry one copy of mpv
instead of four:

```sh
./gradlew :app:assembleLatestUniversalRelease -PabiFilter=arm64-v8a
./gradlew :app:assembleLatestUniversalRelease -PabiFilter=armeabi-v7a
./gradlew :app:assembleLatestUniversalRelease -PabiFilter=x86_64
./gradlew :app:assembleLatestUniversalRelease -PabiFilter=x86
```

Building requires Android SDK 37, NDK 29 and JDK 17 or newer. The app supports Android 7.1
(API 25) and later. The mpv engine requires Android 8.0 (API 26) or later.

Release builds are signed from `keystore.properties`, which is not in the repository. Without it the
build falls back to the debug key, which is fine for building and testing but produces an APK that
cannot be installed over a released one. Copy `keystore.properties.example` and point it at your own
keystore if you are building your own releases.

### Media3 is pinned to the aars, and cannot be raised on its own

The patched ExoPlayer, player view and decoder extensions are bundled in `app/libs/`. The app
uses patched APIs including `DefaultRenderersFactory.setMapDV7ToHevc()`,
`PlayerView.showProgress()` and `PlayerView.hideControllerImmediately()`.

The rest of Media3, including HLS and the inspector used for seek previews, comes from Maven at
`media3_version` in `app/build.gradle`. Keep the bundled ExoPlayer and decoder extensions aligned
with those modules. When updating Media3, verify the patched player view against the new version
as well. `Media3LinkageTest` checks compatibility between the bundled AARs and the Maven modules.

### Tests

```sh
./gradlew :app:testLatestUniversalDebugUnitTest          # on this machine
./gradlew :app:connectedLatestUniversalDebugAndroidTest  # on a device
```

The device tests exist for the questions a laptop cannot answer: Android's regular-expression engine
rejects patterns desktop Java accepts, and timing behaves differently on a real main-thread handler.
`tools/smoke.sh` drives the shipped APK over adb, and refuses to press anything unless the player
is the window in front.

### Online features need keys

TMDB is required for identification, and everything downstream of it — the info card, skip markers
and subtitle search — depends on that. The key is free. OpenSubtitles, SubDL, Wyzie and MDBList
keys are optional and only enable those sources. All of them are entered in Settings → Online; none are
compiled into the app.

Simkl is the exception: it signs in with an app id of the build's own, read from `SIMKL_CLIENT_ID`
in a `.env` file beside `build.gradle` (`SIMKL_CLIENT_ID:your-id`), which is not in the repository.
Register an app at simkl.com/settings/developer as a mobile app with the redirect
`justplayerpro://auth/simkl`. A build without it simply leaves Simkl out of Settings.


</details>

<details>
<summary><b>Thanks, and the libraries this is built on</b></summary>

## Thanks

This stands on other people's work, and it would be poor form not to say so.

* **[Just Player](https://github.com/moneytoo/Player)** by Marcel Dopita — the original, and still
  the foundation: the player core, the gesture controls, the file handling and the Android TV
  behaviour all come from here.
* **[just-player-plus](https://github.com/wasky/just-player-plus)** by Michal Wolski — the subtitle
  settings panel, custom subtitle fonts, the Outline & shadow edge style, the Medium typeface, and
  MicroDVD and MPL2 support.
* **[mpvEx](https://github.com/marlboro-advance/mpvEx)** and
  **[mpvRex](https://github.com/sfsakhawat999/mpvRex)** (Apache 2.0) — the decoder fallback order,
  which turned out to be the whole of the difference in battery and heat on the mpv engine here.

Smaller borrowings — a parser's shape, the way one app or another hands subtitles over on an intent
— are credited in [the release notes](RELEASE_NOTES.md) alongside the change they arrived with.

### Libraries and services

* [libmpv](https://github.com/jarnedemeulemeester/libmpv-android) (`dev.jdtech.mpv:libmpv`), MIT —
  the mpv engine, bundling mpv, FFmpeg and libass.
* [AndroidX Media3](https://github.com/androidx/media), Apache 2.0.
* [TapTargetView](https://github.com/KeepSafe/TapTargetView), Apache 2.0 — the two pointers shown on
  a first run.
* [zxing](https://github.com/zxing/zxing) core, Apache 2.0 — the encoder behind the error code, and
  nothing else.
* [yt-dlp](https://github.com/yt-dlp/yt-dlp), Unlicense, and [Python](https://www.python.org)
  (PSF licence), downloaded only when you ask for YouTube and other sites. The 64-bit Python is
  python.org's own Android build; the 32-bit ones are built from the same source by
  [just-player-pro-runtime](https://github.com/Zain-Imam/just-player-pro-runtime).
* Watched history through the [Simkl](https://simkl.com) API.
* Skip markers from IntroDB, TheIntroDB, SkipDB and AniSkip. Titles and artwork from TMDB.
  Subtitles from OpenSubtitles, SubDL, Wyzie and any Stremio addon you add. Scores from other
  sites through [MDBList](https://mdblist.com).
* The rating icons on the info card come from [Nuvio](https://github.com/NuvioMedia/NuvioTV),
  GPL-3.0. The logos are trademarks of their owners.

This product uses the TMDB API but is not endorsed or certified by TMDB.

The films in the screenshots are Blender's open movies (Big Buck Bunny, Sintel, Tears of Steel,
Spring, Sprite Fright and others), © Blender Foundation, [CC BY](https://creativecommons.org/licenses/by/4.0/).


</details>

<details>
<summary><b>Licence, trademark and verifying a build</b></summary>

## Licence

**GNU General Public License v3.0** — see [LICENSE](LICENSE) and
[COPYRIGHT](COPYRIGHT).

Fork it, change it, build it for whatever you need. If you hand your version to
anyone else, its source has to be available under the same licence — so the next
person gets what you got. That is the whole of the obligation.

* The project began as a fork of [Just Player](https://github.com/moneytoo/Player),
  which is public domain under the Unlicense. Those parts remain available from
  upstream on those terms; the work done here is under the GPL.
* Bundled libraries keep their own licences, listed with their sources in
  [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) — mpv, FFmpeg, libass and
  libplacebo are LGPL, Media3 and most of the rest Apache-2.0.
* **The full text of all nine ships inside the app**, under
  **Settings → Licences**, so the notices travel with the APK however it was
  obtained. The same texts are in [licenses/](licenses/).
* **The name and the logo are not covered by the licence.** Fork the code freely
  and give the fork its own name and icon, so people can tell which one they are
  installing.

### Verifying a build came from here

Releases are signed with one key. Anything reporting a different certificate did
not come from this project, whatever it is called:

```
SHA-256  6d:c1:c9:16:44:76:06:b1:ce:ba:13:3e:1c:50:6f:a8:
         8e:11:25:9b:08:2c:d3:16:61:d0:c6:6c:12:42:dc:a6

apksigner verify --print-certs just-player-pro-5.3.0-arm64-v8a.apk
```
</details>
