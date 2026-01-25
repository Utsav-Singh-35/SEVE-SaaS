# SEVE Project Structure

## 📁 Essential Directories

```
SEVE-SaaS/
├── .kiro/              # Kiro AI configuration
├── assets/             # Images, icons, logos
├── build/              # Build configuration
├── models/             # AI model (1.67 GB)
│   └── phi-2-q4.gguf
├── node_modules/       # Dependencies (auto-generated)
├── python/             # Embedded Python runtime
├── report/             # PDF report generation
├── scripts/            # Setup scripts
└── src1/               # Main application source
    ├── renderer/       # Frontend UI
    │   ├── ai_features.js
    │   ├── ai_styles.css
    │   ├── index.html
    │   ├── script.js
    │   └── styles.css
    ├── ai_summary.js
    ├── cpu_lookup.js
    ├── llm_client.js
    ├── local_ai.js
    ├── local_ai_chat.js
    ├── main.js
    ├── preload.js
    ├── system_health.js
    └── wipe_utils.py
```

## 📄 Essential Files

### Root Files:
- `.env` - Environment configuration (SEVE_OFFLINE=1)
- `package.json` - Node.js dependencies
- `llm_service.py` - Python AI service
- `drive_scanner.py` - Drive scanning utility
- `wipe_utils.py` - Secure deletion utility
- `requirements.txt` - Python dependencies
- `QUICK_START.md` - Quick reference guide

### Configuration:
- `.gitignore` - Git ignore rules
- `.npmignore` - NPM ignore rules

## 🗑️ Removed (Unnecessary)

- ❌ `test_*.js/py` - Test files (no longer needed)
- ❌ `diag.py` - Diagnostic script
- ❌ `inspect_db.js` - Database inspection
- ❌ `*.log` - Log files
- ❌ `*.json` (temp) - Temporary data files
- ❌ `bootable_gui/` - Unused folder
- ❌ `.vscode/` - Editor config
- ❌ `vendor/` - Unused dependencies
- ❌ `models/.cache/` - Model cache

## 💾 Disk Usage

- **Total project:** ~2.5 GB
- **AI model:** 1.67 GB
- **node_modules:** ~500 MB
- **Python runtime:** ~200 MB
- **Source code:** ~50 MB

## 🚀 Quick Start

```bash
npm start
```

All AI features work offline!
