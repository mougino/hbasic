# hBasic

## 1. About

**hBasic** is an Android BASIC interpreter forked from [RFO-BASIC!](https://github.com/RFO-BASIC/Basic) v01.91 (originally created by Paul Laughton) and updated by humpty to maintain compatibility with modern Android versions.

* **Project Homepage & Documentation:** [hBasic on Humpty Promotes](https://humpity.github.io/promotes/rfo-basic/hbasic/hbasic.html)
* **Source Repository:** [hBasic Source Archive](https://humpity.github.io/promotes/rfo-basic/hbasic/repository/)

---

## 2. License

Like the upstream RFO-BASIC! project, **hBasic** is free software licensed under the **GNU General Public License v3.0 (GPLv3)**. See the [GNU GPL v3 License](https://gnu.org) for full terms and conditions.

---

## 3. How to Build (Visual Studio Code on Windows)

Follow the steps below to build the project in **Visual Studio Code** ([powerful and free editor](https://code.visualstudio.com/)) using Gradle, without installing Android Studio.

### 3.1 Required Tools

1. **Java Development Kit (JDK 11)**
   * Download and install **Eclipse Adoptium Temurin JDK 11 (Windows x64 `.msi`)** from [Adoptium Releases](https://adoptium.net).
   * Ensure the installer sets `JAVA_HOME` (e.g., `C:\Program Files\Eclipse Adoptium\jdk-11.x.x.x-hotspot`) and adds `%JAVA_HOME%\bin` to your user `Path`.

2. **Android SDK Command-Line Tools & Packages**
   * Download the Windows **Command line tools only** `.zip` from the [Android Studio Downloads Page](https://android.com).
   * Extract it so the folder structure matches:
     ```text
     C:\Android\Sdk\cmdline-tools\latest\bin\
     ```
   * Set the following **User Environment Variables**:
     * `ANDROID_HOME` = `C:\Android\Sdk`
     * Add `C:\Android\Sdk\cmdline-tools\latest\bin` and `C:\Android\Sdk\platform-tools` to your `Path`.
   * Install the required SDK platform, platform tools, and build tools:
     ```powershell
     android sdk install "platform-tools" "platforms;android-33" "build-tools;33.0.2"
     ```

3. **Java Compiler Stack Size (`JAVA_TOOL_OPTIONS`)**
   * Because `Run.java` contains a deeply nested command dispatch tree, `javac` requires an increased thread stack size (`-Xss16m`) to avoid `StackOverflowError`.
   * Add a **User Environment Variable**:
     * `JAVA_TOOL_OPTIONS` = `-Xss16m`

4. **Gradle 7.6.6 (for Wrapper Generation)**
   * Download `gradle-7.6.6-bin.zip` from [Gradle Distributions](https://gradle.org) (or the [Gradle Releases Page](https://gradle.org)).
   * Extract it to `C:\Gradle` so `C:\Gradle\gradle-7.6.6\bin\gradle.bat` exists.

5. **Visual Studio Code Extensions**
   * [Extension Pack for Java](https://visualstudio.com) (`vscjava.vscode-java-pack`) from Microsoft
   * [Gradle for Java](https://visualstudio.com) (`vscjava.vscode-gradle`) from Microsoft

---

### 3.2 Build & Deploy

1. **Bootstrap the Gradle Wrapper**
   * Open the project root folder (containing `AndroidManifest.xml` and `build.gradle`) in VS Code and open the integrated terminal (`Ctrl + ~`).
   * Generate `gradlew.bat` and the `gradle/wrapper/` files (only required once):
     ```powershell
     C:\Gradle\gradle-7.6.6\bin\gradle.bat wrapper
     ```

2. **Compile the Debug APK**
   * Run the Gradle wrapper from the project root directory:
     ```powershell
     .\gradlew.bat assembleDebug
     ```
   * The compiled APK will be generated at:
     ```text
     build\outputs\apk\debug\hBasic-debug.apk
     ```

3. **One-Click Build & Deploy Shortcuts in VS Code (`.vscode/tasks.json`)**
   * Create `.vscode/tasks.json` in the project root to bind **`Ctrl + Shift + B`** to build (or build, install via USB ADB, and launch on your Android device):
     ```json
     {
         "version": "2.0.0",
         "options": {
             "env": {
                 "JAVA_TOOL_OPTIONS": "-Xss16m"
             }
         },
         "tasks": [
             {
                 "label": "1. Build Debug APK",
                 "type": "shell",
                 "command": ".\\gradlew.bat assembleDebug",
                 "group": {
                     "kind": "build",
                     "isDefault": true
                 },
                 "problemMatcher": ["\$gradle"],
                 "presentation": {
                     "reveal": "always",
                     "panel": "shared",
                     "clear": true
                 }
             },
             {
                 "label": "2. Build, Install & Launch on Device",
                 "type": "shell",
                 "command": ".\\gradlew.bat assembleDebug; if (\$?) { adb install -r \"build\\outputs\\apk\\debug\\hBasic-debug.apk\"; adb shell monkey -p com.rfo.hbasic -c android.intent.category.LAUNCHER 1 }",
                 "group": "build",
                 "problemMatcher": ["\$gradle"],
                 "presentation": {
                     "reveal": "always",
                     "panel": "shared",
                     "clear": true
                 }
             }
         ]
     }
     ```
   * **Tips:**
     * Move `"isDefault": true` to Task 2 if you want **`Ctrl + Shift + B`** to build, install, and launch automatically.
     * Alternatively, press **`Ctrl + Shift + P` → `Tasks: Run Task`** to choose between building only or deploying to your phone.
     * Ensure **Developer Options** and **USB Debugging** are enabled on your Android device (and verify connectivity with `adb devices`) before running Task 2.

---

## 4. Embedded FTP Server & UDP Discovery

In Editor mode (`com.rfo.hbasic` only—disabled in exported user APKs), **hBasic** automatically starts a built-in FTP server on TCP port **`2345`** (default credentials: `hbasic` / `hbasic`) and displays its current `IP:port` along with **Start Server / Stop Server** controls in an Android status-bar notification.

To let PC scripts connect without hardcoding a dynamic DHCP IP or installing external daemons, `hBasic` also runs a **UDP discovery responder on port `2345`**:
* Send `HBASIC_DISCOVER` via UDP broadcast (`255.255.255.255:2345`).
* `hBasic` replies immediately with `HBASIC_FTP|<ip>|<port>`.

### Auto-Connect Snippets

**Linux / macOS (Bash + Python 3):**
```bash
HBASIC_URL=\$(python3 -c '
import socket
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
s.settimeout(2.0)
s.sendto(b"HBASIC_DISCOVER", ("255.255.255.255", 2345))
data, _ = s.recvfrom(256)
_, ip, port = data.decode().split("|")
print(f"ftp://hbasic@{ip}:{port}/")
')
echo "Connecting to \$HBASIC_URL"
```

**Windows (PowerShell):**
```powershell
\$udp = New-Object System.Net.Sockets.UdpClient
udp.EnableBroadcast = true
\(udp.Client.ReceiveTimeout = 2000\)bytes = [Text.Encoding]::UTF8.GetBytes("HBASIC_DISCOVER")
null = udp.Send(bytes, bytes.Length, "255.255.255.255", 2345)
\$ep = New-Object System.Net.IPEndPoint([Net.IPAddress]::Any, 0)
\(resp = [Text.Encoding]::UTF8.GetString(\)udp.Receive([ref]\(ep))\)udp.Close()
parts = resp -split "\|"
\$hbasicUrl = "ftp://hbasic@(parts[1]):(parts[2])/"
Write-Output "Connecting to \$hbasicUrl"
```

---

## 5. Data Privacy

**hBasic does not collect, store, or transmit any personal or private user data.**

Because hBasic is a general-purpose programming environment, the Android app declares a broad set of system permissions (such as SMS, telephony, camera, GPS, Bluetooth, audio recording, and storage access) so that BASIC programs written by the user can interact with device hardware. **None of these permissions are exercised by hBasic on its own**—they are only invoked when explicitly called by a command inside a `.bas` program that you choose to run. For further details, see the [RFO-BASIC! Manual – Permissions](https://mougino.pages-perso.free.fr/rfo-basic/manual/#_Toc477208645).
