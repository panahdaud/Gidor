<div align="center">

<img src="images/icon.png" alt="Gidor" width="96" />

# Gidor

**A modern, privacy-focused MS-SSTP VPN client for Android built with Jetpack Compose & Material 3.**

[![Release APK](https://github.com/panahdaud/Gidor/actions/workflows/release.yml/badge.svg)](https://github.com/panahdaud/Gidor/actions/workflows/release.yml)
![Version](https://img.shields.io/badge/version-2.0-10B981)
![Android](https://img.shields.io/badge/Android-6.0%2B-0F172A?logo=android&logoColor=white)
![Protocol](https://img.shields.io/badge/Protocol-MS--SSTP-0284C7)
![License](https://img.shields.io/badge/License-MIT-64748B)

[Download Latest Release](https://github.com/panahdaud/Gidor/releases/latest) · [Report an Issue](https://github.com/panahdaud/Gidor/issues) · [Website](https://gidor.co)

</div>

---

## Overview

Gidor brings a clean, Swiss-minimal Material 3 interface to the MS-SSTP protocol on Android. It connects automatically to curated SoftEther / VPN Gate SSTP relays with built-in server fallback, live public exit IP verification, real-time TX/RX transfer monitoring, an in-app speed test, a license-key-powered Pro plan system, GitHub Releases update checking, and full System / Light / Dark theming.

---

## Screenshots

| Connect (Dark) | Connect (Light) | Servers | Settings |
| :---: | :---: | :---: | :---: |
| <img src="images/connect-dark.jpg" alt="Connect screen in dark mode" width="210" /> | <img src="images/connect-light.jpg" alt="Connect screen in light mode" width="210" /> | <img src="images/servers.jpg" alt="Servers directory screen" width="210" /> | <img src="images/settings.jpg" alt="Settings screen" width="210" /> |

> *Preview mockups reflecting the current v1.5 UI layout and theme palette.*

---

## Features

### One-Tap Connect & Reliability
- **Centered Orbit Power Control** — Animated concentric orbit rings clearly reflect `STANDBY`, `NEGOTIATING`, and `TUNNEL SECURE` states.
- **Try Next Server** — Dedicated button directly beneath the connect control to switch and reconnect to the next available relay in one tap.
- **Automatic Fallback** — When a connection attempt fails, the app automatically retries up to 3 alternative servers with snackbar progress feedback.
- **Random JP/KR Quick Pick** — Quickly jump to a fresh Japan or South Korea relay, including automatically after resetting settings.

### Privacy-First Server Directory
- **Live SoftEther / VPN Gate Directory** — Fetches and filters available SSTP servers dynamically with ping, speed, and country filters.
- **Hidden Technical Details** — Hostnames, IP addresses, and port numbers are intentionally hidden on both the **Connect** and **Servers** screens, displaying only country flags, names, and relay status.

### Real-Time Telemetry & Tools
- **Assigned Public Exit IP** — Shows your live public VPN IP address once connected instead of internal `10.x.x.x` tunnel addresses, with copy and refresh support.
- **Live Transfer Rate** — Displays live download (RX) and upload (TX) rates alongside a smooth sparkline chart.
- **Built-in Speed Test** — Measure ping, download, and upload throughput directly from the Connect screen.
- **Compact Live Activity Log** — Scrollable event timeline with a visible scrollbar that auto-scrolls to the latest connection activity.

### Appearance & Navigation
- **Theme Controls** — Quick sun/moon toggle on the top right of the Connect screen plus a **System / Light / Dark** selector in Settings with synchronized status and navigation bars.
- **Navigation Drawer** — Top-left menu containing:
  - **10 How-To Guides** & searchable **FAQ**
  - **VPN Gate** documentation (**Features**, **Limits**, and **Warranties & No Warranties**)
  - **Privacy Policy**, **Terms**, **About**, and **Contact** (`gidor.co` · `info@gidor.co`)
  - **Version & Update Checker** comparing your installed build against the latest release on `gidor.co`

### Settings & Protocol Controls
- **Reset Settings** — Dedicated section to restore all preferences to defaults and automatically pick a new random JP/KR server while preserving your selected theme.
- **SSL / TLS Layer** — Choose TLS version, hostname verification, cipher suites, custom SNI, and custom trusted CA certificate directories.
- **PPP, DNS & Split Tunneling** — Configure MRU/MTU, PAP / MS-CHAPv2 / EAP-MSCHAPv2 authentication, custom DNS, custom routes, and per-app allowed/disallowed routing.
- **Dynamic Port Handling** — Server ports are managed automatically per relay (hidden from manual Settings).

---

## Recent Changes

See [`CHANGELOG.md`](CHANGELOG.md) for the complete history.

- **v1.5 (52)** — Added CI build status badge, rewrote `README.md`, and refreshed all repo images and UI previews.
- **v1.4 (51)** — Added Connect theme toggle and Settings System/Light/Dark picker, automatic 3-retry server fallback, hidden hostnames/IPs/ports on Servers tab, auto JP/KR selection on Reset Settings, unified `BuildConfig.VERSION_NAME` versioning, and automated GitHub Release workflow.
- **v1.3 (50)** — Added navigation drawer (10 How-To guides, FAQ, VPN Gate info, Contact, About, Update Checker), Try Next Server, public exit IP, live TX/RX rate, speed test, compact auto-scrolling Live Activity log, simplified navigation (Profiles & DNS/Port clutter removed), Reset Settings, and Mondiad bottom banner integration.

---

## Downloads & Automated Releases

Pre-built APKs are published automatically to the [**Releases page**](https://github.com/panahdaud/Gidor/releases) via GitHub Actions (`.github/workflows/release.yml`).

### How Automatic Releases Work
1. Update `versionCode` and `versionName` in `app/build.gradle` (single source of truth for all in-app version labels and the update checker).
2. Commit and push to `main` (or `master`).
3. GitHub Actions checks whether tag `v<versionName>` exists. If it is new, it automatically builds the APKs, creates the git tag, generates release notes, and attaches:
   - `open-sstp-v<versionName>-debug.apk` (installable debug-signed APK)
   - `open-sstp-v<versionName>-unsigned.apk` (unsigned release build)

You can also trigger a build manually anytime from the **Actions → Release APK** tab using **Run workflow**.

---

## Build from Source

### Prerequisites
- JDK 17+
- Android SDK (`compileSdk 36`, `targetSdk 36`, `minSdk 23`)

### Commands
```bash
git clone https://github.com/panahdaud/Gidor.git
cd Gidor
./gradlew assembleDebug
```

The compiled APK will be written to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Tech Stack

| Component | Technology |
| :--- | :--- |
| **Language** | Kotlin `2.2.10` |
| **UI** | Jetpack Compose · Material Design 3 |
| **State & Async** | ViewModel · StateFlow · SharedFlow · Coroutines |
| **Protocol** | MS-SSTP over SSL/TLS & PPP (SoftEther / VPN Gate) |
| **Build** | Gradle `9.7.0` · Android Gradle Plugin `9.3.1` |
| **CI / CD** | GitHub Actions (`release.yml`) |

---

## Contact & Support

- **Website:** [gidor.co](https://gidor.co)
- **Email:** [info@gidor.co](mailto:info@gidor.co)
- **Issues:** [github.com/panahdaud/Gidor/issues](https://github.com/panahdaud/Gidor/issues)

---

## Credits & License

Licensed under the [MIT License](LICENSE). Use this software at your own risk.

Built on top of the open-source [Open-SSTP-Client](https://github.com/kittoku/Open-SSTP-Client) MS-SSTP engine by **kittoku** and volunteer relays provided by [VPN Gate](https://www.vpngate.net/) / [SoftEther VPN](https://www.softether.org/).
