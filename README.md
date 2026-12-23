# Hub+

A personal build of [Ryoku Hub Companion](https://github.com/Ryoku-dev/ryoku-hub-companion) that installs beside it.

Run `bin/install-helper` on the computer once. The wallpaper picker, card updates and RyoTunes search need it. It listens on port 47620, accepts only paired phones, and exits when idle. `bin/install-helper --remove` takes it off.

[Download the Android preview](https://github.com/Ryoku-dev/ryoku-hub-companion/releases) · Android 10 or later

On a Ryoku desktop with Hub support, press **Super+K → Phone**. Start sharing, choose LAN or Tailscale and scan the pairing code in Hub. New pairings start with sharing, desktop control and Ryoni approvals enabled. Use **Access** to turn features off. You can also turn off clipboard sync and background alerts before scanning.

- Switch between **Hub**, **Ryoni** and **RyoTunes** at the top. RyoTunes is a remote for the player on your computer: search, play, queue, or download songs there with the account it's signed in to. Nothing plays on the phone.
- Open the wallpaper on the home screen and choose **Change wallpaper** to pick any Ryogami wallpaper. Live ones are marked.
- **Control → Mirror screen** works in both directions. For desktop to phone, turn on **Share desktop** in Super+K, then approve a display for each session. **Trackpad & keyboard** adds control. For phone to desktop, authorize Android wireless debugging once. **Mirror phone** lets this phone start the mirror.
- **Binder** shows your system card and shares it as a PNG or GIF. Turn on **Card Binder** in Super+K → Phone → Share to scan a friend’s card into the desktop collection.
- **Ryoni** switches to project threads, bots, tasks and GitHub issues and pull requests. **Ryoni approvals** lets you answer requests in **Review**. Turn on **Stay connected** for alerts.
- **Kit** runs downloads on the PC. With **Files** and **Downloads** enabled, save the result on this phone or open an APK in Android’s installer.
- **Settings → About** checks for signed updates from GitHub or a paired computer.

For development, run `bin/run-android` with JDK 21 and the Android SDK. `bin/check` runs tests and lint. The pairing test uses a neighbouring Ryoku checkout or `RYOKU_SRC`.
