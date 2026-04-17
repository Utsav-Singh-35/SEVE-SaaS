#!/usr/bin/env python3
"""
Browser Privacy Analyzer - Scans browser cookies and storage for privacy risks
"""
import sqlite3
from pathlib import Path
import json
import sys
import os
import shutil
import tempfile
import time

COOKIE_PATHS = [
    Path.home() / 'AppData/Local/Google/Chrome/User Data/Default/Network/Cookies',
    Path.home() / 'AppData/Local/Google/Chrome/User Data/Default/Cookies',
    Path.home() / 'AppData/Local/Microsoft/Edge/User Data/Default/Network/Cookies',
    Path.home() / 'AppData/Local/Microsoft/Edge/User Data/Default/Cookies',
]

BROWSER_PROCESSES = ['chrome.exe', 'msedge.exe', 'chromium.exe', 'brave.exe']

def find_cookie_path():
    for p in COOKIE_PATHS:
        if p.exists():
            return p
    return None

def kill_browsers():
    """Kill Chrome/Edge processes so the cookie DB is released."""
    import subprocess
    killed = []
    for proc in BROWSER_PROCESSES:
        r = subprocess.run(
            ['taskkill', '/F', '/IM', proc, '/T'],
            capture_output=True
        )
        if r.returncode == 0:
            killed.append(proc.replace('.exe', ''))
    if killed:
        time.sleep(1.5)   # wait for file handles to be released
    return killed

def browsers_running():
    """Return list of browser process names currently running."""
    import subprocess
    running = []
    for proc in BROWSER_PROCESSES:
        r = subprocess.run(
            ['tasklist', '/FI', f'IMAGENAME eq {proc}', '/NH'],
            capture_output=True
        )
        if proc.lower() in r.stdout.decode(errors='replace').lower():
            running.append(proc.replace('.exe', ''))
    return running

def open_cookie_db_readonly(cookie_path):
    """
    Open the cookie DB safely even while the browser is running.
    Uses VSS (Volume Shadow Copy) on Windows to read locked files.
    Falls back to plain copy when browser is closed.
    """
    import subprocess

    # ── Strategy 1: VSS Shadow Copy (works with browser open) ────────────
    # Creates a point-in-time snapshot of the volume, reads from there
    try:
        tmp_dir = tempfile.mkdtemp()
        tmp     = os.path.join(tmp_dir, 'cookies_scan.db')
        drive   = str(cookie_path)[:2]   # e.g. "C:"

        # PowerShell VSS one-liner: create shadow, copy file, delete shadow
        ps_script = f"""
$shadow = (Get-WmiObject -List Win32_ShadowCopy).Create('{drive}\\\\', 'ClientAccessible')
$id = $shadow.ShadowID
$sc = Get-WmiObject Win32_ShadowCopy | Where-Object {{ $_.ID -eq $id }}
$src = $sc.DeviceName + '{str(cookie_path)[2:].replace(chr(92), chr(92)+chr(92))}'
Copy-Item -LiteralPath $src -Destination '{tmp}' -Force
$sc.Delete()
"""
        result = subprocess.run(
            ['powershell', '-NoProfile', '-NonInteractive',
             '-ExecutionPolicy', 'Bypass', '-Command', ps_script],
            capture_output=True, timeout=30
        )
        if os.path.exists(tmp) and os.path.getsize(tmp) > 0:
            conn = sqlite3.connect(tmp, timeout=3)
            conn.execute("SELECT COUNT(*) FROM cookies")
            return conn, tmp_dir
        if tmp_dir:
            try: shutil.rmtree(tmp_dir)
            except: pass
    except Exception:
        pass

    # ── Strategy 2: plain copy (works when browser is closed) ────────────
    try:
        tmp_dir = tempfile.mkdtemp()
        tmp = os.path.join(tmp_dir, 'cookies_scan.db')
        for ext in ('', '-wal', '-shm', '-journal'):
            src = str(cookie_path) + ext
            dst = tmp + ext
            if os.path.exists(src):
                shutil.copy2(src, dst)
        conn = sqlite3.connect(tmp, timeout=3)
        conn.execute("SELECT COUNT(*) FROM cookies")
        return conn, tmp_dir
    except Exception:
        if 'tmp_dir' in locals():
            try: shutil.rmtree(tmp_dir)
            except: pass

    raise PermissionError(
        "Cannot read cookie database while Chrome/Edge is running. "
        "Please close all Chrome and Edge windows, then scan again."
    )


