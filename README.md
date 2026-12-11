# SimpleShell

## Install it

Install `SimpleShell.apk`. The ZIP contains source and build materials. A folder full of Java files is not an installer.

- Package `com.zoeykl.simpleshell`
- Android 9 or later. Minimum API 28, target API 34.
- Signed with the original SimpleShell key for in-place updates.
- Standard Android rotation and status/navigation bars. Narrow screens use compact Control Panel and file navigation.

## Desktop and apps

**Start opens apps in SimpleShell windows.** Built-in tools run directly in Java. Third-party hosting needs a working root grant for this app and an Android build that lets the target use the private virtual display. A root ADB session on your computer is a different thing.

The far-left **↗ Open externally** button is available on every hosted app window, including failed launches. It opens the app on the main Android display and closes a running shell window after the app is observed on the main display. The Start entry menu has the same Android launch action. If Moto Secure's App Locker intercepts an embedded launch, SimpleShell names the redirect so you can open the app normally through Android. The shell asks Android to reuse the app task on the chosen display so it does not deliberately create a duplicate task. The launch log distinguishes a task that moved off the hosted display from a separate matching task. Android still decides where follow-up launches from hosted apps go.

| Open | What it does |
|---|---|
| SimpleFiles | Tabbed file manager, copy and move, file sharing, desktop shortcuts, and Quick Look for text, images and PDFs. Delete is permanent. |
| SimpleGallery | Browse indexed images, videos, folders and Workspace media. Open and zoom an image, play a video, or edit a PNG copy in the desktop. |
| SimplePlayer | Browse songs by artist and album, search the local library, see the play queue, and use the player and visualizer in a desktop window. |
| Browser | Tabbed WebView inside SimpleShell. Its data and sign-ins are separate from other browsers. |
| Control Panel | Home selection, permissions, appearance, app hosting and its diagnostic log. |
| Task Manager | Running processes, device stats, and root process controls. Protected processes and the shell are excluded from the ordinary kill action. |

### SimpleGallery and SimplePlayer access

**SimpleGallery opens the media library first.** If the grid is empty, use **Photo access** to allow Android media access, **Add folder** to grant a folder, or browse Workspace. The system picker is used for access grants, which are optional. Library browsing, zoom, video playback, and editing run in the shell.

**SimplePlayer** uses its own local folder grant. Choose **Folder…**, or open an audio file from SimpleFiles. This pane reuses SimplePlayer's original UI elements and visualization in a desktop layout. The standalone player keeps its separate media service, EQ, and playlist editor.

### Root and system controls

Root is optional for the shell, built-in apps, Android Home selection, and listener-based notification clearing. I strongly recommend it for hosting third-party app windows, direct Wi-Fi management, and process controls. You can open Android settings when a device restricts those features. Turning Wi-Fi off will disconnect wireless ADB or scrcpy if they're using it. This is what “off” does.

Android decides whether it will grant the Home role. Use **Control Panel → Home and startup**. A launcher role, app-window hosting, and root permissions are three separate things.

### Appearance and keyboard

Personalization controls wallpaper, colors, Start orb, title-bar and border details, the taskbar, and snapping. PNG orb transparency is preserved. Animated VP8/VP9 WebM support and its alpha depend on Android WebView.

| Shortcut | Action |
|---|---|
| `Win+E` | SimpleFiles |
| `Win+R` | Run |
| `Win+V` | Clipboard |
| `Win+D` | Show desktop |
| `Win+Arrow` | Snap, maximize, restore, or minimize |
| `Ctrl+T`, `Ctrl+W`, `Ctrl+Tab` | Create, close, or switch tabs in SimpleFiles and Browser |
| `Space` | Quick Look in SimpleFiles |
| `Ctrl+Shift+Esc` | Task Manager |

Gallery browsing, decoders, zoom, and editor code derive from [SimpleGallery](https://github.com/ZoKLav/SimpleGallery) at `bc945d6a20ccad7096f40d26ecd09ab1300fb9b5`. The music library, player view builders, and visualizer derive from [SimplePlayer](https://github.com/ZoKLav/SimplePlayer) at `0d17f772a650063f6786b82ccfff74dfd4902625`. The shell also carries forward code and design work from my [SimpleFiles](https://github.com/ZoKLav/SimpleFiles) and [SimpleLock](https://github.com/ZoKLav/SimpleLock) projects.

[Changelog](CHANGELOG.md)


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
