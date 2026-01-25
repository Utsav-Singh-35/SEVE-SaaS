# SEVE Security Features - Testing Guide

## Prerequisites

1. **Run as Administrator** - Required for forensic scanning and network monitoring
2. **Close Chrome/Edge** - Required for browser privacy scanning
3. **Install Dependencies**:
   ```bash
   python\python.exe -m pip install -r requirements.txt
   ```

## Feature 1: Browser Privacy Analyzer

### Test Steps:
1. Close all Chrome/Edge browsers
2. Navigate to "Browser Privacy" section
3. Click "Scan Browser Data"

### Expected Results:
- Shows statistics: Critical, High, Medium, Low risk cookies
- Displays cookie list with risk badges
- Shows tracking cookies, authentication cookies, functional cookies

### Edge Cases Tested:
- ✅ Browser not installed → Error message
- ✅ Browser still open → "Close Chrome/Edge" error
- ✅ No cookies found → Empty state with message
- ✅ Invalid database format → Graceful error

---

## Feature 2: Forensic Visibility Engine

### Test Steps:
1. Run app as Administrator
2. Navigate to "Forensic Scan" section
3. Select drive (C:, D:, etc.)
4. Set sectors to scan (default: 10,000)
5. Click "Start Forensic Scan"

### Expected Results:
- Progress bar shows scanning progress
- Displays sectors scanned and files found
- Shows file type summary (JPEG, PNG, PDF, etc.)
- Lists sample findings with sector locations

### Edge Cases Tested:
- ✅ Not running as admin → "Run as Administrator" error
- ✅ Invalid drive letter → "Drive not found" error
- ✅ Drive not accessible → Graceful error
- ✅ No files found → Shows "No deleted files found"

---

## Feature 3: Self-Replicating Malware Detection

### Test Steps:
1. Navigate to "Malware Detection" section
2. Set monitor path (default: C:\Temp)
3. Click "Start Monitoring"
4. **Trigger test**: Create 60+ files rapidly in C:\Temp

### Test Script (PowerShell):
```powershell
# Create test directory
mkdir C:\Temp -ErrorAction SilentlyContinue

# Create 60 files rapidly
for ($i=1; $i -le 60; $i++) {
    New-Item -Path "C:\Temp\test_$i.txt" -ItemType File -Force
}
```

### Expected Results:
- Status changes to "Monitoring Active"
- Alert appears when >50 files created in <60 seconds
- Shows: location, files created, rate, severity

### Edge Cases Tested:
- ✅ Path doesn't exist → Error message
- ✅ Path is not a directory → Error message
- ✅ No rapid file creation → No alerts (normal operation)
- ✅ Stop monitoring → Cleans up properly

---

## Feature 4: Network Monitor (Data Leak Detection)

### Test Steps:
1. Navigate to "Network Monitor" section
2. Set duration (default: 60 seconds)
3. Click "Start Monitoring"
4. **Trigger test**: Generate network activity (download files, browse websites)

### Test Script (PowerShell):
```powershell
# Generate network activity
for ($i=1; $i -le 20; $i++) {
    Invoke-WebRequest -Uri "https://www.google.com" -UseBasicParsing | Out-Null
    Start-Sleep -Milliseconds 100
}
```

### Expected Results:
- Status shows "Monitoring Active"
- Alerts on high-frequency connections (>10 conn/sec)
- Shows: process, PID, destination, rate, severity

### Edge Cases Tested:
- ✅ Not running as admin → "Run as Administrator" warning
- ✅ No network activity → No alerts (normal operation)
- ✅ Monitor completes → Status shows "Monitoring Complete"

---

## Feature 5: Exfiltration Detection

### Test Steps:
1. Navigate to "Exfiltration" section
2. Set duration (default: 60 seconds)
3. Click "Start Detection"
4. **Trigger test**: Copy large files while maintaining network connection

