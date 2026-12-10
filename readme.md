<div align="center">

<img src="assets/SEVE%20red.svg" alt="SEVE" width="200" />

### Secure Erase & Verification Engine

**Erase it. Prove it. Watch everything else.**

A Windows desktop app for secure drive erasure, offline threat monitoring and verifiable erasure reports, with a local AI assistant and the **KAYO** developer engine built in. A separate **SEVE Android** app brings secure erase, signed certificates and on-device threat checks to phones.

Built by **DeadCode Labs**

<p>
<img src="https://img.shields.io/badge/100%25%20Offline-Basic%20User%20mode-E10600?style=for-the-badge" alt="100% offline" />
<img src="https://img.shields.io/badge/KAYO-Developer%20mode-1A0000?style=for-the-badge" alt="KAYO developer mode" />
</p>

<p>
<img src="https://img.shields.io/badge/Electron-38-47848F?style=flat-square&logo=electron&logoColor=white" alt="Electron" />
<img src="https://img.shields.io/badge/Node.js-main%20process-339933?style=flat-square&logo=nodedotjs&logoColor=white" alt="Node.js" />
<img src="https://img.shields.io/badge/Python-3.12%20workers-3776AB?style=flat-square&logo=python&logoColor=white" alt="Python" />
<img src="https://img.shields.io/badge/llama.cpp-Phi--2%20Q4-1A0000?style=flat-square" alt="llama.cpp Phi-2" />
<img src="https://img.shields.io/badge/Windows-10%20%2F%2011-0078D6?style=flat-square&logo=windows&logoColor=white" alt="Windows" />
<img src="https://img.shields.io/badge/Google%20Cloud-Cloud%20Run-4285F4?style=flat-square&logo=googlecloud&logoColor=white" alt="Google Cloud Run" />
<img src="https://img.shields.io/badge/WhatsApp-alerts-25D366?style=flat-square&logo=whatsapp&logoColor=white" alt="WhatsApp" />
<img src="https://img.shields.io/badge/Android-8.0%2B%20·%20Kotlin-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android" />
</p>

