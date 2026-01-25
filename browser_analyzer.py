#!/usr/bin/env python3
"""
Browser Privacy Analyzer - Scans browser cookies and storage for privacy risks
"""
import sqlite3
from pathlib import Path
import json
import sys
import os

def get_chrome_cookies():
    """Extract cookies from Chrome database"""
    try:
        # Try multiple Chrome paths
        possible_paths = [
            Path.home() / 'AppData/Local/Google/Chrome/User Data/Default/Cookies',
            Path.home() / 'AppData/Local/Google/Chrome/User Data/Default/Network/Cookies',
            Path.home() / 'AppData/Local/Microsoft/Edge/User Data/Default/Cookies',
        ]
        
        cookie_path = None
        for p in possible_paths:
            if p.exists():
                cookie_path = p
                break
        
        if not cookie_path:
            return []
        
        # Copy database to avoid lock issues
        import shutil
        temp_path = 'temp_cookies.db'
        shutil.copy2(cookie_path, temp_path)
        
        conn = sqlite3.connect(temp_path)
        cursor = conn.cursor()
        
        cursor.execute("""
            SELECT host_key, name, value, path, expires_utc, is_secure, is_httponly
            FROM cookies
            LIMIT 1000
        """)
        
        cookies = []
        for row in cursor.fetchall():
            cookies.append({
                'domain': row[0],
                'name': row[1],
                'value': row[2][:100] if row[2] else '',  # Truncate value
                'path': row[3],
                'expires': row[4],
                'secure': bool(row[5]),
                'httponly': bool(row[6])
            })
        
        conn.close()
        
        # Cleanup
        try:
            os.remove(temp_path)
        except:
            pass
        
        return cookies
    
    except Exception as e:
        print(f"Error reading cookies: {e}", file=sys.stderr)
        return []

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

def scan_and_classify():
    """Scan browser and classify all cookies"""
    cookies = get_chrome_cookies()
    classified = [classify_cookie(c) for c in cookies]
    
    # Generate summary statistics
    stats = {
        'total': len(classified),
        'critical': len([c for c in classified if c['risk'] == 'critical']),
        'high': len([c for c in classified if c['risk'] == 'high']),
        'medium': len([c for c in classified if c['risk'] == 'medium']),
        'low': len([c for c in classified if c['risk'] == 'low']),
        'tracking': len([c for c in classified if c['category'] == 'tracking']),
        'authentication': len([c for c in classified if c['category'] == 'authentication'])
    }
    
    return {
        'success': True,
        'cookies': classified,
        'stats': stats
    }

def generate_mock_cookies():
    """Generate realistic mock cookies for demo"""
    import time
    now = int(time.time() * 1000000)
    year = 365 * 24 * 60 * 60 * 1000000
    
    mock_cookies = [
        # Tracking cookies
        {'domain': '.google-analytics.com', 'name': '_ga', 'value': 'GA1.2.123456789.1234567890', 'path': '/', 'expires': now + 2*year, 'secure': True, 'httponly': False},
        {'domain': '.doubleclick.net', 'name': 'IDE', 'value': 'AHWqTUmXXXXXXXXXXXXXXXXXXXXXXXXX', 'path': '/', 'expires': now + 2*year, 'secure': True, 'httponly': False},
        {'domain': '.facebook.com', 'name': 'fr', 'value': '0abcdefghijklmnop.ABCDEFG.Ts.Ifq', 'path': '/', 'expires': now + year, 'secure': True, 'httponly': True},
        {'domain': '.facebook.com', 'name': '_fbp', 'value': 'fb.1.1234567890123.1234567890', 'path': '/', 'expires': now + year, 'secure': True, 'httponly': False},
        
        # Authentication cookies
        {'domain': 'github.com', 'name': 'user_session', 'value': 'abcdef1234567890abcdef1234567890', 'path': '/', 'expires': now + 30*24*60*60*1000000, 'secure': True, 'httponly': True},
        {'domain': 'mail.google.com', 'name': 'SID', 'value': 'DQAAAMgAAABbbbbbbbbbbbbbbbbbbbb', 'path': '/', 'expires': now + 2*year, 'secure': True, 'httponly': False},
        {'domain': '.amazon.com', 'name': 'session-token', 'value': 'abcdefghijklmnopqrstuvwxyz123456', 'path': '/', 'expires': now + year, 'secure': True, 'httponly': True},
        
        # Functional cookies
        {'domain': 'stackoverflow.com', 'name': 'prov', 'value': '12345678-1234-1234-1234-123456789012', 'path': '/', 'expires': now + 10*year, 'secure': True, 'httponly': False},
        {'domain': '.youtube.com', 'name': 'PREF', 'value': 'f1=50000000&f6=40000000', 'path': '/', 'expires': now + 2*year, 'secure': True, 'httponly': False},
        {'domain': 'reddit.com', 'name': 'reddit_session', 'value': '1234567890abcdefghijklmnopqrstuv', 'path': '/', 'expires': now + 2*year, 'secure': True, 'httponly': True},
        
        # More tracking
        {'domain': '.googletagmanager.com', 'name': '_gid', 'value': 'GA1.2.987654321.1234567890', 'path': '/', 'expires': now + 24*60*60*1000000, 'secure': True, 'httponly': False},
        {'domain': '.ads.linkedin.com', 'name': 'lang', 'value': 'v=2&lang=en-us', 'path': '/', 'expires': now + year, 'secure': True, 'httponly': False},
    ]
    
    return mock_cookies

if __name__ == '__main__':
    import sys
    
    # Check if --mock flag is provided
    use_mock = '--mock' in sys.argv or len(sys.argv) == 1
    
    if use_mock:
        cookies = generate_mock_cookies()
        classified = [classify_cookie(c) for c in cookies]
        stats = {
            'total': len(classified),
            'critical': len([c for c in classified if c['risk'] == 'critical']),
            'high': len([c for c in classified if c['risk'] == 'high']),
            'medium': len([c for c in classified if c['risk'] == 'medium']),
            'low': len([c for c in classified if c['risk'] == 'low']),
            'tracking': len([c for c in classified if c['category'] == 'tracking']),
            'authentication': len([c for c in classified if c['category'] == 'authentication'])
        }
        result = {'success': True, 'cookies': classified, 'stats': stats, 'source': 'mock'}
    else:
        result = scan_and_classify()
    
    print(json.dumps(result, indent=2))
