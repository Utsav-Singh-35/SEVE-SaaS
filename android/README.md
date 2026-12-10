<div align="center">

<img src="../assets/SEVE%20red.svg" alt="SEVE" width="180" />

### SEVE Android · Secure Erase & Verification Engine for phones

**Erase it on the phone. Prove it with a signed certificate. Catch the risky apps.**

A native Android app that securely overwrites and deletes media, issues cryptographically signed deletion certificates, and checks the phone for risky apps, sensor access and unusual activity. Almost everything runs on the device.

Built by **DeadCode Labs** · part of the [SEVE](../readme.md) project

<p>
<img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
<img src="https://img.shields.io/badge/On--device-signed%20certificates-E53E3E?style=for-the-badge" alt="Signed certificates" />
</p>

<p>
<img src="https://img.shields.io/badge/Kotlin-1.9.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
<img src="https://img.shields.io/badge/Jetpack%20Compose-1.5.4-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
<img src="https://img.shields.io/badge/Material%203-UI-1A1A1A?style=flat-square&logo=materialdesign&logoColor=white" alt="Material 3" />
<img src="https://img.shields.io/badge/Hilt-2.48.1-E53E3E?style=flat-square" alt="Hilt" />
<img src="https://img.shields.io/badge/Room-2.6.0-1A1A1A?style=flat-square" alt="Room" />
<img src="https://img.shields.io/badge/Android%20Keystore-RSA%202048-B91C1C?style=flat-square" alt="Android Keystore" />
<img src="https://img.shields.io/badge/targetSdk-34-3DDC84?style=flat-square" alt="targetSdk 34" />
</p>

