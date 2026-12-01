# True Oldies Channel

A tiny **Windows** desktop app, styled like a vintage tabletop radio, that tunes in to the True Oldies Channel stream and shows the song now playing.

![screenshot](screenshot.png)

## Download for Windows

### ⬇️ [**TrueOldiesChannel-Windows-x64.exe**](https://github.com/Shredder565/True-Oldies-Channel-app/raw/main/TrueOldiesChannel-Windows-x64.exe)

For Windows 10 / 11 (64-bit). It's a single file with nothing to install: download it, double-click, and the radio warms up and starts playing. The same file is in this repository's main file list.

Windows SmartScreen may warn the first time because the exe isn't code-signed: choose **More info → Run anyway**.

## Controls

| Control | Action |
|---|---|
| **POWER** knob | click, or press `Space` |
| **VOLUME** knob | drag, mouse wheel, or `↑` / `↓` |
| **REC** button | click, or press `R`, to start and stop recording |
| Dial display | song now playing (also shown in the window title) |
| Pilot lamp | amber = tuning in · green = playing · red = connection problem |

The player reconnects automatically if the stream drops.

### Recording

Press **REC** while the radio is playing; press it again (or switch the radio off) to finish. Each recording is saved as an MP3 in your Music folder, under `True Oldies Channel`, named with the date and time it started. The file is a direct copy of the station's stream, so nothing is lost to re-encoding, and it covers what you heard between the two presses.

### Command-line options

```
TrueOldiesChannel-Windows-x64.exe -volume 50
TrueOldiesChannel-Windows-x64.exe -standby                # start switched off
TrueOldiesChannel-Windows-x64.exe -url https://.../stream.mp3
```

## How it works

- Written in Go; cross-compiles to a self-contained Windows exe with `CGO_ENABLED=0`.
- Streams the MP3 over HTTP/1.1 with `Icy-MetaData: 1`, strips the interleaved ICY metadata (that's where the song title comes from), decodes with [go-mp3](https://github.com/hajimehoshi/go-mp3) and plays through WASAPI via [oto](https://github.com/ebitengine/oto).
- The radio face is plain HTML/CSS embedded in the binary and rendered with the Microsoft Edge WebView2 runtime (preinstalled on Windows 10/11) through [go-webview2](https://github.com/jchv/go-webview2).
- A diagnostic log is written to `%LOCALAPPDATA%\TrueOldiesChannel\radio.log`.

## Build from source

Requires Go 1.24+.

```sh
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -ldflags="-s -w -H windowsgui" -o TrueOldiesChannel-Windows-x64.exe .
```

To change the icon, edit `icon/make_icon.py` and run `python3 icon/make_icon.py` (needs Pillow), then rebuild.

Pushes to `main` also build the exe in GitHub Actions (see the **Actions** tab for the artifact).

## Project layout

| File | Purpose |
|---|---|
| `main.go` | window setup, Go ↔ UI bridge |
| `engine.go` | HTTP streaming, MP3 decode, playback, auto-reconnect |
| `stream.go` | ICY metadata stripping, song-title parsing |
| `recorder.go` | saving the stream to an MP3 file |
| `folders_windows.go` | locating the Music folder |
| `ui.html` | the radio face |
| `log.go` | diagnostic log |
| `title_windows.go` | native error dialog |
| `icon/` | the app icon and `make_icon.py`, the script that draws it |
| `rsrc_windows_amd64.syso` | the icon as a Windows resource; `go build` links it in automatically |
