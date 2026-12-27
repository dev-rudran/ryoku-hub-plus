# Ryoku Hub+

A fork of [Ryoku Hub Companion](https://github.com/Ryoku-dev/ryoku-hub-companion), the phone app for the [Ryoku](https://github.com/Ryoku-dev/ryoku) desktop. It has its own package name, so it installs beside the original and both can stay paired with the same computer.

This is an unofficial build. The original app and its design belong to the Ryoku project. Report problems with Hub+ here, not there.

**[Download the APK and helper](https://github.com/dev-rudran/ryoku-hub-plus/releases/latest)** · Android 10 or later

## What Hub+ changes

**Wallpaper picker**
- Tap the open wallpaper area on the home screen, above or beside the computer's name, then **Change wallpaper**. A dock slides up with everything in Ryogami, still and live. Live ones carry a badge.
- Tap one to set it. The dock stays open so you can try a few.
- Thumbnails are kept on the phone. Only wallpapers you add, change or remove are synced again.

**Binder that remembers your card**
- Your system card and its animation open from the phone instead of being drawn and downloaded on every visit.
- They're drawn again when you change the card's design, text or picture. Use refresh for up-to-date system stats.

**RyoTunes as a remote**
- Search, play, play next, queue and download songs on the computer.
- Search uses YouTube Music's public results, because the signed-in search often leaves out the original release. Playback still goes through RyoTunes.
- It uses the account RyoTunes is signed in to on the computer, so the phone needs no login.
- The player folds into a mini player as you scroll the list. Tap it or pull down at the top of the list to open it again.
- Downloads go to RyoTunes' own folder on the computer.
- Share a YouTube song link to Hub+ to play or queue it there.
- The home screen widget controls the computer too. It refreshes when you tap it, when the song changes while Hub+ is open, and about every 30 minutes.
- Playback, downloads, local files and radio on the phone are gone. Use the original app if you want those.

**RyoManager on the phone**
- Open **Control → RyoManager** for live processor, memory, graphics and network graphs, thread load and system details.
- **Processes** groups everything by app. Search, sort by CPU or memory, and tap an app to see what it runs.
- Swipe a row left and tap **Kill**, then confirm. If it won't close, you can force it to stop.
- Rows with a lock can't be ended from the phone. They belong to the system or keep your desktop running.
- The desktop RyoManager doesn't open for this. The helper takes readings only while the page is on screen.

**Download quality**
- Paste a link in **Kit** and tap the download icon to choose a quality or audio only, like the Downloads card in **Super+K**.
- It works with YouTube and other sites Ryoku's downloader can read. Your computer still does the downloading.

**Power page**
- Tap the power icon on the home screen. **Sleep**, **Restart** and **Shut down** act only after you hold them until they fill.
- Sleep locks the screen first, the way Ryoku does it.
- **Shutdown timer** opens a knob. One turn is an hour, up to 12 hours. Hold to start or cancel.
- The timer runs on the computer, so it still goes off if the phone disconnects. It pauses while the computer sleeps.
- To use this page while the computer is locked, turn on **Allow controls while locked** for the phone in **Super+K → Phone**. This needs a Ryoku version that has that switch.

**Gyroscope pointer**
- In **Control → Trackpad**, hold **Hold to use gyroscope** and turn or tilt the phone to move the pointer. Let go to stop. The trackpad itself works as before.
- Pointer movement keeps one connection open, so the trackpad is smoother too.

Everything else works as it does in Ryoku Hub 0.34.8.

## Install

1. Install `Ryoku-Hub-Plus-<version>.apk` from the [latest release](https://github.com/dev-rudran/ryoku-hub-plus/releases/latest).
2. On the computer, press **Super+K → Phone**, start sharing and scan the pairing code in Hub+. The original app keeps its own pairing.
3. Install [the helper](#the-helper) on the computer. Run its command again whenever you update the app.

### The helper

Ryoku's phone service can't list wallpapers, tell when a card changed, search RyoTunes, list processes, turn the computer off or choose a download's quality. A small helper adds that. The wallpaper picker, RyoManager, the power page, download quality and RyoTunes search, queue and downloads need it. The rest of the app works without it.

Install it on the computer with one command. Run the same command again to update it:

```sh
curl -fsSL https://raw.githubusercontent.com/dev-rudran/ryoku-hub-plus/hub-plus/bin/get-helper | bash
```

It downloads the helper from the latest release, checks it against the release's checksums and installs it. Run it as your normal user, without `sudo`. You can [read the script](bin/get-helper) first.

To remove the helper:

```sh
curl -fsSL https://raw.githubusercontent.com/dev-rudran/ryoku-hub-plus/hub-plus/bin/get-helper | bash -s -- --remove
```

From a clone, run `bin/install-helper`, or `bin/install-helper --remove`.

It doesn't change Ryoku or get in the way of its updates:

- It adds three files of its own: `~/.local/bin/hubplus-helper`, and `hubplus.socket` and `hubplus.service` in `~/.config/systemd/user`.
- systemd starts it when the phone asks for something. It stops after about 45 seconds without a request.
- It reads Ryoku's pairing record and never writes to it. Only paired phones get an answer, over the same pinned certificate, and only while the desktop is unlocked. The power page can also work while it's locked if you allow that phone.
- The switches in **Super+K → Phone** apply to it as well.
- It listens on TCP port 47620 and refuses addresses outside your LAN or Tailscale. If you run a firewall, allow that port from your phone.

It needs Python 3.10 or later, which Ryoku already uses.

## Running both apps

Turn on **Stay connected** and clipboard sync in only one of them, or you'll get every alert twice. Screen mirroring works in one app at a time. When you send a file from the computer, choose which app gets it; Hub+ shows up as `<phone> (Hub+)`.

## The rest of the app

On a Ryoku desktop with Hub support, press **Super+K → Phone**. Start sharing, choose LAN or Tailscale and scan the pairing code. New pairings start with sharing, desktop control and Ryoni approvals enabled. Use **Access** to turn features off.

- **Control → Mirror screen** works in both directions. For desktop to phone, turn on **Share desktop** in Super+K, then approve a display for each session. **Trackpad & keyboard** adds control. For phone to desktop, authorize Android wireless debugging once.
- **Binder** shares your system card as a PNG or GIF. Turn on **Card Binder** in Super+K → Phone → Share to scan a friend’s card into the desktop collection.
- **Ryoni** has project threads, bots, tasks and GitHub issues and pull requests. **Ryoni approvals** lets you answer requests in **Review**. Turn on **Stay connected** for alerts.
- **Kit** runs downloads on the PC. With **Files** and **Downloads** enabled, save the result on this phone or open an APK in Android’s installer.
- **Settings → About → GitHub** checks this repository for a newer Hub+.

## Development

`bin/run-android` builds and installs a debug build. It needs JDK 21 and the Android SDK; set `ANDROID_SERIAL` to use a phone. `bin/check` runs the app's tests and lint, and `helper/test_helper.py` tests the helper. The pairing test needs a Ryoku checkout in `RYOKU_SRC`. `bin/package-release` builds the release files.

Hub+ started from Ryoku Hub 0.34.8 and numbers its own releases from there.
