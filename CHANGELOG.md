# SimpleShell changelog

## 0.16.8 - Power and device controls

- Replaced the tray battery icon with an upright gauge and plug indicator. Added a live battery flyout and detailed Power Options for charging, health, electrical readings, and time to full.
- Added media, ring, and alarm volume controls, brightness and timeout controls, root battery saver, and animation scales with `WRITE_SECURE_SETTINGS`.
- Added SoC, board, CPU-frequency, GPU, OpenGL ES, kernel, and sensor readings to System Information where available.

## 0.16.7 - Photo viewer and SimpleEditor

- Open photos from SimpleGallery, SimpleFiles, and file shortcuts in a maximized viewer. Keep Quick Look available for previews.
- Exposed the built-in Paint-style editor as **SimpleEditor** from Start, Run, the viewer, and photo context menus. Kept **Save copy…** visible on narrow screens.

## 0.16.6 - Interface graphs and consistent accent

- Added total and per-core CPU graphs. Added receive and transmit traces for each network interface, with entries for Wi-Fi, cellular, and eth0 when disconnected or absent.
- Made Control Panel icon badges use one desktop accent. Carried the Wi-Fi, Control Panel, SimpleFiles, display, theme, navigation, and menu changes into a build based on the supplied source archive.

## 0.16.5 - Quieter menus

- Softened repeated menu rows, settings controls, and widget cards with subtler gradients, outlines, and selection colors. Concentrated brighter reflections on frames and headers.

## 0.16.4 - Widget picker and submenus

- Replaced the text-only widget list with search, provider previews, and app icon fallbacks.
- Updated context menus, Start, tray flyouts, and settings pickers with visible resting styles and larger touch controls.

## 0.16.3 - Control Panel and Back navigation

- Refined Control Panel category cards, applet controls, theme previews, and switches for touch use.
- Made Android Back follow Control Panel and SimpleFiles history and keep windows open at the beginning of that history.

## 0.16.2 - Glass finish and file icon colors

- Restored brighter glass reflections, rims, and custom frame styling. Made Glass and Matte independent of the selected color.
- Made folder and document icons follow the desktop accent by default. Kept the separate palette in File Explorer Options.

## 0.16.1 - Accent coverage and context menus

- Applied the selected accent to glass surfaces, borders, reflections, window controls, the taskbar, and the default Start orb.
- Added anchored glass context menus with grouped actions and 48 dp touch rows on the desktop, taskbar, Start, SimpleFiles, and in the gallery.

## 0.16 - Control Panel, networking, and displays

- Added category, large-icon, and small-icon views with search, breadcrumbs, and page history. Added links from SimpleFiles, the desktop menu, and Run.
- Added Network and Sharing Center, nearby and saved Wi-Fi pages, a hidden-network form, and wireless properties for IP, gateway, DNS, and proxy.
- Added six theme previews, supported display mode requests, and private hosted display inspection with adjustable render scale and DPI.

## 0.15.2 - Wi-Fi theme

- Restyled the Wi-Fi flyout with SimpleShell’s dark glass and accent colors.

## 0.15.1 - Wi-Fi flyout and root access

- Moved the network list to a flyout above the right side of the taskbar.
- Removed the extra root Wi-Fi opt-in and reported root denial separately from Android Wi-Fi command failures.

## 0.15 - App task reuse

- Removed forced duplicate tasks from both hosted and explicit external launches. Each still requests its destination display.
- Logged task IDs and same-app top activities so a separate task and a moved hosted task are distinguishable.

## 0.14 - Hosted app launches

- Added **Open externally** at the far left of hosted title bars, with a direct launch on the main Android display.
- Recognized Motorola App Locker redirects and kept the standard Android unlock flow available through the external action.
- Requested fullscreen tasks within each private virtual display, started declared landscape activities in wider panes, and kept display dimensions and density stable as the startup strip disappears.
- Added task placement diagnostics after launching and when Android takes focus after interacting with a hosted app. Same-package activities and aliases now count as placement matches. A launch that never draws can also report a fresh Android crash or ANR for that app.

## 0.13 - Rebuilt from 0.11

- Rebased on the supplied 0.11 source archive and kept its package and signing key. Version code 13 can update existing 0.11 and 0.12 installs.
- Kept hosted third-party app windows as the default. The Android launch route remains an explicit action in the app menu and host failure screen.
- Removed headset-specific onboarding text, VR program discovery, and OEM configuration diagnostics from the generic build. Android launchers, Home selection, and permission controls remain.
- Removed the forced landscape orientation and kept Android system bars. Added compact navigation for Control Panel and SimpleFiles.
- Added a real SimpleGallery library pane with media permissions, folder access, image and video browsing, search, filters, and Workspace integration. Reused the original indexed and document-tree scanner, zoom view, image decoders, image metadata helpers, and drawing editor. The file picker supplies access; selecting Gallery in Start opens the library.
- Reworked SimplePlayer with its upstream tab pills, input field, labeled playback buttons, gradients, artwork presentation, type styles, and fallback visualizer. Used a library sidebar, central pane, optional right-hand queue, and bottom transport. Kept the existing local playback path.
- Preserved built-in app pins and desktop positions during Browser key migration.

## 0.11 - Wi-Fi, Start orb, and SimplePlayer

- Added root Wi-Fi scanning, toggle, joins, and saved-network removal.
- Added bulk clearing of dismissible notifications, custom PNG and looping WebM orbs, and the first embedded SimplePlayer.
- Added song, album, and artist browsing, playback controls, and a play queue.

## 0.10 - Snap, shortcuts, and editing

- Added snapping, draggable desktop shortcuts, desktop folders, and a shared clipboard.
- Added Quick Look for images, text, and PDFs, plus the embedded SimpleGallery editor and configurable window chrome.

## 0.9 - Control Panel and accessories

- Added searchable Control Panel categories and icon views, personalization options, and Start icon clipping.
- Added Calculator, Notepad, Run, System Information, and File Explorer options.

## 0.8 - Tabs and file commands

- Added Browser and SimpleFiles tabs, the file command ribbon, tray overflow and icon pinning.
- Added per-PID process termination with confirmation and identity checks.

## 0.7 - Browser, taskbar tray, and Task Manager

- Added a self-contained browser, system tray indicators, calendar, and process/performance views.

## 0.6 - Launch target discovery

- Preserved the Android launch action and corrected Settings and browser routing.

## 0.5 - Hosted-window diagnostics

- Kept the display visible during startup and reported task placement on first-frame timeout.

## 0.4 - Red glass and diagnostics

- Added the red-and-charcoal default, rebuilt Start click handling, and added persistent diagnostic logging and Android permission controls.

## 0.3 - Built-in desktop files

- Added a native SimpleFiles-style pane, desktop dialogs, and improved hosted application launch and input sequencing.

## 0.2 - Glass and private displays

- Added the glass Start orb and experimental in-shell app hosting on private virtual displays.

## 0.1 - First desktop

- Added the Java desktop, Start menu, taskbar, widgets, resizable windows, and early root Home and window experiments.
