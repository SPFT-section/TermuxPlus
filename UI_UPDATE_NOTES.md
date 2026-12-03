# TermuxPlus Pixel Dark UI update

This update changes only the TermuxPlus companion-screen presentation layer.

Changed files:
- `app/src/main/java/com/termux/plus/PlusUi.java`
- `app/src/main/res/values/plus_colors.xml`
- `app/src/main/res/values/plus_styles.xml`

Visual direction:
- Pixel Dark navy background
- Cyan primary actions and purple/cyan-inspired terminal palette
- Thin indigo borders, compact cards, monospace typography
- Dark app bars/system bars and matching buttons

No Terminal/Shell execution, API implementation, permission handling, Boot Manager,
package management, bootstrap, manifests, or configuration logic was intentionally changed.
The original Termux terminal activity theme is left untouched.

Build verification:
- Edited XML resources parsed successfully.
- Gradle APK build could not be completed in this environment because the Gradle
  distribution is not cached and external network access is unavailable.

## v1.2 – Pixel Dark brand board match (TermuxPlus name kept)

- Palette matched to the brand board: bg `#0B0F1A`, cyan `#00E5FF`, purple `#8A2BE2`, gray `#6B7280`, text `#E6E9FF`.
- `PlusUi`: square pixel-style corners, 2dp indigo borders, window title bar (3 dots + `_ □ ✕`), cursor block on titles.
- Terminal screen: dark theme (status/nav bar, drawer, extra keys, session list, scrollbar) – light drawer removed.
- Terminal default color scheme: Pixel Dark ANSI palette, cyan cursor (user `colors.properties` still overrides).
- Launcher icon: gradient `>_` terminal frame on dark background (adaptive + legacy PNGs).
- Not changed: app name (TermuxPlus), bootstrap, shell, API and permission logic.

## v1.3 – Real pixel look

- Bundled the VT323 pixel font (SIL OFL, see `licenses/OFL_VT323.txt`) in `res/font/vt323.ttf`.
- Companion screens use VT323 (Thai text falls back to the system font); text sizes raised because the font renders small.
- Cards, buttons and badges are drawn as pixel boxes: 2dp pixels, stepped corners, no anti-aliasing.
- Terminal uses VT323 by default and starts ~35% larger; `~/.termux/font.ttf` and a saved font size still override it.
- Session drawer list uses the pixel font.

## v1.4 – Pixel icons and GUI

- `tools/gen-pixel-icons.py` generates all pixel-art icons: terminal, gear, bolt, folder, sparkle, grid, plus, cursor, keyboard, lock, play, check (`ic_px_*`), the logo, and the launcher icon (adaptive, monochrome and legacy PNGs).
- Drawer settings / new-session icons and the service notification icon are pixel art.
- Buttons on the companion screens carry pixel icons; Home has the pixel logo header and a segmented pixel progress bar for setup status.
- Drawer buttons and dialogs use stepped-corner pixel boxes.