def get_chrome_cookies():
    """Extract cookies from Chrome/Edge database"""
    cookie_path = find_cookie_path()
    if not cookie_path:
        raise FileNotFoundError(
            "No browser cookie database found. "
            "Make sure Chrome or Edge is installed."
        )

    conn, tmp_dir = open_cookie_db_readonly(cookie_path)
    try:
        cursor = conn.cursor()

        # Verify table exists
        cursor.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='cookies'"
        )
        if not cursor.fetchone():
            raise ValueError("Invalid cookie database format")

        cursor.execute("""
            SELECT host_key, name, value, path, expires_utc, is_secure, is_httponly
            FROM cookies
            LIMIT 2000
        """)

        cookies = []
        for row in cursor.fetchall():
            cookies.append({
                'domain':   row[0] or '',
                'name':     row[1] or '',
                'value':    (row[2][:100] if row[2] else ''),
                'path':     row[3] or '/',
                'expires':  row[4] or 0,
                'secure':   bool(row[5]),
                'httponly': bool(row[6])
            })
        return cookies
    finally:
        try: conn.close()
        except: pass
        if tmp_dir:
            try: shutil.rmtree(tmp_dir)
            except: pass

TRACKING_PATTERNS = [
    '_ga', '_gid', '_gat', 'fbp', 'fr', '_fbp',
    'doubleclick', 'analytics', 'google-analytics',
    '__utm', '_gcl', 'IDE', 'test_cookie'
]

TRACKING_DOMAINS = [
    'doubleclick.net', 'google-analytics.com', 'googletagmanager.com',
    'facebook.com', 'facebook.net', 'connect.facebook.net',
    'ads.', 'adservice.', 'advertising.', 'tracker.'
]

def classify_cookie(cookie):
    """Classify cookie by privacy risk"""
    risk = 'low'
    reasons = []
    category = 'functional'
    
    domain = cookie['domain'].lower()
    name = cookie['name'].lower()
    value = cookie['value'].lower()
    
    # Check for tracking cookies
    is_tracking = False
    for pattern in TRACKING_PATTERNS:
        if pattern in name:
            is_tracking = True
            break
    
    for tracker_domain in TRACKING_DOMAINS:
        if tracker_domain in domain:
            is_tracking = True
            break
    
    if is_tracking:
        risk = 'high'
        reasons.append('Tracking/Analytics cookie')
        category = 'tracking'
    
    # Check for authentication/session cookies
    if any(keyword in name for keyword in ['token', 'session', 'auth', 'login', 'jwt']):
        risk = 'critical'
        reasons.append('Contains authentication data')
        category = 'authentication'
    
    # Check for long-lived cookies (>1 year)
    if cookie['expires'] > 0:
        # Convert Chrome timestamp to seconds
        expires_seconds = cookie['expires'] / 1000000
        import time
        if expires_seconds > time.time() + (365 * 24 * 60 * 60):
            if risk == 'low':
                risk = 'medium'
            reasons.append('Long-lived cookie (>1 year)')
    
    # Check for insecure cookies
    if not cookie['secure'] and risk != 'low':
        reasons.append('Not transmitted over HTTPS only')
    
    # Third-party cookie detection
    if domain.startswith('.'):
        reasons.append('Third-party cookie')
    
    return {
        **cookie,
        'risk': risk,
        'reasons': reasons,
        'category': category
    }

