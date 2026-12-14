# SimpleShell

**A Windows 7–inspired desktop for Android. Written in Java.**

I rewrote the parts of the Windows desktop I actually use. Start menu, taskbar, Explorer, Control Panel, Task Manager, snapping, and enough little apps to get something done. Android supplies the graphics stack, WebView, codecs, and network services. I wrote the desktop. If you came here to ask whether this contains an operating system, go back one sentence and give it another shot.

## Install it

Download the APK under **Assets** and open it on your Android device. The **Source code** ZIP is right there too, which I appreciate makes this a two-option exam. Pick the APK. [SimpleShell Releases](https://github.com/ZoKLav/SimpleShell/releases)

- **Package** `com.zoeykl.simpleshell`
- **Android** 9 or newer, API 28 minimum and API 34 target
- **Updates** Android checks that the installed app and update have matching signatures. Tapping Install harder has no bearing on cryptography.
- **Phone layouts** SimpleShell follows Android rotation and keeps the system bars. The Control Panel breadcrumb opens navigation in narrow windows, and SimpleFiles puts its sidebar shortcuts under **Locations**.

Root is optional for the built-in desktop and apps. Features that use `su` need a grant for **SimpleShell itself**. If your computer’s ADB shell has root, congratulations to your computer’s ADB shell.

## Where everything is

| To use | Open |
|---|---|
| Apps, pinned programs, and search | **Start** |
| Files, folder tabs, and Quick Look | **SimpleFiles** |
| Accent, wallpaper, Start orb, window chrome, taskbar, and clock | **Control Panel → Personalization** |
| Performance, process lists, and app controls | **Task Manager** from Start, the tray overflow, or `Ctrl+Shift+Esc` |
| Notification access, folder permissions, widget binding, and intent names | **Control Panel → Android integration** |
| Android Home selection and boot launch | **Control Panel → Home and startup** |
| Third-party app hosting and launch diagnostics | **Control Panel → App hosting** |
| Nearby networks, saved Wi-Fi profiles, and connection details | **Network and Sharing Center** from the tray’s network flyout |
| Battery, charging, and battery saver | **Power Options** from the battery icon |
| Brightness, screen timeout, and Android animation speeds | **Control Panel → Display → Brightness and Sleep** |
| Media, ring, and alarm volume | **Control Panel → Hardware and Sound → Sound** |
| Photo editing | **SimpleEditor** from Start or **Edit** in the photo viewer |
| Desktop widgets | **Widgets** in Start |
| Active notifications and **Clear all** | The **bell**. The **clock** opens the calendar. Yes, they are separate buttons. |
| Clipboard, file and web shortcuts, and desktop folders | Right-click or long-press empty desktop space |

The desktop includes a tabbed browser, Calculator, Notepad, Run, System Information, the **SimpleGallery** media library, the Paint-style **SimpleEditor**, and a WMP-inspired **SimplePlayer**. No Microsoft artwork is bundled. Microsoft can keep its artwork. I wanted the desktop.

### App windows

**Start opens apps inside SimpleShell by default.** Built-in tools run directly in Java. Third-party hosting needs a working root grant for SimpleShell and device support for launching apps on its private virtual displays. SimpleShell requests a fullscreen app task within that display and starts activities that declare landscape orientation in a wider pane. Android can accept a launch and still put the task elsewhere.

The far-left **↗ Open externally** button is available on every hosted app window, even when the launch fails. It requests a launch on the main Android display. A failed host window closes when Android accepts the external launch request. A running host window closes if SimpleShell detects a visible task for that app on the main display. You can also choose **Open externally** from an installed app’s Start menu entry. If SimpleShell detects a Moto Secure App Locker redirect, it names the redirect and points you to the external launch for Android’s unlock flow.

SimpleShell asks Android to reuse the app's task on the chosen display. The diagnostic log distinguishes a task that moved off the hosted display from a separate matching task. Android still decides where follow-up launches from hosted apps go. If you get a blank hosted window, open **Control Panel → App hosting → Diagnostic log** and copy the relevant lines. Include the app name, SimpleShell version, and Android build. If the entire report is “it doesn’t work,” you’ve submitted a mood. I need the log.

### Files and shortcuts

SimpleFiles lives inside the shell. Open folders in tabs, switch between Details and Icons, sort, search the current folder by filename, and use the command bar to cut, copy, paste, rename, or share items. You can also pin a folder. Press `Space` on a selected item for Quick Look. It previews text, images, and PDF pages. A PDF supplied by a document provider can use a temporary local copy up to 48 MiB.

**Workspace** is private to SimpleShell. Use **Selected folder** to choose a folder through Android, or grant **Shared storage** access when you want to browse outside Workspace. File access depends on what Android or the provider actually granted. There is no checkbox here that changes the meaning of permission denied.

Drag a file onto the desktop to make a shortcut. Drag shortcuts onto a desktop folder to group them. The folder is a group of links. Removing a shortcut leaves the actual file alone. **Delete in SimpleFiles is permanent. I deliberately left out a Recycle Bin. Read the dialog before you press the button.**

The shell clipboard shares file selections across SimpleFiles tabs. Pasting in SimpleFiles copies or moves the files. Pasting on the desktop makes shortcuts. The clipboard panel can also keep text snippets you explicitly save for the session.

The sidebar and **Locations** menu link to Control Panel, Network, and System. The path field also accepts `control:Display` and locations such as `Control Panel\Network and Internet\Wireless Properties`. Android Back follows folder and Control Panel history and leaves the window open at the start of that history.

### Pictures, music, and the Internet

- **SimpleGallery** opens the media library first. Browse or search indexed images, videos, shared folders, and Workspace media. Opening an image here or from SimpleFiles fills the desktop work area. Pinch or double-tap to zoom, or swipe between photos. If nothing appears, try **Photo access…** or **Add folder…**. Android makes me ask before I look through your photos, which seems reasonable given how this is going.
- **SimpleEditor** opens from Start, a photo’s context menu, or **Edit** in the viewer. Crop, rotate, draw, fill, add text, undo, and **Save copy…** as a PNG in Workspace. Large images are downsampled for editing.
- **SimplePlayer** plays local audio. Pick a music library with **Folder…**, which uses its own folder grant. You can also open an individual audio file from SimpleFiles. Search the library, browse Songs, Albums, or Artists, then use Now Playing, Play Queue, and the visualizer in a desktop window. The shell reuses my player UI and visualization. The standalone app keeps its own media service, EQ, and playlist editor.
- **Browser** is a tabbed WebView inside the desktop. It uses its own browsing data and sign-ins. Downloads and links that require an external handler are blocked.

### Root, Wi-Fi, and Android Home

The tray’s Wi-Fi flyout shows connection status and signal strength. **Network and Sharing Center** opens nearby and saved networks, the hidden-network form, and wireless properties with IP, gateway, DNS, and proxy details. SimpleShell distinguishes a denied root grant from Android rejecting a Wi-Fi command. Enterprise Wi-Fi and advanced profile edits still go through Android Settings. **Turning Wi-Fi off can disconnect wireless ADB or scrcpy.** If you’re currently using Wi-Fi to reach the button that turns Wi-Fi off, take a moment with that information.

Task Manager’s **Performance** tab shows total CPU usage, a graph per core, and receive and transmit traces for each network interface. Wi-Fi, cellular, and `eth0` have entries even when disconnected or absent. Twenty interfaces can belong to a phone with two radios. Your carrier and kernel have been busy. **Enable root stats** gives SimpleShell access to process data and counters that Android otherwise restricts. **End app…** force-stops eligible apps, and **Details** can end eligible individual processes.

Notification clearing uses Android's notification listener permission and works without root when Android grants access. **Clear all** clears dismissible entries. System and ongoing notifications may stay. **Android integration** can also ask root to grant or revoke access for SimpleShell’s listener for the current Android user.

Android decides whether to grant SimpleShell the Home role. The **Android Home chooser** under **Control Panel → Home and startup** can request it without root. That page also offers root actions to set or restore the default Home app. **Launch at boot** is off by default and uses root when enabled.

### Control Panel, displays, and widgets

The Control Panel has Category, Large icons, and Small icons views, plus search, breadcrumbs, and history. The desktop’s right-click or long-press menu links to Control Panel, Display settings, and Personalization. Context menus open near what you clicked or pressed. The rows already look like controls before you hover, a concession to the reality that fingers aren’t mice.

**Display** lists the resolutions and refresh rates Android reports and requests the one you select. Android still has the final say. **Hosted App Displays** shows the private render surfaces used by embedded apps, with their actual render size and DPI. Render scale and density can be changed there. **Widgets** gives you a searchable gallery with provider previews or app icon fallbacks. Android handles widget binding and setup.

**Personalization** keeps the accent and Glass/Matte switch separate. The gloss is on the frames and headers. Control Panel icon badges share the selected accent, and folder and document icons follow it unless you choose a separate palette in File Explorer Options.

### Power and device controls

The tray battery shows the charge level and a plug when external power is connected. **Power Options** reports Android’s charging state, battery health, voltage, temperature, current, remaining charge and energy, and time to full when available. **System Information** shows device, memory, storage, display, SoC, CPU, GPU, and sensor details as far as the phone lets it. An unavailable sensor reading is the phone withholding a number. I could make one up if that would help.

**Sound** adjusts media, ring, and alarm volume. **Brightness and Sleep** uses Android’s **Modify system settings** permission. **System Animations** requires `WRITE_SECURE_SETTINGS`. Battery saver is a separate root action. Owning the phone and having permission to change a setting are two different facts, a distinction Android is happy to explain at whatever length your afternoon permits.

```sh
adb shell pm grant com.zoeykl.simpleshell android.permission.WRITE_SECURE_SETTINGS
```

### Keyboard shortcuts

**Win** means the keyboard's Meta key, when Android passes it through.

| Shortcut | Action |
|---|---|
| `Win+E` | Open SimpleFiles |
| `Win+R` | Run a listed app or desktop tool |
| `Win+V` | Open the clipboard panel |
| `Win+D` | Show desktop |
| `Win+Space` | Open Start |
| `Win+←` / `Win+→` | Snap the active window to a half |
| `Win+↑` / `Win+↓` | Maximize / restore or minimize |
| `Ctrl+T`, `Ctrl+W`, `Ctrl+Tab` | Create, close, or switch tabs in Browser and SimpleFiles |
| `Space` | Open or close Quick Look in SimpleFiles |
| `Ctrl+Shift+Esc` | Open Task Manager |

Dragging a title bar to the top, a side, or a corner also snaps the window. Double-click the title to maximize or restore. In Personalization, the Start orb accepts transparent PNGs and muted, looping VP8/VP9 WebMs. PNG keeps its alpha. WebM transparency depends on the device's Android WebView renderer.

<h2>Screenshots</h2>

<h3>Portrait</h3>
<table>
  <tr>
    <td><img src="screenshots/portrait/Screenshot_20261211-150457_SimpleShell.png" width="240" alt="SimpleShell portrait at 15:04:57"></td>
    <td><img src="screenshots/portrait/Screenshot_20261211-150516_SimpleShell.png" width="240" alt="SimpleShell portrait at 15:05:16"></td>
    <td><img src="screenshots/portrait/Screenshot_20261211-150526_SimpleShell.png" width="240" alt="SimpleShell portrait at 15:05:26"></td>
  </tr>
  <tr>
    <td><img src="screenshots/portrait/Screenshot_20261211-151354_SimpleShell.png" width="240" alt="SimpleShell portrait at 15:13:54"></td>
    <td><img src="screenshots/portrait/Screenshot_20261211-151546_SimpleShell.png" width="240" alt="SimpleShell portrait at 15:15:46"></td>
    <td><img src="screenshots/portrait/Screenshot_20261211-162854_SimpleShell.png" width="240" alt="SimpleShell portrait at 16:28:54"></td>
  </tr>
</table>

<h3>Landscape</h3>
<table>
  <tr>
    <td><img src="screenshots/landscape/Screenshot_20261211-162422_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:24:22"></td>
    <td><img src="screenshots/landscape/Screenshot_20261211-162426_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:24:26"></td>
  </tr>
  <tr>
    <td><img src="screenshots/landscape/Screenshot_20261211-162612_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:26:12"></td>
    <td><img src="screenshots/landscape/Screenshot_20261211-162730_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:27:30"></td>
  </tr>
  <tr>
    <td><img src="screenshots/landscape/Screenshot_20261211-162804_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:28:04"></td>
    <td><img src="screenshots/landscape/Screenshot_20261211-162812_SimpleShell.png" width="360" alt="SimpleShell landscape at 16:28:12"></td>
  </tr>
</table>

The built-in file manager and glass styling draw on my [SimpleFiles](https://github.com/ZoKLav/SimpleFiles) and [SimpleLock](https://github.com/ZoKLav/SimpleLock) work. The gallery browsing, decoders, zoom, and editor derive from my [SimpleGallery](https://github.com/ZoKLav/SimpleGallery) project at `bc945d6a20ccad7096f40d26ecd09ab1300fb9b5`. The music library, player views, and visualizer derive from my [SimplePlayer](https://github.com/ZoKLav/SimplePlayer) project at `0d17f772a650063f6786b82ccfff74dfd4902625`.

## License

SimpleShell is distributed under my No Faults Software License, Version 1.0. The license has the terms. An APK on your phone does not come with a personal help desk. [No Faults Software License](https://github.com/ZoKLav/no_fault_license)

[Full changelog](CHANGELOG.md)