### Test Script (PowerShell):
```powershell
# Copy large file repeatedly (simulates high read activity)
$source = "C:\Windows\System32\ntoskrnl.exe"
for ($i=1; $i -le 100; $i++) {
    Copy-Item $source "C:\Temp\copy_$i.exe" -Force
}
```

### Expected Results:
- Status shows "Detection Active"
- Alerts when process reads >100MB with active connections
- Shows: process, data read, connections, remote IPs, severity

### Edge Cases Tested:
- ✅ No suspicious activity → No alerts
- ✅ High read without network → No alert (not exfiltration)
- ✅ Network without high read → No alert (normal operation)

---

## Feature 6: Traffic Anomaly Detection

### Test Steps:
1. Navigate to "Anomaly Detection" section
2. Set baseline duration (default: 30 seconds)
3. Set monitor duration (default: 60 seconds)
4. Click "Start Analysis"
5. **Wait for baseline** (progress bar shows 0-100%)
6. **Trigger test**: Generate CPU/disk/network spike

### Test Script (PowerShell):
```powershell
# Generate CPU spike
$jobs = @()
for ($i=1; $i -le 4; $i++) {
    $jobs += Start-Job -ScriptBlock {
        $end = (Get-Date).AddSeconds(30)
        while ((Get-Date) -lt $end) {
            $x = 1..1000000 | ForEach-Object { $_ * $_ }
        }
    }
}

# Wait and cleanup
Start-Sleep -Seconds 30
$jobs | Stop-Job
$jobs | Remove-Job
```

### Expected Results:
- Progress bar shows baseline establishment (0-100%)
- Status changes to "Monitoring for Anomalies"
- Alerts on spikes >3 standard deviations from baseline
- Shows: anomaly type, value, baseline, threshold

### Edge Cases Tested:
- ✅ Insufficient samples → Error message
- ✅ No anomalies → No alerts (normal operation)
- ✅ Multiple anomalies → Shows all in single alert

---

## Common Issues & Solutions

### Issue: "Access Denied" errors
**Solution**: Run app as Administrator (right-click → Run as administrator)

### Issue: Browser scan fails
**Solution**: Close all Chrome/Edge windows and try again

### Issue: No alerts appearing
**Solution**: 
- Ensure you're triggering the test conditions (see test scripts above)
- Check that monitoring is actually active (status indicator should be green)
- Verify duration is long enough for test to complete

### Issue: Python script not found
**Solution**: Ensure all .py files are in the root directory with the executable

### Issue: "psutil not installed" error
**Solution**: Run `python\python.exe -m pip install -r requirements.txt`

---

## Performance Notes

- **Browser Scanner**: ~2-5 seconds for 1000 cookies
- **Forensic Scanner**: ~5-10 seconds for 10,000 sectors
- **Malware Detector**: Real-time, <100ms per file event
- **Network Monitor**: ~2 second polling interval
- **Exfiltration Detector**: ~3 second polling interval
- **Anomaly Detector**: Baseline 30s, monitoring variable

---

## Demo Checklist

Before demo, verify:
- [ ] App running as Administrator
- [ ] Chrome/Edge closed
- [ ] C:\Temp directory exists
- [ ] Test scripts ready
- [ ] All dependencies installed
- [ ] Network connection active

---

## Known Limitations

1. **Browser Scanner**: Only supports Chrome/Edge (not Firefox/Safari)
2. **Forensic Scanner**: Requires admin, only scans specified sectors
3. **Malware Detector**: Uses directory-based heuristic (not process-level)
4. **Network Monitor**: Uses connection frequency (not packet inspection)
5. **Exfiltration Detector**: Uses IO counters (not file-level tracking)
6. **Anomaly Detector**: Needs longer baseline for production use (30s is minimal)

---

## Success Criteria

All features should:
- ✅ Load without errors
- ✅ Show proper UI with controls
- ✅ Handle edge cases gracefully
- ✅ Display alerts when triggered
- ✅ Clean up resources on stop
- ✅ Provide clear error messages
