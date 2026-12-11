# SimpleShell

**A Windows 7–inspired desktop for Android. Written in Java.**

I rewrote the parts of the Windows desktop I actually use. Start menu, taskbar, Explorer, Control Panel, Task Manager, snapping, and enough little apps to get something done. The signed 0.15 APK comes in at **278,999 bytes**.

A thousand copies would take up about **266 MiB**. Microsoft, if you need a meeting to work out how I fit the Start menu in there, make it a short one.

Android supplies the graphics stack, WebView, codecs, and network services. I wrote the desktop that sits on top of them. If you came here to ask whether this APK contains an operating system, read the previous sentence again.

0.15 builds on 0.11 and keeps third-party app launches inside the desktop by default. It asks Android to reuse app tasks when opening them inside or outside the shell.

## Install it

**Install `SimpleShell.apk` from the ZIP.** The same ZIP includes the Java source and build materials. If you tapped a folder named `app` and nothing installed, congratulations on opening a folder.

- **Package** `com.zoeykl.simpleshell`
- **Android** 9 or newer, API 28 minimum and API 34 target
- **Updates** The APK is signed with my original SimpleShell key for in-place updates. Android checks the signature. Repeatedly tapping Install has no bearing on cryptography.
- **Phone layouts** The shell follows Android rotation and keeps the system bars. In narrow windows, Control Panel uses a **Categories** menu and SimpleFiles uses a **Places** menu.

Root is optional for the built-in desktop and apps. Root controls need a working `su` grant for **SimpleShell itself**. If your computer's ADB shell has root, you've established that your computer's ADB shell has root.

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
| Nearby and saved Wi-Fi networks | The **network icon** in the tray |
| Active notifications and **Clear all** | The **bell**. The **clock** opens the calendar. Yes, they are separate buttons. |
| Clipboard, file and web shortcuts, and desktop folders | Right-click or long-press empty desktop space |

The desktop includes a tabbed browser, Calculator, Notepad, Run, System Information, the **SimpleGallery** media library and editor, and a WMP-inspired **SimplePlayer**. No Microsoft artwork is bundled. Microsoft can keep its artwork. I wanted the desktop.

### App windows

**Start opens apps inside SimpleShell by default.** Built-in tools run directly in Java. Third-party hosting needs a working root grant for SimpleShell and device support for launching apps on its private virtual displays. SimpleShell requests a fullscreen app task within that display and starts activities that declare landscape orientation in a wider pane. Android can accept a launch and still put the task elsewhere.

The far-left **↗ Open externally** button is available on every hosted app window, even when the launch fails. It requests a launch on the main Android display. A failed host window closes when Android accepts the external launch request. A running host window closes if SimpleShell detects a visible task for that app on the main display. You can also choose **Open externally** from an installed app’s Start menu entry. If SimpleShell detects a Moto Secure App Locker redirect, it names the redirect and points you to the external launch for Android’s unlock flow.

SimpleShell asks Android to reuse the app's task on the chosen display. The diagnostic log distinguishes a task that moved off the hosted display from a separate matching task. Android still decides where follow-up launches from hosted apps go. If you get a blank hosted window, open **Control Panel → App hosting → Diagnostic log** and copy the relevant lines. Include the app name, SimpleShell version, and Android build. If the entire report is “it doesn't work,” I have exactly as much information as I had before you wrote it.

### Files and shortcuts

SimpleFiles lives inside the shell. Open folders in tabs, switch between Details and Icons, sort, search the current folder by filename, and use the command bar to cut, copy, paste, rename, or share items. You can also pin a folder. Press `Space` on a selected item for Quick Look. It previews text, images, and PDF pages. A PDF supplied by a document provider can use a temporary local copy up to 48 MiB.

**Workspace** is private to SimpleShell. Use **Selected folder** to choose a folder through Android, or grant **Shared storage** access when you want to browse outside Workspace. File access depends on what Android or the provider actually granted. There is no checkbox here that changes the meaning of permission denied.

Drag a file onto the desktop to make a shortcut. Drag shortcuts onto a desktop folder to group them. The folder is a group of links. Removing a shortcut leaves the actual file alone. **Delete in SimpleFiles is permanent. I deliberately left out a Recycle Bin. Read the dialog before you press the button.**

The shell clipboard shares file selections across SimpleFiles tabs. Pasting in SimpleFiles copies or moves the files. Pasting on the desktop makes shortcuts. The clipboard panel can also keep text snippets you explicitly save for the session.

### Pictures, music, and the Internet

- **SimpleGallery** opens the media library first. Browse or search indexed images, videos, and Workspace media. The library also has a folder view and media filters. Open and zoom an image, play a video, or crop, rotate, draw, fill, add text, undo, and save a PNG copy to Workspace. Big images are downsampled for editing. If the grid is empty, **Photo access…** asks Android for media permission and **Add folder…** opens Android’s folder picker. Workspace is available without either grant. The browsing, playback, and editing happen in the shell.
- **SimplePlayer** plays local audio. Pick a music library with **Folder…**, which uses its own folder grant. You can also open an individual audio file from SimpleFiles. Search the library, browse Songs, Albums, or Artists, then use Now Playing, Play Queue, and the visualizer in a desktop window. The shell reuses my player UI and visualization. The standalone app keeps its own media service, EQ, and playlist editor.
- **Browser** is a tabbed WebView inside the desktop. It uses its own browsing data and sign-ins. Downloads and links that require an external handler are blocked.

### Root, Wi-Fi, and Android Home

The root Wi-Fi panel can scan, join supported nearby or hidden networks, forget saved networks, and turn the radio on or off. Enterprise Wi-Fi still goes through Android Settings. Android Settings is also available when the device restricts direct Wi-Fi control. **If your ADB or scrcpy session uses Wi-Fi, turning Wi-Fi off can disconnect it.** I am writing this down because the button says exactly what it does and somebody will still ask.

Task Manager’s **Performance** tab shows device stats. Process lists, CPU counters, and process controls need **Enable root stats** and a working root grant. **End app…** can force-stop eligible apps. The **Details** tab can kill eligible individual processes. SimpleShell itself is excluded from both actions.

Notification clearing uses Android's notification listener permission and works without root when Android grants access. **Clear all** clears dismissible entries. System and ongoing notifications may stay. **Android integration** can also ask root to grant or revoke access for SimpleShell’s listener for the current Android user.

Android decides whether to grant SimpleShell the Home role. The **Android Home chooser** under **Control Panel → Home and startup** can request it without root. That page also offers root actions to set or restore the default Home app. **Launch at boot** is off by default and uses root when enabled.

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

[Full changelog](CHANGELOG.md)

— ZoeyKL