[**Run it**](#-run-it) · [**Two modes**](#-two-modes) · [**Features**](#-what-seve-does) · [**Architecture**](#-architecture) · [**Tech stack**](#-tech-stack) · [**SEVE Android**](#-seve-android) · [**Future scope**](#-future-scope-rust-and-go) · [**Team**](#-meet-the-developers) · [**For developers**](#-for-developers)

<br />

<img src="assets/report.jpeg" alt="SEVE: Secure Erase & Verification Engine" width="100%" />

</div>

---

## 🚀 Run it

You need Windows 10/11, Node.js 18+ and Python 3.11 or 3.12.

```bash
git clone https://github.com/Utsav-Singh-35/SEVE-SaaS.git
cd SEVE-SaaS
npm install
pip install -r requirements.txt
pip install llama-cpp-python==0.3.2 huggingface-hub requests cryptography
python download_model.py        # saves models/phi-2-q4.gguf (about 1.7 GB)
npm run dev
```

| Command | What happens |
|---|---|
| `npm run dev` | Starts without admin rights. Good for UI work. Erasure and raw-sector scans need admin and won't work. |
| `run-dev-admin.bat` | Opens an elevated PowerShell and runs `npm run dev`, so every feature works. |
| `npm start` | Normal start. Asks for admin rights on launch. |

Logs go to `electron.log` in the project root. Basic User mode needs no keys and no internet. KAYO needs a GCP service account, described under [For developers](#-for-developers).

## 🧩 The problem

<table>
<tr>
<td width="33%" valign="top">

### 🗑️ Delete isn't erase
Emptying the recycle bin or formatting a drive leaves the data on disk. Anyone with a free recovery tool can bring it back before you sell, donate or return a machine.

</td>
<td width="33%" valign="top">

### 🧾 No proof
IT teams and businesses have to show that a drive was wiped. A "trust me, I formatted it" doesn't pass an audit.

</td>
<td width="33%" valign="top">

### 👀 Threats you don't see
Ransomware creating files, a process quietly uploading data, trackers in your browser. Most people only find out after the damage.

</td>
</tr>
</table>

## 💡 The solution

**SEVE** puts erasure, proof and monitoring in one app that runs on your own machine:

- 🔥 **erases drives** with a strategy chosen from the drive type (USB, internal, OS volume)
- 🧾 **proves it** with a JSON manifest and a PDF clearance certificate listing what was removed
- 🔍 **shows what's still recoverable** by scanning raw sectors for deleted files
- 🛡️ **watches the machine** for malware file bursts, data leaks, exfiltration and unusual resource use
- 🍪 **cleans browser tracking** in Chrome and Edge
- 🤖 **explains it all** with a local AI assistant that never sends your data anywhere

> **Basic User mode makes no network calls.** Everything, including the AI, runs on your hardware.

---

## 🔀 Two modes

| | Mode | Who it is for | What it unlocks |
|:-:|---|---|---|
| 👤 | **Basic User** | End users, IT staff decommissioning machines | Erasure engine, reports, forensic scan, security monitors, browser privacy, system health, AI chat. Fully offline. |
| 🧑‍💻 | **Developer** | Developers and security testers | Everything in Basic, plus the **KAYO Engine**: website security scanning, deploy-to-cloud, uptime monitoring, stress testing, backend discovery and 24/7 WhatsApp alerts. Needs internet and a GCP project. |

Switch modes with the toggle in the sidebar. Developer mode asks for a login first.

---

## 🔥 What SEVE does

### 1 · Erasure engine
<sub>`src1/wipe_utils.py`. SEVE reads the drive type through PowerShell (`Get-Disk`, `Get-Partition`, `Get-Volume`) and picks the level.</sub>

| Level | Target | What the code does |
|---|---|---|
| **1 · Quick Erase** | Removable media (USB, SD) | Tries a hardware secure erase first. If the drive doesn't support it, zero-fills free space. |
| **2 · Standard Erase** | Internal non-OS volumes (D:, E:, ...) | Lists every file for the report, quick-formats the volume as NTFS (label `SEVE_WIPED`), then zero-fills free space. If the format fails, deletes files one by one. Refuses to run on the OS volume. |
| **3 · Safe Clear** | OS volume (C:) | Deletes user data from a safe target list without breaking Windows, then zero-fills free space. |
| **5 · Free-space wipe** | Any volume | Overwrites only unallocated space. |

Single files can also be overwritten with a chosen number of passes and pattern. Each run streams progress to the UI and returns a manifest of deleted files and folders.

### 2 · Verification reports
<sub>`report/generate_seve_report.py` (ReportLab) and jsPDF</sub>

- A machine-readable **JSON manifest** of every operation.
- A **PDF clearance certificate** with the drive, operation type, bytes written, folders cleared and up to 300 deleted files.

### 3 · Forensic visibility engine
<sub>`forensic_scanner.py`</sub>

- Reads raw sectors (`\\.\C:`) and bypasses the filesystem.
- Detects 15+ file types: JPEG, PNG, PDF, ZIP, DOCX, RAR, 7Z, AVI, MKV, SQLite, JSON, XML, TXT, LOG and CSV.
- Carves complete files using header and footer detection.
- **View** a recovered file (image, text or hex dump), **Export** it, or **Wipe** its sectors (3 zero passes).

### 4 · Security monitors

| Monitor | File | How it detects |
|---|---|---|
| 🦠 Self-replicating malware | `malware_detector.py` | `watchdog` filesystem events. Alerts when a process creates more than 50 files in 60 seconds. |
| 🌐 Network data leak | `network_monitor.py` | `psutil` connection table. Alerts when a process opens more than 10 connections per second. |
| 📤 Exfiltration | `exfiltration_detector.py` | Checks per-process disk reads against open connections. Alerts when a process reads more than 100 MB with active connections. |
| 📈 Traffic anomaly | `anomaly_detector.py` | Builds a baseline of CPU, memory, disk and network use, then alerts on values above mean + 3σ. |

### 5 · Browser privacy analyzer
<sub>`browser_analyzer.py`</sub>

- Reads the Chrome and Edge `Cookies` SQLite databases directly.
- Sorts cookies into Critical, High, Medium and Low risk (auth/session, trackers, general, functional).
- **Clear tracking cookies** removes only trackers. **Clear ALL cookies** removes everything after a confirmation.

### 6 · System health and performance
<sub>`src1/system_health.js`, `src1/cpu_lookup.js`</sub>

- Live CPU, memory, disk and uptime with a 0–100 health score.
- Optional CPU spec lookup from MongoDB.
- The local AI turns the metrics into a bottleneck analysis and summary.

### 7 · Offline AI assistant
<sub>`llm_service.py`, `src1/llm_client.js`</sub>

- Runs **Phi-2** (4-bit GGUF, about 1.7 GB) through `llama-cpp-python` on the CPU. Uses TinyLlama for short tasks when it is installed.
- Chat, performance analysis, health summaries and remarks on deleted files for reports.

### 8 · KAYO Engine (Developer mode)
<sub>KAYO stands for **Kernel Aware Yielding Orchestrator**. Each tool runs as a Python subprocess started by the Electron main process.</sub>

| Tool | File | What it does |
|---|---|---|
| 🔎 **Mode 1 · Observe** | `kayo_scanner.py` | Scans an existing website: sensitive files, admin panels, missing security headers, error and credential leakage, broken auth, open redirects, 15 common ports, SSL/TLS (expiry, weak ciphers, self-signed, HTTP→HTTPS), DNS (SPF, DMARC, subdomains), rate limiting on `/login`, CORS, cookie flags, risky HTTP methods and the nosniff header. |
| 🚢 **Mode 2 · Deploy + Observe** | `kayo_deploy.py` | Takes a GitHub repo or ZIP, detects the stack, injects logging middleware, builds with **Cloud Build**, deploys to **Cloud Run**, then runs the Mode 1 scan on the live URL. Calls GCP REST APIs with a service-account JWT, so no gcloud CLI is needed. |
| 🧭 **Backend discovery** | `kayo_backend_discovery.py` | Downloads a frontend's JS bundles, extracts backend URLs (Render, Railway, Heroku, Fly, Vercel, Supabase, Cloud Run, Azure, ...) and checks they're live. |
| ⏱️ **Uptime monitor** | `kayo_monitor.py` | Polls an endpoint, builds a latency baseline and flags degradation in real time. |
| 💥 **Stress tester** | `kayo_stress.py` | Load-tests DoS resilience with concurrent workers. A hard deadline guarantees the test ends. |
| ☁️ **GCP manager** | `kayo_gcp_manager.py` | Lists and deletes Cloud Run services and cleans up Artifact Registry images. |
| 💬 **WhatsApp alerts** | `kayo_alert_setup.py`, `kayo_alerter/` | One-time setup creates a Pub/Sub topic, a log sink and the `kayo-alerter` Cloud Run service. The alerter runs 24/7, even when SEVE is closed, and messages you on WhatsApp (Baileys) about error-rate spikes (default 30%), traffic spikes (default 5× baseline) and deployments. |

> Only run Stress Tests and Observe scans against systems you own or have written permission to test.

---

## 🏗️ Architecture

### Diagram 1 · SEVE Basic User (monitoring and erasure)

Everything an end user gets. It all runs on the local machine, with no network calls.

```mermaid
flowchart TB
    User([👤 Basic User])

    subgraph Electron["🖥️ SEVE Desktop (Electron)"]
        direction TB
        subgraph Renderer["Renderer Process (UI)"]
            UI["index.html + script.js<br/>styles.css, Lucide icons"]
            AIUI["ai_features.js<br/>Chat / Performance / Health"]
        end
        Preload["preload.js<br/>contextBridge API"]
        subgraph Main["Main Process (src1/main.js)"]
            IPC["IPC Handlers"]
            Elev["Admin Elevation Check"]
            Health["system_health.js<br/>cpu_lookup.js"]
            LLMC["llm_client.js<br/>local_ai.js / local_ai_chat.js"]
            PDF["jsPDF<br/>Certificate builder"]
        end
    end

    subgraph Py["🐍 Python Workers (embedded python/ runtime)"]
        direction TB
        subgraph Erase["Erasure & Verification"]
            Drive["drive_scanner.py<br/>drive list / analysis / search"]
            Wipe["wipe_utils.py<br/>Levels 1 / 2 / 3 / 5"]
            Report["report/generate_seve_report.py"]
        end
        subgraph Mon["Monitoring"]
            Mal["malware_detector.py"]
            Net["network_monitor.py"]
            Exf["exfiltration_detector.py"]
            Ano["anomaly_detector.py"]
        end
        subgraph Priv["Privacy & Forensics"]
            Brw["browser_analyzer.py"]
            For["forensic_scanner.py"]
        end
        LLM["llm_service.py<br/>llama-cpp-python"]
    end

    subgraph Local["💾 Local Machine Resources"]
        Disk[("Drives / raw sectors<br/>\\\\.\\C:")]
        OS[("Windows APIs<br/>PowerShell, psutil, watchdog")]
        Cookies[("Chrome / Edge<br/>Cookies SQLite")]
        Model[("models/phi-2-q4.gguf")]
        Out[("JSON manifest +<br/>PDF certificate")]
    end

    User --> UI
    UI <--> Preload
    AIUI <--> Preload
    Preload <-->|ipcRenderer.invoke / on| IPC
    IPC --> Elev
    IPC --> Health
    IPC --> LLMC
    IPC --> PDF
    IPC -->|spawn + JSON stdout| Drive & Wipe & Report
    IPC -->|spawn + JSON stdout| Mal & Net & Exf & Ano
    IPC -->|spawn + JSON stdout| Brw & For
    LLMC <-->|JSON over stdin/stdout| LLM

    Drive --> Disk
    Wipe --> Disk
    For --> Disk
    Mal & Net & Exf & Ano --> OS
    Health --> OS
    Brw --> Cookies
    LLM --> Model
    Report --> Out
    PDF --> Out

    classDef red fill:#E10600,stroke:#8B0000,color:#ffffff;
    classDef dark fill:#1A0000,stroke:#E10600,stroke-width:2px,color:#ffffff;
    classDef soft fill:#FFE9E8,stroke:#E10600,stroke-width:2px,color:#1A0000;
    class UI,AIUI,IPC,Wipe,For,LLM red;
    class Preload,Elev,Health,LLMC,PDF,Drive,Report,Mal,Net,Exf,Ano,Brw dark;
    class Disk,OS,Cookies,Model,Out soft;
```

### Diagram 2 · SEVE Developer mode (KAYO Engine)

What Developer mode adds on its own. The developer unlocks KAYO through the login gate. The main process then runs each KAYO tool as a Python subprocess, which talks to target websites and to Google Cloud. The WhatsApp alerter keeps running in the cloud after SEVE is closed.

```mermaid
flowchart TB
    DEV([🧑‍💻 Developer])

    subgraph Desktop["🖥️ SEVE Desktop (Electron)"]
        direction TB
        UI["Renderer UI<br/>KAYO screens in script.js"]
        Gate{"Login gate<br/>Basic → Developer"}
        Main["Main Process (src1/main.js)<br/>kayo-* IPC channels<br/>subprocess manager"]

        subgraph Kayo["⚙️ KAYO Engine (Python workers)"]
            direction TB
            subgraph Observe["Observe & test"]
                K1["Mode 1: Observe<br/>kayo_scanner.py"]
                KD["Backend Discovery<br/>kayo_backend_discovery.py"]
                KM["Uptime Monitor<br/>kayo_monitor.py"]
                KS["Stress Tester<br/>kayo_stress.py"]
            end
            subgraph Cloud["Deploy & manage"]
                K2["Mode 2: Deploy + Observe<br/>kayo_deploy.py"]
                KG["GCP Manager<br/>kayo_gcp_manager.py"]
            end
            subgraph Alerts["Alerting"]
                KA["Alert Setup<br/>kayo_alert_setup.py"]
                KW["WhatsApp QR link<br/>kayo_wa_setup.js"]
            end
        end
        KH[("kayo_history.json<br/>kayo_deploy_history.json")]
        Key[("kayo-gcp-key.json")]
    end

    subgraph Targets["🌐 Targets"]
        Site["Website / API<br/>(owned or authorised)"]
        Repo["GitHub repo / ZIP"]
    end

    subgraph GCP["☁️ Google Cloud Platform"]
        direction TB
        CB["Cloud Build"] --> AR[("Artifact Registry")] --> CR["Cloud Run<br/>deployed apps"]
        CR --> Logs["Cloud Logging"] --> Sink["Log Sink"] --> PS["Pub/Sub"]
        PS --> Alerter["kayo-alerter (24/7)<br/>Cloud Run"]
    end

    WA([💬 WhatsApp])

    DEV --> UI --> Gate --> Main
    Main -->|spawn, JSON-lines stdout| K1 & KD & KM & KS & K2 & KG & KA
    K1 & KD & KM & KS -->|HTTP / TLS / DNS / load| Site
    K2 -->|clone / extract| Repo
    K1 & K2 & KS --> KH
    K2 & KG & KA -->|signed JWT → OAuth2| Key
    K2 -->|submit build| CB
    K2 -->|scan live URL| CR
    KG -->|list / delete / clean| CR
    KA -->|topic + sink + deploy| PS
    KW -->|session baked into image| Alerter
    Alerter -->|error / spike / deploy alerts| WA

    classDef red fill:#E10600,stroke:#8B0000,color:#ffffff;
    classDef dark fill:#1A0000,stroke:#E10600,stroke-width:2px,color:#ffffff;
    classDef soft fill:#FFE9E8,stroke:#E10600,stroke-width:2px,color:#1A0000;
    classDef cloud fill:#E8F0FE,stroke:#4285F4,stroke-width:2px,color:#0B3D91;
    class UI,Gate,Main red;
    class K1,KD,KM,KS,K2,KG,KA,KW dark;
    class KH,Key,Site,Repo,WA soft;
    class CB,AR,CR,Logs,Sink,PS,Alerter cloud;
```

### Diagram 3 · Complete system (Basic User + Developer mode)

Both modes together. The SEVE Core block is the offline core from Diagram 1, and the KAYO Engine block is Diagram 2.

```mermaid
flowchart LR
    BU([👤 Basic User])
    DEV([🧑‍💻 Developer])

    subgraph Desktop["🖥️ SEVE Desktop (Electron, Windows)"]
        direction TB
        UI["Renderer UI<br/>index.html / script.js"]
        Gate{"Mode Toggle<br/>Basic ⇄ Developer<br/>(login gate)"}
        Preload["preload.js<br/>contextBridge"]
        Main["Main Process<br/>src1/main.js<br/>IPC handlers + subprocess manager"]

        subgraph Core["🔒 SEVE Core (offline)"]
            direction TB
            EraseC["Erasure Engine<br/>drive_scanner.py / wipe_utils.py"]
            RepC["Reports<br/>generate_seve_report.py + jsPDF"]
            MonC["Monitors<br/>malware / network /<br/>exfiltration / anomaly"]
            PrivC["Browser Privacy +<br/>Forensic Scanner"]
            HealthC["System Health +<br/>Performance"]
            AIC["Local AI<br/>llm_service.py + Phi-2 GGUF"]
        end

        subgraph Kayo["⚙️ KAYO Engine (Developer only)"]
            direction TB
            K1["Mode 1: Observe<br/>kayo_scanner.py"]
            K2["Mode 2: Deploy + Observe<br/>kayo_deploy.py"]
            KD["Backend Discovery<br/>kayo_backend_discovery.py"]
            KM["Uptime Monitor<br/>kayo_monitor.py"]
            KS["Stress Tester<br/>kayo_stress.py"]
            KG["GCP Manager<br/>kayo_gcp_manager.py"]
            KA["Alert Setup<br/>kayo_alert_setup.py"]
            KW["WhatsApp QR link<br/>kayo_wa_setup.js (Baileys)"]
            KH[("kayo_history.json<br/>kayo_deploy_history.json")]
        end
        Key[("kayo-gcp-key.json<br/>service account")]
    end

    subgraph Internet["🌐 Target Websites / APIs"]
        Site["Any website / API<br/>(owned or authorised)"]
        Repo["GitHub repo / ZIP"]
    end

    subgraph GCP["☁️ Google Cloud Platform"]
        direction TB
        CB["Cloud Build"]
        AR[("Artifact Registry<br/>kayo-deployments")]
        CR["Cloud Run<br/>user's deployed apps"]
        Logs["Cloud Logging"]
        Sink["Log Sink"]
        PS["Pub/Sub<br/>kayo-alerts / kayo-alerts-sub"]
        Alerter["Cloud Run: kayo-alerter (24/7)<br/>kayo_alerter/main.py + send_wa.js"]
    end

    WA([💬 WhatsApp recipients])

    BU --> UI
    DEV --> UI
    UI --> Gate
    Gate -->|Basic| Core
    Gate -->|Developer| Kayo
    UI <--> Preload <-->|IPC| Main
    Main -->|spawn, JSON stdout| Core
    Main -->|spawn, JSON stdout<br/>kayo-* channels| Kayo

    K1 -->|HTTP / TLS / DNS / ports| Site
    KD -->|fetch JS bundles| Site
    KM -->|poll| Site
    KS -->|concurrent load| Site
    K2 -->|clone / extract| Repo
    K1 & K2 & KD & KM & KS --> KH

    K2 & KG & KA -->|JWT → OAuth2 token| Key
    K2 -->|submit build| CB
    CB --> AR
    AR -->|deploy| CR
    K2 -->|run Mode 1 on live URL| CR
    KG -->|list / delete| CR
    KG -->|clean images| AR
    KA -->|create topic + sink,<br/>deploy alerter| PS
    KA --> Alerter
    KW -->|session files baked<br/>into alerter image| Alerter

    CR --> Logs --> Sink --> PS
    PS -->|pull| Alerter
    Alerter -->|error rate / spike /<br/>deploy events| WA

    classDef red fill:#E10600,stroke:#8B0000,color:#ffffff;
    classDef dark fill:#1A0000,stroke:#E10600,stroke-width:2px,color:#ffffff;
    classDef soft fill:#FFE9E8,stroke:#E10600,stroke-width:2px,color:#1A0000;
    classDef cloud fill:#E8F0FE,stroke:#4285F4,stroke-width:2px,color:#0B3D91;
    class UI,Gate,Main,EraseC,AIC red;
    class Preload,RepC,MonC,PrivC,HealthC,K1,K2,KD,KM,KS,KG,KA,KW dark;
    class KH,Key,Site,Repo,WA soft;
    class CB,AR,CR,Logs,Sink,PS,Alerter cloud;
```

### How the processes talk to each other

| Link | Mechanism |
|---|---|
| Renderer ↔ Main | Electron IPC (`ipcRenderer.invoke`, `ipcMain.handle`). The renderer reaches it only through `contextBridge` in `preload.js`. |
| Main → Python workers | `child_process.spawn` with the embedded interpreter (`python/python.exe`) or system Python. Workers write **one JSON object per line** to stdout. Main parses each line and forwards progress events (`kayo-progress`, `kayo-stress-progress`, `kayo-monitor-event`, ...) to the renderer. stderr goes to `electron.log`. |
| Main ↔ LLM | One long-running `llm_service.py` process takes JSON commands (`load`, `generate`, ...) on stdin and replies with JSON on stdout. The model loads once at startup. |
| KAYO → GCP | Direct REST calls (Cloud Build, Cloud Run, Artifact Registry, Pub/Sub, Logging). The OAuth2 token comes from a JWT signed with the service-account key. |
| Cloud Run apps → Alerter | Cloud Logging → Log Sink → Pub/Sub → `kayo-alerter` pull subscription → `send_wa.js` (Baileys) → WhatsApp. |
| Privilege | `main.js` checks for admin rights on startup and relaunches itself elevated. Raw disk access and formatting need admin. `SEVE_SKIP_ELEVATION=1` skips this for development. |

---

## 🧰 Tech stack

| Area | Technology |
|---|---|
| **Desktop shell** | Electron 38, packaged with electron-builder (NSIS installer + portable `.exe`) |
| **UI** | HTML5, CSS3, vanilla JavaScript, Lucide icons. No frontend framework. |
| **Main process** | Node.js (Electron runtime), `dotenv`, IPC handlers, subprocess orchestration |
| **System workers** | Python 3.12 (embedded runtime in `python/`) with `psutil`, `watchdog`, `pywin32`, `sqlite3`, `requests`, `cryptography` |
| **OS integration** | PowerShell (`Get-Disk`, `Get-Volume`, `Format-Volume`), Win32 raw device I/O |
| **Reports** | jsPDF (Node), ReportLab + Pillow (Python) |
| **Optional data** | MongoDB for CPU spec lookup |
| **Cloud (KAYO)** | Google Cloud Run, Cloud Build, Artifact Registry, Pub/Sub, Cloud Logging |
| **Messaging (KAYO)** | Baileys (`@whiskeysockets/baileys`), `pino`, `qrcode-terminal`. WhatsApp alerts without the paid Business API. |
| **Containers** | Docker (`node:20-slim` + Python 3) for the `kayo-alerter` image |

### AI used

| Model / service | What it does |
|---|---|
| **Microsoft Phi-2 · Q4 GGUF** via **llama.cpp** (`llama-cpp-python`) | Offline chat, performance and health analysis, remarks on deleted files for reports. Runs on the CPU, about 2.5 GB RAM. |
| **TinyLlama** (optional) | Faster model for short tasks when installed. SEVE falls back to Phi-2 otherwise. |

---

## 📱 SEVE Android

<div align="center">
<img src="android/SEVE-logo-black.png" alt="SEVE Android" width="110" />

**SEVE on the phone: securely erase media, prove it with a signed certificate, and spot risky apps.**

<a href="android/README.md"><b>Full technical README → android/README.md</b></a>
</div>

SEVE Android is a native Kotlin app that lives in [`android/`](android/). It is a separate Gradle project and shares no code with the desktop app. It runs on Android 8.0+ (API 26) and targets API 34. Almost everything runs on the device. The only network calls are an optional public-IP lookup and the Play Integrity check.

| | Feature | What it does |
|:-:|---|---|
| 🔥 | **Secure erase** | Overwrites each selected file in place (DoD 3-pass, 7-pass or a 35-pass Gutmann-style pattern), deletes it, then removes its MediaStore entry so it disappears from the gallery. |
| 🧹 | **Format** | Erases every media file on the phone, or erases media and then runs a full factory reset through Device Admin. |
| 🧾 | **Signed certificates** | Two PDFs per run (summary + full file list) saved to `Downloads/SEVE`. The file list is signed with SHA256withRSA using a 2048-bit key held in the Android Keystore. |
| 🗂️ | **Media & trash scanner** | Walks all of shared storage for images, video, audio, documents and APKs, including items in the Android 11+ trash. |
| 🛡️ | **App security** | Scores every installed app by its dangerous permissions and behaviour, flags sideloaded apps and shows a 0–100 threat index. |
| 📡 | **Monitors** | A background service alerts when an app gains microphone or camera access. Also battery/CPU, recent app activity, per-app network use and an APK permission scanner. |

### SEVE Android architecture

```mermaid
flowchart TB
    U([📱 Phone user])

    subgraph UI["🎨 UI layer (Jetpack Compose + Material 3)"]
        direction LR
        NAV["SeveNavigation<br/>Splash · Home · Media · Apps · Format"]
        SCR["Screens<br/>Deletion · Security · Monitor"]
        VM["ViewModels (Hilt)<br/>StateFlow → Compose"]
    end

    subgraph DOM["⚙️ Domain layer"]
        direction LR
        ER["SecureEraser<br/>+ VerificationEngine"]
        CERT["DeletionCertificateGenerator<br/>PdfDocument + SHA256withRSA"]
        SCAN["MediaScanner · AppScanner"]
        SEC["SecurityAnalyzer<br/>PlayIntegrityChecker"]
    end

    subgraph DATA["💾 Data layer"]
        direction LR
        REPO["Repositories<br/>File · App · Erase"]
        ROOM[("Room<br/>erase_logs")]
    end

    subgraph BG["🔔 Background"]
        PMS["PrivacyMonitorService<br/>foreground, polls every 5 s"]
        BOOT["BootReceiver"]
        DA["DeviceAdminManager<br/>wipeData()"]
    end

    subgraph OS["🤖 Android platform"]
        direction LR
        FS[("Shared storage<br/>+ MediaStore")]
        KS[("Android Keystore")]
        PM["PackageManager<br/>AppOps · UsageStats"]
        DL[("Downloads/SEVE<br/>PDF certificates")]
    end

    U --> NAV --> SCR --> VM
    VM --> ER & CERT & SCAN & SEC & REPO & DA
    REPO --> ROOM
    ER --> FS
    SCAN --> FS
    SCAN & SEC --> PM
    CERT --> KS
    CERT --> DL
    CERT -->|reads logs| ROOM
    BOOT --> PMS --> PM

    classDef red fill:#E53E3E,stroke:#B91C1C,color:#ffffff;
    classDef dark fill:#1A1A1A,stroke:#E53E3E,stroke-width:2px,color:#ffffff;
    classDef soft fill:#FFEBEE,stroke:#E53E3E,stroke-width:2px,color:#1A1A1A;
    class NAV,ER,CERT,PMS red;
    class SCR,VM,SCAN,SEC,REPO,BOOT,DA dark;
    class ROOM,FS,KS,PM,DL soft;
```

### SEVE Android tech stack

| Area | Technology |
|---|---|
| **Language & build** | Kotlin 1.9.0, Android Gradle Plugin 8.1.4, Gradle 8.5, Java 17, KSP |
| **UI** | Jetpack Compose 1.5.4, Material 3, Navigation Compose, Core SplashScreen, Media3 ExoPlayer (splash video), Coil (image and video thumbnails) |
| **Architecture** | MVVM with Hilt 2.48.1 dependency injection, Kotlin Coroutines + StateFlow |
| **Storage** | Room 2.6.0 (`erase_logs`), MediaStore, FileProvider |
| **Security** | Android Keystore (RSA 2048, SHA256withRSA), Device Admin (`wipe-data`, `force-lock`), Play Integrity API |
| **System APIs** | PackageManager, AppOpsManager, UsageStatsManager, StorageStatsManager, TrafficStats, ConnectivityManager, BatteryManager |

---

## 🦀 Future scope: Rust and Go

Python made SEVE quick to build, but the hot paths are I/O- and CPU-bound loops limited by the GIL and interpreter overhead. The plan keeps Electron as the UI and keeps the same **JSON-lines over stdout** contract, so each worker can be swapped for a compiled binary one at a time without touching the frontend.

### 🦀 Rust: low-level, safety-critical work on the local machine

| Component | Today | Planned Rust replacement | Why |
|---|---|---|---|
| Erasure engine | `wipe_utils.py` | `seve-wipe` binary using `windows-rs` for `DeviceIoControl`, unbuffered aligned writes (`FILE_FLAG_NO_BUFFERING`) and multi-threaded free-space fill | Saturates disk bandwidth. Real multi-pass standards (DoD 5220.22-M 3/7-pass, NIST 800-88 Purge, Gutmann 35-pass) with read-back verification of every pass. Memory safety in code that writes to raw devices. |
| ATA/NVMe secure erase | PowerShell fallback | Direct `IOCTL_ATA_PASS_THROUGH` / NVMe Format and Sanitize commands | Firmware-level erasure of SSDs, including the over-provisioned area file overwrites can't reach |
| Forensic scanner | `forensic_scanner.py` | `seve-carve`: memory-mapped sector reads, SIMD signature search (`memchr`, `aho-corasick`), parallel carving with `rayon` | Brings scan speed from about 5 MB/s close to the disk's sequential read speed |
| Drive scanner / search | `drive_scanner.py` | Parallel directory walk (`jwalk` / `ignore`) and reading the NTFS MFT directly | Indexes a whole drive in seconds instead of within a time budget |
| Filesystem / malware monitor | `malware_detector.py` (watchdog) | `ReadDirectoryChangesW` / ETW consumer | Lower latency and accurate per-process attribution |
| Certificate signing | Planned | `ed25519-dalek` / `ring` signing of the JSON manifest, with its hash embedded in the PDF | Certificates anyone can check for tampering |
| Native Node bridge | spawn + stdout | Optional `napi-rs` addon | No process start-up cost for small, frequent calls such as health metrics |

### 🐹 Go: concurrent network work for KAYO and the cloud side

| Component | Today | Planned Go replacement | Why |
|---|---|---|---|
| Stress tester | `kayo_stress.py` (threads) | Goroutine worker pool with `net/http` keep-alive and HDR latency histograms | Tens of thousands of concurrent requests from one laptop, with accurate p50/p95/p99 |
| Website scanner | `kayo_scanner.py` | Concurrent checks (ports, TLS, DNS, headers, CORS) using `crypto/tls` and `miekg/dns` | All checks run in parallel, so a full scan finishes in seconds |
| Uptime monitor / backend discovery | `kayo_monitor.py`, `kayo_backend_discovery.py` | One long-running Go daemon for many targets | Many endpoints in one process with very little memory |
| GCP deploy / manager | `kayo_deploy.py`, `kayo_gcp_manager.py` | Official `cloud.google.com/go` SDKs | Typed APIs, built-in retries, no hand-written JWT code |
| Alerter service | `kayo_alerter/main.py` + Node `send_wa.js` | Go Pub/Sub consumer with WhatsApp through `whatsmeow` | One static binary in a distroless image of about 10 MB instead of Node + Python, with faster Cloud Run cold starts |
| Network / exfiltration monitors | `network_monitor.py`, `exfiltration_detector.py` | Go agent using the Windows IP Helper API / ETW network events | Event-driven instead of polling, so fewer short-lived connections are missed |

### Migration path

```mermaid
flowchart LR
    A["1. Freeze JSON-lines<br/>schema per worker"] --> B["2. Rust: wipe engine<br/>+ forensic carving"]
    B --> C["3. Go: stress tester<br/>+ scanner"]
    C --> D["4. main.js uses binary<br/>if present, else Python"]
    D --> E["5. Retire each Python worker<br/>after tests on real drives"]
    E --> F["6. Long term:<br/>Electron → Tauri"]

    classDef red fill:#E10600,stroke:#8B0000,color:#ffffff;
    classDef dark fill:#1A0000,stroke:#E10600,stroke-width:2px,color:#ffffff;
    class A,C,E red;
    class B,D,F dark;
```

Moving the shell to **Tauri** (Rust) would cut installer size and memory use while keeping the existing HTML/CSS/JS UI.

### Other planned work

- Signed erasure certificates with a public verification page
- GPU-accelerated local inference (CUDA/Vulkan builds of llama.cpp) and larger local models
- Bootable USB edition for wiping an OS drive while that OS isn't running
- Automated threat response (process kill, network block) driven by the monitors
- Linux and macOS support (block-device erasure, `inotify` / `FSEvents`)
- Server-side authentication for Developer mode
- Internationalisation

---

## 🛡️ Security notes

| | |
|---|---|
| 🔌 **Offline by default** | Basic User mode makes no network calls. Only KAYO and the optional MongoDB and OpenRouter integrations use the network. |
| ✋ **You confirm destructive actions** | Wipes, sector wipes and cookie clearing run only after an explicit confirmation, and erasure runs with admin rights. |
| 🔑 **Secrets stay out of git** | `kayo-gcp-key.json`, `.env` and `kayo_alerter/wa_session/` (WhatsApp login) must never be committed. Treat any key or session that was committed as compromised and rotate it. |
| ⚠️ **Known limitations** | The Developer-mode login is checked in the renderer, so it is a UI gate and not a security boundary. The installer currently bundles the GCP service-account key; production builds should fetch credentials at runtime. |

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
<summary><b>Repository layout</b></summary>

| Path | Contents |
|---|---|
| `src1/main.js` | Main process: IPC handlers, elevation, subprocess manager |
| `src1/preload.js` | `contextBridge` API exposed to the renderer |
| `src1/system_health.js`, `cpu_lookup.js`, `ai_summary.js` | Health metrics, score, optional MongoDB lookup, AI summaries |
| `src1/llm_client.js`, `local_ai.js`, `local_ai_chat.js` | Local AI client, model selection and warm-up, chat backend |
| `src1/wipe_utils.py` | Erasure engine (Levels 1/2/3/5, overwrite, format) |
| `src1/renderer/` | `index.html`, `script.js`, `ai_features.js`, stylesheets, `lucide.js` |
| `drive_scanner.py` | Drive listing, filesystem analysis, search |
| `forensic_scanner.py` | Raw sector scan, carving, view / export / wipe |
| `browser_analyzer.py` | Chrome / Edge cookie risk analysis and clearing |
| `malware_detector.py`, `network_monitor.py`, `exfiltration_detector.py`, `anomaly_detector.py` | Security monitors |
| `llm_service.py`, `download_model.py` | Local LLM service and model download |
| `report/generate_seve_report.py` | PDF / JSON report generator |
| `kayo_*.py` | KAYO tools: scanner, deploy, backend discovery, monitor, stress, GCP manager, alert setup |
| `kayo_wa_setup.js` | One-time WhatsApp QR link (Baileys) |
| `kayo_alerter/` | 24/7 Cloud Run alerter: `main.py`, `send_wa.js`, `Dockerfile` |
| `python/` | Embedded Python 3.12 runtime bundled with the installer |
| `models/` | GGUF models (not in git) |
| `assets/`, `build/` | Logo, icons, app manifest |
| `scripts/setup.bat`, `setup.ps1` | Environment setup helpers |
| `android/` | SEVE Android, a separate Gradle project. See [`android/README.md`](android/README.md). |

</details>

<details>
<summary><b>Prerequisites and Python setup</b></summary>

- Windows 10/11 (x64). Raw disk access, PowerShell storage cmdlets and `pywin32` are Windows-only.
- Node.js 18+ and npm
- Python 3.11 or 3.12, or the embedded runtime in `python/`
- 8 GB RAM recommended (the model needs about 2.5 GB). The CPU must support AVX2.
- About 5 GB free disk space

To install Python packages into the embedded interpreter instead of system Python:

```bash
python -m pip install -r requirements.txt --target python/Lib/site-packages
```

</details>

<details>
<summary><b>Configuration</b></summary>

### `.env`

```env
SEVE_OFFLINE=1              # Use only local AI (no external API calls)
SEVE_SKIP_ELEVATION=1       # Skip admin elevation (development only)
MONGODB_URI=your_uri        # Optional: MongoDB for CPU spec lookup
OPENROUTER_API_KEY=your_key # Optional: cloud AI fallback, ignored when SEVE_OFFLINE=1
```

### KAYO alerter (Cloud Run environment variables)

| Variable | Default | Meaning |
|---|---|---|
| `GCP_PROJECT` | (project ID) | Project that owns the Pub/Sub subscription |
| `PUBSUB_SUBSCRIPTION` | `kayo-alerts-sub` | Subscription to pull log events from |
| `WHATSAPP_NUMBER` | (empty) | Comma-separated recipients with country code |
| `ERROR_RATE_THRESHOLD` | `0.3` | Alert when more than 30% of requests are errors |
| `SPIKE_MULTIPLIER` | `5.0` | Alert when traffic exceeds 5× the baseline |
| `PORT` | `8080` | Health-check port |

</details>

<details>
<summary><b>Set up KAYO (Developer mode)</b></summary>

1. Create a GCP project and enable Cloud Run, Cloud Build, Artifact Registry, Pub/Sub and Cloud Logging.
2. Create a service account with the roles those APIs need. Save its key as `kayo-gcp-key.json` in the project root. The file is git-ignored.
3. Set the GCP project ID and region constants at the top of the `kayo_*.py` files.
4. For WhatsApp alerts, run `node kayo_wa_setup.js` once and scan the QR code. Then enable alerts in the KAYO screen, which runs `kayo_alert_setup.py`.

</details>

<details>
<summary><b>Build an installer</b></summary>

```bash
npm run dist:win     # NSIS installer + portable exe → dist/
npm run pack         # Unpacked build for quick testing
```

The installer requests administrator rights (`requireAdministrator`). It bundles the embedded Python runtime, the models, the report assets, every worker script and the KAYO alerter as `extraResources`.

</details>

<details>
<summary><b>Troubleshooting</b></summary>

| Problem | Fix |
|---|---|
| Model not found | Check that `models/phi-2-q4.gguf` exists and is about 1.7 GB. If not, run `python download_model.py` again. |
| First AI reply is slow | The model loads at startup (about 30 s). Later replies take 5–30 s on a CPU. |
| Out of memory | The model needs about 2.5 GB free RAM. Close other apps. |
| A Python monitor exits with code 1 | Check `electron.log`, where stderr from every worker is captured. Run the script on its own to see the full error. |
| Wipe or forensic scan fails | Start with `run-dev-admin.bat` or `npm start`. Raw disk access needs admin. |
| Cookie clearing fails | Close Chrome or Edge first. Both lock their cookie database while running. |
| `llama_cpp` import error | Run `python -c "from llama_cpp import Llama; print('OK')"`. If it fails, reinstall `llama-cpp-python`. |

</details>

---

<div align="center">

<img src="assets/SEVE%20red.svg" alt="SEVE" width="100" />

<br />

<sub>MIT License · Built by DeadCode Labs</sub>

</div>