[**Run it**](#-run-it) · [**Screens**](#-screens-and-navigation) · [**Features**](#-what-seve-android-does) · [**Architecture**](#-architecture) · [**Tech stack**](#-tech-stack) · [**Permissions**](#-permissions) · [**Limitations**](#-security-notes-and-known-limitations) · [**Future scope**](#-future-scope) · [**Team**](#-meet-the-developers) · [**For developers**](#-for-developers)

<br />

<img src="SEVE-logo-black.png" alt="SEVE Android app icon" width="120" />

</div>

---

## 🚀 Run it

You need **Android Studio** (Hedgehog 2023.1.1 or newer, which bundles JDK 17) and a phone or emulator on **Android 8.0 (API 26) or newer**.

**With Android Studio**
1. Open the `android/` folder (not the repository root) in Android Studio.
2. Let Gradle sync. The first sync downloads the dependencies.
3. Connect a phone with USB debugging on, or start an emulator.
4. Press **Run ▶**.

**From the command line**

The project pins Gradle 8.5 in `gradle/wrapper/gradle-wrapper.properties` but has no `gradlew` scripts yet, so use an installed Gradle 8.5:

```bash
cd android
gradle assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk (about 21 MB)
gradle installDebug         # build and install on the connected device
```

`local.properties` (the path to your Android SDK) is created by Android Studio and is git-ignored. To build without Android Studio, create it yourself:

```properties
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

**First launch on the phone:** grant **All files access** (needed to overwrite files) and, for app sizes and activity, **Usage access**. To use full device wipe, also enable SEVE as a **Device Admin** from the Format screen.

## 🧩 The problem

<table>
<tr>
<td width="33%" valign="top">

### 🗑️ "Deleted" photos come back
Deleting a photo removes the gallery entry. The bytes usually stay in flash storage until something overwrites them, and recovery apps can find them. Android 11+ also keeps deleted media in a hidden trash for 30 days.

</td>
<td width="33%" valign="top">

### 🧾 No proof when you hand a phone over
When you sell, return or recycle a phone, you have nothing that shows what was wiped, when, or how.

</td>
<td width="33%" valign="top">

### 🕵️ Apps you can't see into
Sideloaded APKs, apps with SMS or accessibility access, and apps that switch on the mic or camera are hard to spot from the system settings.

</td>
</tr>
</table>

## 💡 The solution

**SEVE Android** puts erasure, proof and inspection in one app:

- 🔥 **overwrites files in place** before deleting them, with a choice of 3, 7 or 35 passes
- 🧹 **formats the phone's media** in one tap, or erases media and then triggers a **factory reset**
- 🧾 **issues two PDF certificates** per run, signed with a key that never leaves the Android Keystore
- 🗂️ **finds every media file**, including documents, APKs and items in the system trash
- 🛡️ **scores every app** by its permissions and behaviour and flags sideloaded installs
- 📡 **alerts in the background** when an app newly gets microphone or camera access

> **No account, no cloud.** Scans, erasure, logs and certificates stay on the phone. The only network calls are an optional public-IP lookup (`api.ipify.org`) on the Network screen and the Play Integrity check.

---

## 🧭 Screens and navigation

The app has one activity (`MainActivity`) and a single Compose navigation graph (`ui/navigation/SeveNavigation.kt`). A bottom bar holds the four main tabs. Detail screens open on top and hide the bar.

| Route | Screen | Opened from | What it shows |
|---|---|---|---|
| `splash` | `SplashScreen` | App start | Branded intro video (`res/raw/seve_opening.mp4`) played with Media3 ExoPlayer |
| `home` | `HomeScreen` | Bottom bar | Storage and file stats, animated **Threat Index**, system health, shortcuts to monitors |
| `media` | `MediaScreen` | Bottom bar | All scanned files with search, type and document filters, trash view, previews, multi-select |
| `appmanager` | `AppManagerScreen` | Bottom bar | Installed apps with APK, data and cache sizes, sort and search, uninstall, security tools |
| `format` | `FormatScreen` | Bottom bar | Format all media, wipe device, erase history, certificate download |
| `deletion` | `DeletionScreen` | Media / Home | Choose the erase method, live progress, per-file results |
| `permission_scanner` | `PermissionScannerScreen` | Apps | Every app ranked by permission risk |
| `sideloaded_apps` | `SideloadedAppsScreen` | Apps | Apps not installed from a known store |
| `behavior_monitor` | `BehaviorMonitorScreen` | Apps | Apps with risky behaviour flags, plus the Play Integrity check |
| `battery_cpu` | `BatteryCpuScreen` | Home | Battery level, health, temperature, voltage, charger, and recently active apps |
| `apk_scanner` | `ApkScannerScreen` | Home | Pick an `.apk` file and score its requested permissions before installing |
| `network_monitor` | `NetworkMonitorScreen` | Home | Connection type, network interfaces, per-app traffic, public IP, recent sensor access |

---

## 🔥 What SEVE Android does

### 1 · Secure erase
<sub>`domain/eraser/SecureEraser.kt`</sub>

Every erase follows the same five steps:

1. **Find the MediaStore entry first.** SEVE looks the path up in the Images, Video, Audio and Files collections before touching the file.
2. **Overwrite the bytes in place.** It opens the file with `RandomAccessFile(file, "rws")`, writes in 8 KB blocks from offset 0 to the end, and calls `fd.sync()` after every pass so each pass reaches storage.
3. **Delete the file** with `File.delete()`.
4. **Delete the MediaStore row**, which removes the item from the gallery straight away.
5. **Rescan with MediaScanner** if no MediaStore row was found, so stale thumbnails and entries are cleared.

If a file can't be overwritten (no write access), SEVE still deletes its MediaStore entry and reports the failure.

| Method | Passes | Pattern written on each pass |
|---|---|---|
| **DoD 3-Pass** (default) | 3 | `0x00` → `0xFF` → random |
| **DoD 7-Pass** | 7 | `0x00`, `0xFF`, `0x00`, `0xFF`, `0x00`, `0xFF`, then random |
| **Gutmann 35-Pass** | 35 | Repeats a 4-pass cycle: random → `0x55` → `0xAA` → `0x00` |

Random bytes come from `java.security.SecureRandom`. Progress is reported per pass and shown live on the Deletion screen.

### 2 · Verification and erase log
<sub>`domain/eraser/VerificationEngine.kt`, `data/database/*`, `data/repository/EraseRepository.kt`</sub>

- After each erase, `verifyErasure()` confirms that the file no longer exists and can't be read.
- Every file is written to the Room table `erase_logs` with its path, name, size, type, method, pass count, time and `SUCCESS`/`FAILED` status.
- The log feeds the Format screen's history, the totals on the Home screen and the certificates.
- `calculateSHA256()` is available to hash a file, but the pre-erase hash is not stored yet (`hashBefore` is empty).

### 3 · Signed deletion certificates
<sub>`domain/certificate/DeletionCertificateGenerator.kt`</sub>

Each run produces two PDFs, drawn with Android's `PdfDocument` and saved through MediaStore to **`Downloads/SEVE/`**:

| PDF | File name | Contents |
|---|---|---|
| **Summary certificate** | `SEVE_Deletion_Certificate_<timestamp>.pdf` | Date, total files, successes and failures, total bytes erased, counts per category (images, videos, audio, documents, APKs), erase method, and a **Cryptographic Seal** block with the algorithm, key store, key alias and signature |
| **Deleted files list** | `SEVE_Deleted_Files_List_<timestamp>.pdf` | Numbered, paginated table of every file with name, type, size and status |

How the signature works:
1. On first use, SEVE creates an **RSA 2048** key pair with alias `seve_deletion_cert_key` inside the **Android Keystore** (hardware-backed on devices that have a TEE or StrongBox). The private key can't be exported.
2. The **file-list PDF bytes** are signed with **SHA256withRSA** (PKCS#1 v1.5).
3. The Base64 signature is embedded in the summary PDF, so the summary seals the exact list it refers to.

### 4 · Format
<sub>`ui/format/FormatViewModel.kt`, `admin/DeviceAdminManager.kt`</sub>

| Action | What happens |
|---|---|
| **Format all media** | Scans shared storage, erases every file found (not trashed items) with DoD 3-Pass, logs each one, then generates both certificates. |
| **Wipe device** | Does the same media erase, then calls `DevicePolicyManager.wipeData(0)` for a full factory reset. This needs SEVE to be an active Device Admin. If the call is refused, SEVE opens system Settings so you can reset manually. |
| **Clear erase history** | Empties `erase_logs`. |

The Device Admin policy (`res/xml/device_admin.xml`) asks only for `wipe-data` and `force-lock`.

### 5 · Media and trash scanner
<sub>`domain/scanner/MediaScanner.kt`, `data/repository/FileRepository.kt`</sub>

- Walks **all of shared storage** (`Environment.getExternalStorageDirectory()`) with no depth limit and without skipping `.nomedia` folders.
- Sorts files by extension into five types:

| Type | Extensions |
|---|---|
| Image | jpg, jpeg, png, gif, bmp, webp, heic, heif, tiff, tif, svg, ico, raw, cr2, nef, arw |
| Video | mp4, avi, mkv, mov, wmv, flv, 3gp, webm, m4v, ts, mpeg, mpg, vob, rmvb |
| Audio | mp3, wav, aac, flac, ogg, opus, m4a, wma, amr, mid, midi, aiff, ape |
| Document | pdf, doc(x), xls(x), ppt(x), txt, csv, log, xml, json, properties, rtf, odt, ods, odp, md, html, htm |
| APK | apk |

- On **Android 11+** it also queries MediaStore with `QUERY_ARG_MATCH_TRASHED = MATCH_ONLY` to list images, video and audio in the system trash, along with **days until permanent deletion**.
- The Media screen shows image and video thumbnails with Coil (`coil-video` for frames) and opens documents in an external viewer through `FileProvider`.

### 6 · App manager
<sub>`domain/scanner/AppScanner.kt`, `ui/appmanager/*`</sub>

- Lists every installed app with icon, version, install and update dates, and **APK, data and cache sizes**.
- Sizes come from `StorageStatsManager` when Usage access is granted, with a directory walk as fallback.
- System apps can be hidden or shown, and the list sorted and searched.
- **Uninstall** uses `Intent.ACTION_DELETE`, so Android asks you to confirm. **App info** opens the system settings page.

### 7 · App security analysis
<sub>`domain/security/SecurityAnalyzer.kt`, `domain/security/PlayIntegrityChecker.kt`</sub>

Each app gets a risk score: the weights of its **granted dangerous permissions**, plus its **behaviour flags**, plus 15 if it was sideloaded.

| Permission | Weight | Why it's risky |
|---|---|---|
| Accessibility Service, Device Admin | 30 | Full device control, or can wipe/lock the device |
| Draw Over Apps | 25 | Overlay and phishing attacks |
| Read SMS, Send SMS, Install Packages, Intercept Calls | 20 | OTP theft, fraud messages, silent installs |
| Receive SMS, Microphone, Precise Location, Read Call Log | 15 | Interception and tracking |
| Read/Write Contacts, Camera, Auto-start on boot | 10 | Data theft and persistence |

| Behaviour flag | Weight |
|---|---|
| Accessibility service declared | 30 |
| Can draw over other apps | 25 |
| Sideloaded (no known installer) | 15 |
| Starts on boot | 10 |
| Running a foreground service | 10 |

- **Risk level:** score ≥ 60 is **Dangerous**, ≥ 30 is **Suspicious**, otherwise **Safe**.
- **Sideloaded apps:** non-system apps whose installer is missing or isn't a known store (Google Play, Amazon, Samsung Galaxy Store, Huawei AppGallery, Xiaomi GetApps, OPPO, Vivo).
- **Threat Index** (Home): the average score of all Suspicious and Dangerous apps, capped at 100. It is 0 when no app is risky.
- **Play Integrity:** requests an integrity token from Google Play. The verdict has to be decoded on a server, which SEVE doesn't have yet, so the screen only shows whether a token could be obtained.

### 8 · Monitors
<sub>`service/PrivacyMonitorService.kt`, `service/BootReceiver.kt`, `ui/monitor/MonitorViewModel.kt`</sub>

| Monitor | How it works |
|---|---|
| 🎤📷 **Privacy monitor (background)** | A foreground service started when the app opens and again on boot (`BOOT_COMPLETED`). Every **5 seconds** it checks each non-system app's App Ops mode for `RECORD_AUDIO` and `CAMERA`. When an app newly shows up as allowed, SEVE posts one high-priority notification per app, such as "📷 App is accessing Camera". The first scan only records a baseline, so you aren't flooded on start. The service is `START_STICKY`. |
| 🔋 **Battery & CPU** | Reads the sticky `ACTION_BATTERY_CHANGED` broadcast for level, charging state, charger type (USB/AC/wireless), temperature, voltage and health. Lists the 20 most recently used apps from the last 3 hours (`UsageStatsManager`). |
| 🌐 **Network monitor** | Active transport (Wi-Fi, cellular, Ethernet, VPN), every network interface with its addresses, flagging `tun`/`ppp`/`rmnet` interfaces that are up. Per-app sent and received bytes from `TrafficStats`, the public IP, and which recently active apps (last 2 hours) have mic or camera access. |
| 📦 **APK scanner** | Reads a picked `.apk` with `PackageManager.getPackageArchiveInfo()`, lists its requested permissions, scores the dangerous ones with the same weights and thresholds, and returns Safe / Suspicious / Dangerous **before** you install it. |

---

## 🏗️ Architecture

### Diagram 1 · Complete app architecture

The app follows **MVVM** with three layers: Compose screens observe `StateFlow`s in Hilt-injected ViewModels, ViewModels call domain classes and repositories, and domain classes talk to Android platform APIs. All heavy work runs on `Dispatchers.IO` coroutines.

```mermaid
flowchart TB
    U([📱 Phone user])

    subgraph APP["SeveApplication (@HiltAndroidApp) → MainActivity (@AndroidEntryPoint)"]
        direction TB
        subgraph UI["🎨 UI layer · Jetpack Compose + Material 3"]
            direction TB
            NAV["SeveNavigation<br/>NavHost + bottom bar"]
            subgraph Tabs["Bottom-bar tabs"]
                direction LR
                SPL["SplashScreen<br/>ExoPlayer video"]
                HOME["HomeScreen<br/>stats · Threat Index"]
                MED["MediaScreen<br/>files · trash · previews"]
                APPS["AppManagerScreen"]
                FMT["FormatScreen"]
            end
            subgraph Detail["Detail screens"]
                direction LR
                DEL["DeletionScreen"]
                SECS["Permission · Sideloaded ·<br/>Behavior screens"]
                MONS["Battery/CPU · Network ·<br/>APK Scanner screens"]
            end
        end

        subgraph VMs["🧠 ViewModels (@HiltViewModel, StateFlow)"]
            direction LR
            SVM["ScannerViewModel"]
            DVM["DeletionViewModel"]
            FVM["FormatViewModel"]
            AVM["AppManagerViewModel"]
            SAVM["SecurityAnalysisViewModel"]
            MVM["MonitorViewModel"]
        end

        subgraph DOM["⚙️ Domain layer (@Singleton)"]
            direction LR
            ER["SecureEraser<br/>3 / 7 / 35 passes"]
            VE["VerificationEngine<br/>exists check · SHA-256"]
            CG["DeletionCertificateGenerator<br/>PdfDocument + SHA256withRSA"]
            MS["MediaScanner<br/>files + trash"]
            AS["AppScanner<br/>sizes · versions"]
            SA["SecurityAnalyzer<br/>risk scoring"]
            PI["PlayIntegrityChecker"]
            SI["SystemInfoProvider<br/>storage · RAM"]
            DAM["DeviceAdminManager<br/>wipeData(0)"]
        end

        subgraph DATA["💾 Data layer"]
            direction LR
            FR["FileRepository"]
            AR["AppRepository"]
            ERP["EraseRepository"]
            DB[("Room · seve_database<br/>erase_logs")]
        end

        subgraph DI["🧩 Hilt modules"]
            AM["AppModule"]
            DM["DatabaseModule"]
        end
    end

    subgraph BG["🔔 Background components"]
        PMS["PrivacyMonitorService<br/>foreground · every 5 s"]
        BR["BootReceiver"]
        DAR["SeveDeviceAdminReceiver"]
    end

    subgraph OS["🤖 Android platform"]
        direction LR
        FS[("Shared storage<br/>MediaStore")]
        KS[("Android Keystore<br/>RSA 2048")]
        PKG["PackageManager<br/>AppOps · UsageStats ·<br/>StorageStats"]
        NET["ConnectivityManager<br/>TrafficStats"]
        DPM["DevicePolicyManager"]
        NOTI["NotificationManager"]
        DLS[("Downloads/SEVE")]
        GP["Google Play<br/>Integrity API"]
    end

    U --> NAV
    NAV --> SPL & HOME & MED & APPS & FMT
    HOME --> DEL & MONS
    MED --> DEL
    APPS --> SECS

    HOME & MED --> SVM
    DEL --> DVM
    FMT --> FVM
    APPS --> AVM
    SECS --> SAVM
    MONS --> MVM

    SVM --> FR & SA & SI
    DVM --> ER & VE & ERP
    FVM --> FR & ER & ERP & CG & DAM
    AVM --> AR
    SAVM --> SA & PI
    MVM --> PKG & NET

    FR --> MS
    AR --> AS
    ERP --> DB
    DM -.provides.-> DB
    CG -->|reads erase_logs| DB

    ER --> FS
    MS --> FS
    AS & SA --> PKG
    CG --> KS
    CG --> DLS
    PI --> GP
    DAM --> DPM
    DAR --- DPM
    BR --> PMS
    PMS --> PKG
    PMS --> NOTI

    classDef red fill:#E53E3E,stroke:#B91C1C,color:#ffffff;
    classDef dark fill:#1A1A1A,stroke:#E53E3E,stroke-width:2px,color:#ffffff;
    classDef soft fill:#FFEBEE,stroke:#E53E3E,stroke-width:2px,color:#1A1A1A;
    classDef droid fill:#E8F5E9,stroke:#3DDC84,stroke-width:2px,color:#1B5E20;
    class NAV,ER,CG,SA,PMS red;
    class SPL,HOME,MED,APPS,FMT,DEL,SECS,MONS,SVM,DVM,FVM,AVM,SAVM,MVM,VE,MS,AS,PI,SI,DAM,FR,AR,ERP,AM,DM,BR,DAR dark;
    class DB soft;
    class FS,KS,PKG,NET,DPM,NOTI,DLS,GP droid;
```

### Diagram 2 · Erase → verify → log → certificate

What happens when you erase files from the Deletion screen. **Format all media** follows the same path with DoD 3-Pass and always ends in certificate generation.

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as DeletionScreen
    participant VM as DeletionViewModel
    participant ER as SecureEraser
    participant MS as MediaStore
    participant VE as VerificationEngine
    participant DB as Room (erase_logs)
    participant CG as CertificateGenerator
    participant KS as Android Keystore

    User->>UI: Select files + method (3 / 7 / 35 pass)
    UI->>VM: startDeletion(files)
    loop every selected file
        VM->>ER: secureErase(file, method)
        ER->>MS: find content URI (before overwrite)
        loop each pass
            ER->>ER: write pattern in 8 KB blocks, fd.sync()
        end
        ER->>ER: File.delete()
        ER->>MS: delete row / rescan path
        ER-->>VM: Result (progress per pass)
        VM->>VE: verifyErasure(path)
        VE-->>VM: file gone and unreadable?
        VM->>DB: logErasure(SUCCESS / FAILED)
    end
    User->>CG: Generate certificate (Format screen)
    CG->>DB: read logs
    CG->>CG: draw file-list PDF
    CG->>KS: sign file-list bytes (SHA256withRSA)
    KS-->>CG: signature
    CG->>CG: draw summary PDF + embed signature
    CG->>MS: save both PDFs to Downloads/SEVE
    CG-->>User: open / share certificates
```

### Diagram 3 · Background privacy monitor

```mermaid
flowchart LR
    A["App opened<br/>(MainActivity)"] --> S
    B["Phone boots<br/>(BootReceiver)"] --> S
    S["PrivacyMonitorService<br/>startForeground()<br/>START_STICKY"] --> L{"Every 5 s"}
    L --> Q["For each non-system app:<br/>AppOps RECORD_AUDIO / CAMERA"]
    Q --> F{"First scan?"}
    F -- yes --> BASE["Save baseline,<br/>no alerts"]
    F -- no --> N{"Newly allowed<br/>and not yet notified?"}
    N -- yes --> ALERT["🔔 High-priority notification<br/>'App is accessing Camera & Microphone'<br/>tap → opens SEVE"]
    N -- no --> CLR["Forget apps that<br/>stopped, so they alert again"]
    BASE --> L
    ALERT --> L
    CLR --> L

    classDef red fill:#E53E3E,stroke:#B91C1C,color:#ffffff;
    classDef dark fill:#1A1A1A,stroke:#E53E3E,stroke-width:2px,color:#ffffff;
    class S,ALERT red;
    class A,B,Q,BASE,CLR dark;
```

---

## 📁 Project structure

```
android/
├── build.gradle.kts               # Plugin versions: AGP 8.1.4, Kotlin 1.9.0, Hilt 2.48.1, KSP
├── settings.gradle.kts            # rootProject "SEVE", module :app
├── gradle.properties              # AndroidX, 2 GB Gradle heap, configuration cache
├── gradle/wrapper/                # Pins Gradle 8.5
├── SEVE-logo.png, SEVE-logo-black.png
├── rewrite.py, update_media.py    # One-off UI refactor helpers (hard-coded paths, not part of the build)
└── app/
    ├── build.gradle.kts           # SDK levels, Compose, dependencies
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml    # Permissions, activity, service, receivers, FileProvider
        ├── res/
        │   ├── raw/seve_opening.mp4         # Splash video
        │   ├── xml/device_admin.xml         # wipe-data, force-lock
        │   ├── xml/file_paths.xml           # FileProvider paths
        │   └── drawable/, mipmap-*/, values/
        └── kotlin/com/seve/app/
            ├── SeveApplication.kt           # @HiltAndroidApp
            ├── MainActivity.kt              # Splash API, starts PrivacyMonitorService, sets Compose content
            ├── admin/                       # DeviceAdminManager, SeveDeviceAdminReceiver
            ├── data/
            │   ├── database/                # SeveDatabase, EraseLogEntity, EraseLogDao
            │   ├── model/                   # MediaFile, AppInfo
            │   └── repository/              # FileRepository, AppRepository, EraseRepository
            ├── di/                          # AppModule, DatabaseModule
            ├── domain/
            │   ├── certificate/             # DeletionCertificateGenerator
            │   ├── eraser/                  # SecureEraser, VerificationEngine
            │   ├── scanner/                 # MediaScanner, AppScanner
            │   ├── security/                # SecurityAnalyzer, PlayIntegrityChecker
            │   └── system/                  # SystemInfoProvider
            ├── service/                     # PrivacyMonitorService, BootReceiver
            ├── ui/
            │   ├── splash/ home/ media/ appmanager/ format/ deletion/
            │   ├── security/                # Permission, Sideloaded, Behavior screens + ViewModel
            │   ├── monitor/                 # Battery/CPU, Network, APK scanner screens + ViewModel
            │   ├── scanner/                 # ScannerScreen + ScannerViewModel
            │   ├── navigation/              # SeveNavigation (routes + bottom bar)
            │   ├── components/              # Shared Compose components
            │   └── theme/                   # SEVE red/black Material 3 theme
            └── util/PermissionHelper.kt
```

47 Kotlin files, about 10,200 lines. The UI is the largest part (`MediaScreen.kt` alone is about 1,400 lines).

---

## 🧰 Tech stack

| Area | Technology | Version |
|---|---|---|
| **Language** | Kotlin (JVM target 17) | 1.9.0 |
| **Build** | Android Gradle Plugin · Gradle · KSP | 8.1.4 · 8.5 · 1.9.0-1.0.13 |
| **SDK levels** | `minSdk` · `targetSdk` · `compileSdk` | 26 · 34 · 34 |
| **UI** | Jetpack Compose UI · Material 3 · Material Icons Extended | 1.5.4 · 1.1.2 · 1.5.4 |
| **Navigation** | Navigation Compose · Hilt Navigation Compose | 2.7.5 · 1.1.0 |
| **Lifecycle** | lifecycle-runtime / viewmodel / runtime-compose | 2.6.2 |
| **Dependency injection** | Hilt (Dagger) via KSP | 2.48.1 |
| **Database** | Room runtime + KTX via KSP | 2.6.0 |
| **Async** | Kotlin Coroutines (Android) | 1.7.3 |
| **Permissions UI** | Accompanist Permissions | 0.32.0 |
| **Images & video thumbnails** | Coil Compose + Coil Video | 2.4.0 |
| **Splash** | AndroidX Core SplashScreen · Media3 ExoPlayer + UI | 1.0.1 · 1.2.0 |
| **Device trust** | Google Play Integrity | 1.3.0 |
| **Crypto** | Android Keystore, `java.security` (RSA 2048, SHA256withRSA, SHA-256, SecureRandom) | platform |
| **PDF** | `android.graphics.pdf.PdfDocument` | platform |
| **Testing** | JUnit 4, coroutines-test, AndroidX Test, Espresso, Compose UI test | 4.13.2 · 1.7.3 · 1.1.5 · 3.5.1 · 1.5.4 |

**Theme colours** (`ui/theme/Theme.kt`): SEVE Red `#E53E3E`, Red Light `#FF6B6B`, Red Dark `#B91C1C`, on black `#000000` and dark greys `#1A1A1A` / `#2D2D2D`.

---

## 🔐 Permissions

| Permission | Used for |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` | Overwriting and deleting any file in shared storage (Android 11+) |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` | Listing media on Android 13+ |
| `READ_EXTERNAL_STORAGE` (≤ API 32), `WRITE_EXTERNAL_STORAGE` (≤ API 29) | Same on older versions. `requestLegacyExternalStorage` is on for Android 10. |
| `QUERY_ALL_PACKAGES` | Listing every installed app for App Manager and security scans |
| `PACKAGE_USAGE_STATS` | App sizes, recent activity and sensor history (granted under Settings → Usage access) |
| `REQUEST_DELETE_PACKAGES` | Opening the system uninstall dialog |
| `BIND_DEVICE_ADMIN` (receiver) | Factory reset through `wipeData()` |
| `FOREGROUND_SERVICE`, `POST_NOTIFICATIONS` | Privacy monitor service and its alerts |
| `RECEIVE_BOOT_COMPLETED` | Restarting the privacy monitor after a reboot |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Network screen, public-IP lookup, Play Integrity |

`android:allowBackup="false"` keeps the erase log out of Android cloud backups.

---

## 🗄️ Data model

Room database `seve_database`, version 1, one table:

| Column (`erase_logs`) | Type | Meaning |
|---|---|---|
| `id` | Long, auto-increment | Primary key |
| `filePath`, `fileName` | String | Where the file was |
| `fileSize` | Long | Bytes erased |
| `fileType` | String | Extension, used for category counts |
| `hashBefore` | String | Reserved for a pre-erase SHA-256 (currently empty) |
| `eraseMethod`, `passCount` | String, Int | e.g. "DoD 3-Pass", 3 |
| `timestamp` | Long | Epoch milliseconds |
| `status`, `errorMessage` | String, String? | `SUCCESS` / `FAILED`, reason |

The DAO streams all logs newest-first as a `Flow` and provides totals (count, success count, bytes erased).

---

## 🛡️ Security notes and known limitations

| | |
|---|---|
| 💾 **Flash storage** | Phones use flash with wear levelling, so overwriting a file can't guarantee every old physical copy is gone. NIST SP 800-88 treats a crypto-erase (factory reset on an encrypted phone) as the stronger method, which is why **Wipe device** ends with `wipeData()`. Per-file overwrites are still effective against normal recovery apps. |
| ✅ **Verification depth** | Verification checks that the file is gone and unreadable. It does not read back the overwritten bytes, and the pre-erase SHA-256 is not stored yet. |
| 🔏 **Certificate checking** | The signing key never leaves the Keystore, and its public key isn't exported yet. A third party therefore can't check a certificate's signature on their own. |
| 🧪 **Play Integrity** | Only obtaining a token is checked. A server is needed to decode the device and app verdicts. |
| 🎤 **Privacy monitor** | It reads the App Ops *mode*, which shows that an app is allowed to use the mic or camera. It doesn't prove the sensor is in use at that moment. |
| 🏪 **Google Play policy** | `MANAGE_EXTERNAL_STORAGE` and `QUERY_ALL_PACKAGES` are restricted on Google Play, and publishing there would need a policy declaration. The app is currently distributed as an APK. |
| 📂 **FileProvider scope** | `file_paths.xml` shares `external-path` and `root-path` at `.`, which is broader than needed for opening documents. |
| 🔢 **Version name** | `versionName` in Gradle is `1.0.0`, while the Home screen shows `v1.1.3`. |

---

## 🔮 Future scope

The plan matches the desktop roadmap: keep Kotlin and Compose for the UI, and move the hot, low-level paths into compiled native code.

### 🦀 Rust via the Android NDK

| Component | Today | Planned | Why |
|---|---|---|---|
| Overwrite engine | `RandomAccessFile`, 8 KB blocks | Rust `cdylib` loaded through JNI (`jni` crate / UniFFI), large aligned buffers, `fdatasync` per pass | Several times higher throughput on big videos, less GC pressure, memory-safe native code |
| Read-back verification | Existence check only | Rust verifier that re-reads every block after the final pass and hashes it with BLAKE3/SHA-256 | Proves the last pattern actually reached storage |
| Hashing | `MessageDigest` | SIMD BLAKE3 / SHA-256 in Rust | Fast enough to hash every file before erasing, which fills `hashBefore` |
| Storage walk | `File.walkTopDown()` | Parallel walker in Rust | Faster scans of large storage |
| Certificate format | PDF + embedded signature | Signed JSON manifest (Ed25519 or the Keystore key) plus the PDF, with the public key exported | Certificates anyone can check |

### 🐹 Go for the server side

| Component | Planned | Why |
|---|---|---|
| Certificate verification service | Small Go API that stores public keys and checks uploaded certificates | A public "verify this certificate" page shared with the desktop app |
| Play Integrity decoder | Go service that decodes and checks integrity tokens with Google's API | Shows real device and app integrity verdicts in the app |
| Fleet reporting | Go collector for erase reports from many phones | IT teams wiping many devices get one dashboard |

### Other planned work

- Store a SHA-256 for every file before erasing it and print it in the file list
- Add `gradlew` wrapper scripts and a CI workflow that builds and tests every push
- Biometric lock before any erase or wipe
- Release signing and publishing APKs through GitHub Releases
- Narrower FileProvider paths and a Play-compliant permission set for a store build
- Unit tests for the risk scoring and erase patterns, and instrumented tests for the erase pipeline

---

## 👥 Meet the Developers

<div align="center">

### The team behind SEVE

**DeadCode Labs**

</div>

<table align="center">
<tr>
<td align="center" width="33%">
<h3>Utsav Singh</h3>
<p>
<a href="https://github.com/Utsav-Singh-35" target="_blank"><img src="https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub"/></a>
<a href="https://www.linkedin.com/in/utsavsingh35/" target="_blank"><img src="https://img.shields.io/badge/LinkedIn-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white" alt="LinkedIn"/></a>
<a href="https://utsavsingh35.vercel.app/" target="_blank"><img src="https://img.shields.io/badge/Portfolio-000000?style=for-the-badge&logo=vercel&logoColor=white" alt="Portfolio"/></a>
</p>
</td>
<td align="center" width="33%">
<h3>Om Singh</h3>
<p>
<a href="https://github.com/Jayom5797" target="_blank"><img src="https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub"/></a>
<a href="https://www.linkedin.com/in/5797omsingh/" target="_blank"><img src="https://img.shields.io/badge/LinkedIn-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white" alt="LinkedIn"/></a>
<a href="https://om07.vercel.app/" target="_blank"><img src="https://img.shields.io/badge/Portfolio-000000?style=for-the-badge&logo=vercel&logoColor=white" alt="Portfolio"/></a>
</p>
</td>
<td align="center" width="33%">
<h3>Vikas Tiwari</h3>
<p>
<a href="https://github.com/Cyberexe1" target="_blank"><img src="https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub"/></a>
<a href="https://www.linkedin.com/in/1045-vikas-tiwari/" target="_blank"><img src="https://img.shields.io/badge/LinkedIn-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white" alt="LinkedIn"/></a>
<a href="https://www.vikas-tiwari.in" target="_blank"><img src="https://img.shields.io/badge/Portfolio-000000?style=for-the-badge&logo=vercel&logoColor=white" alt="Portfolio"/></a>
</p>
</td>
</tr>
</table>

---

## 🛠️ For developers

<details>
<summary><b>Build, install and test</b></summary>

```bash
cd android
gradle assembleDebug            # debug APK
gradle installDebug             # install on the connected device
gradle assembleRelease          # minified release build (R8 + proguard-rules.pro); needs a signing config
gradle test                     # JVM unit tests
gradle connectedAndroidTest     # instrumented tests on a device / emulator
```

Gradle runs with a 2 GB heap and the configuration cache on (`gradle.properties`). Room and Hilt use **KSP** instead of KAPT for faster builds.

</details>

<details>
<summary><b>Adding a screen</b></summary>

1. Add a `Screen` object with its route in `ui/navigation/SeveNavigation.kt`.
2. Add a `composable(route) { ... }` entry to the `NavHost`.
3. If it's a detail screen, add its route to the list that hides the bottom bar.
4. Create a `@HiltViewModel` that exposes `StateFlow`s, and inject domain classes through its constructor.

</details>

<details>
<summary><b>Adding an erase method</b></summary>

1. Add an entry to `SecureEraser.EraseMethod` with a display name and pass count.
2. Add its pass sequence to the `when (method)` in `secureErase()`, using `writePattern()` / `writeRandom()`.
3. Update `EraseRepository.logErasure()` so `passCount` is set correctly. It currently guesses from the method name.

</details>

<details>
<summary><b>Releasing an APK</b></summary>

1. Create a keystore (never commit it; `*.jks` and `*.keystore` are git-ignored).
2. Add a `signingConfigs` block to `app/build.gradle.kts` that reads the passwords from environment variables or `~/.gradle/gradle.properties`.
3. Bump `versionCode` and `versionName`.
4. Run `gradle assembleRelease` and attach the APK to a GitHub Release instead of committing it.

</details>

<details>
<summary><b>Troubleshooting</b></summary>

| Problem | Fix |
|---|---|
| `SDK location not found` | Open the project once in Android Studio, or create `local.properties` with `sdk.dir=...` |
| Gradle sync fails on JDK | Use JDK 17 (Android Studio's bundled JBR works). The module sets `jvmToolchain(17)`. |
| Scan finds no files | Grant **All files access** (Settings → Apps → SEVE → Permissions) |
| App sizes show 0 or recent apps are empty | Grant **Usage access** (Settings → Security → Usage access → SEVE) |
| Erase reports failures | The file is on storage SEVE can't write (another app's private folder, or an SD card without access) |
| Wipe device does nothing | Enable SEVE as Device Admin from the Format screen first |
| No privacy alerts | Allow notifications for SEVE on Android 13+. Some vendors stop foreground services, so exclude SEVE from battery optimisation. |
| Play Integrity error | Needs Google Play services, a network connection, and an install from Play for a full verdict |

</details>

---

<div align="center">

<img src="SEVE-logo-black.png" alt="SEVE" width="90" />

<br />

<sub>SEVE Android · part of <a href="../readme.md">SEVE</a> · Built by DeadCode Labs</sub>

</div>