def scan_and_classify(auto_kill=False):
    """Scan browser and classify all cookies"""
    try:
        # Auto-kill browsers if requested or if lock detected
        if auto_kill:
            kill_browsers()

        cookies = get_chrome_cookies()

        if not cookies:
            return {
                'success': True,
                'cookies': [],
                'stats': {
                    'total': 0, 'critical': 0, 'high': 0,
                    'medium': 0, 'low': 0, 'tracking': 0, 'authentication': 0
                },
                'message': 'No cookies found'
            }

        classified = [classify_cookie(c) for c in cookies]

        stats = {
            'total':          len(classified),
            'critical':       len([c for c in classified if c['risk'] == 'critical']),
            'high':           len([c for c in classified if c['risk'] == 'high']),
            'medium':         len([c for c in classified if c['risk'] == 'medium']),
            'low':            len([c for c in classified if c['risk'] == 'low']),
            'tracking':       len([c for c in classified if c['category'] == 'tracking']),
            'authentication': len([c for c in classified if c['category'] == 'authentication'])
        }

        return {'success': True, 'cookies': classified, 'stats': stats}

    except PermissionError:
        # First attempt failed — try killing browsers and retry once
        if not auto_kill:
            running = browsers_running()
            if running:
                kill_browsers()
                return scan_and_classify(auto_kill=True)
            # Browsers not detected but still locked — return clear error
            return {
                'success': False,
                'error': 'Cookie database is locked. Close all Chrome/Edge windows and try again.',
                'browsers_running': [],
                'cookies': [],
                'stats': {'total': 0, 'critical': 0, 'high': 0,
                          'medium': 0, 'low': 0, 'tracking': 0, 'authentication': 0}
            }
        return {
            'success': False,
            'error': 'Cookie database is still locked after closing browsers. Please wait a moment and try again.',
            'cookies': [],
            'stats': {'total': 0, 'critical': 0, 'high': 0,
                      'medium': 0, 'low': 0, 'tracking': 0, 'authentication': 0}
        }
    except (FileNotFoundError, ValueError) as e:
        return {
            'success': False, 'error': str(e), 'cookies': [],
            'stats': {'total': 0, 'critical': 0, 'high': 0,
                      'medium': 0, 'low': 0, 'tracking': 0, 'authentication': 0}
        }
    except Exception as e:
        return {
            'success': False, 'error': f"Unexpected error: {str(e)}", 'cookies': [],
            'stats': {'total': 0, 'critical': 0, 'high': 0,
                      'medium': 0, 'low': 0, 'tracking': 0, 'authentication': 0}
        }

def clear_tracking_cookies():
    """Delete tracking cookies from browser database"""
    try:
        cookie_path = find_cookie_path()
        if not cookie_path:
            raise FileNotFoundError("No browser cookie database found.")

        try:
            conn = sqlite3.connect(str(cookie_path), timeout=5)
        except sqlite3.OperationalError:
            raise PermissionError("Cannot access cookie database. Close Chrome/Edge and try again.")

        cursor = conn.cursor()

        tracking_conditions = []
        for pattern in TRACKING_PATTERNS:
            tracking_conditions.append(f"name LIKE '%{pattern}%'")
        for domain in TRACKING_DOMAINS:
            tracking_conditions.append(f"host_key LIKE '%{domain}%'")

        where_clause = ' OR '.join(tracking_conditions)
        cursor.execute(f"DELETE FROM cookies WHERE {where_clause}")
        deleted = cursor.rowcount

        conn.commit()
        conn.close()

        return {
            'success': True,
            'deleted': deleted,
            'message': f'Deleted {deleted} tracking cookies'
        }

    except (FileNotFoundError, PermissionError) as e:
        return {'success': False, 'error': str(e)}
    except Exception as e:
        return {'success': False, 'error': f"Failed to clear cookies: {str(e)}"}


def clear_all_cookies():
    """Delete ALL cookies from browser database"""
    try:
        cookie_path = find_cookie_path()
        if not cookie_path:
            raise FileNotFoundError("No browser cookie database found.")

        try:
            conn = sqlite3.connect(str(cookie_path), timeout=5)
        except sqlite3.OperationalError:
            raise PermissionError("Cannot access cookie database. Close Chrome/Edge and try again.")

        cursor = conn.cursor()
        cursor.execute("SELECT COUNT(*) FROM cookies")
        total = cursor.fetchone()[0]
        cursor.execute("DELETE FROM cookies")
        deleted = cursor.rowcount
        conn.commit()
        conn.close()

        return {
            'success': True,
            'deleted': deleted,
            'total': total,
            'message': f'Deleted all {deleted} cookies'
        }

    except (FileNotFoundError, PermissionError) as e:
        return {'success': False, 'error': str(e)}
    except Exception as e:
        return {'success': False, 'error': f"Failed to clear all cookies: {str(e)}"}

if __name__ == '__main__':
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument('--clear', action='store_true', help='Clear tracking cookies')
    parser.add_argument('--clear-all', action='store_true', help='Clear ALL cookies')
    parser.add_argument('--kill-browsers', action='store_true', help='Kill browsers before scanning')
    args = parser.parse_args()
    
    if args.clear_all:
        result = clear_all_cookies()
    elif args.clear:
        result = clear_tracking_cookies()
    else:
        result = scan_and_classify(auto_kill=args.kill_browsers)
    
    print(json.dumps(result, indent=2))
