# Changelog

All notable changes to Open SSTP are documented in this file.

## v1.4 (51)
- Added a light/dark theme toggle on the Connect screen and a System/Light/Dark picker in Settings with synced system bars.
- Added automatic fallback to the next available server when a connection attempt fails (up to 3 retries).
- Hidden server hostnames, IP addresses, and ports in the Servers tab to match the Connect screen.
- Automatically selects a random JP/KR server after Reset Settings while preserving your theme preference.
- Enabled Mondiad banner demo mode temporarily to verify the bottom banner layout.
- Unified app display version with `app/build.gradle` (`BuildConfig.VERSION_NAME`) and added automated GitHub Release workflow (`.github/workflows/release.yml`).

## v1.3 (50)
- Added hamburger menu with Privacy Policy, Terms, FAQ, 10 How-To guides, Limits, Features, Warranties, Contact (`gidor.co` / `info@gidor.co`), About, and Version update checker.
- Added Try Next Server button, public exit IP display, live TX/RX rate, speed test, and compact auto-scrolling Live Activity log with scrollbar.
- Hidden DNS server on Connect screen, Profiles tab/shortcut, and Port Number in Settings; added Reset Settings section.
- Added Mondiad bottom banner ad on the Connect screen.
