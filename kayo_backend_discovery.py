#!/usr/bin/env python3
"""
KAYO Backend Discovery
Given a frontend URL, automatically discovers the backend API URL by:
1. Fetching the HTML to find JS bundle URLs
2. Scanning JS bundles for hardcoded API URLs (Render, Railway, Heroku, Fly, etc.)
3. Probing discovered URLs to confirm they're live backends
4. Returning the backend URL for further scanning/stress testing
"""
import sys
import json
import re
import argparse
import urllib.request
import urllib.error

CLOUD_PATTERNS = [
    r'https?://[a-zA-Z0-9\-]+\.onrender\.com[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.railway\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.herokuapp\.com[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.fly\.dev[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.up\.railway\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.cyclic\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.koyeb\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.adaptable\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.glitch\.me[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.vercel\.app/api[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.netlify\.app/api[^\s"\'<>]{0,100}',
    # Supabase
    r'https?://[a-zA-Z0-9]+\.supabase\.co[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9]+\.supabase\.in[^\s"\'<>]{0,100}',
    # PocketBase, Appwrite, Neon, PlanetScale
    r'https?://[a-zA-Z0-9\-]+\.pockethost\.io[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.appwrite\.io[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.neon\.tech[^\s"\'<>]{0,100}',
    # AWS/GCP/Azure app services
    r'https?://[a-zA-Z0-9\-]+\.run\.app[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.azurewebsites\.net[^\s"\'<>]{0,100}',
    r'https?://[a-zA-Z0-9\-]+\.elasticbeanstalk\.com[^\s"\'<>]{0,100}',
    # Generic API subdomain patterns
    r'https?://api\.[a-zA-Z0-9\-]+\.[a-z]{2,6}[^\s"\'<>]{0,60}',
    r'https?://backend\.[a-zA-Z0-9\-]+\.[a-z]{2,6}[^\s"\'<>]{0,60}',
    r'https?://server\.[a-zA-Z0-9\-]+\.[a-z]{2,6}[^\s"\'<>]{0,60}',
]

ENV_VAR_PATTERNS = [
    r'VITE_[A-Z_]*(?:API|BACKEND|SERVER|URL)[A-Z_]*["\s]*[:=]["\s]*["\']?(https?://[^\s"\'<>]{5,100})',
    r'REACT_APP_[A-Z_]*(?:API|BACKEND|SERVER|URL)[A-Z_]*["\s]*[:=]["\s]*["\']?(https?://[^\s"\'<>]{5,100})',
    r'(?:API_URL|BACKEND_URL|SERVER_URL|BASE_URL)["\s]*[:=]["\s]*["\']?(https?://[^\s"\'<>]{5,100})',
    r'baseURL["\s]*:["\s]*["\']?(https?://[^\s"\'<>]{5,100})',
    r'apiUrl["\s]*:["\s]*["\']?(https?://[^\s"\'<>]{5,100})',
]


def fetch(url, timeout=10, max_bytes=500000):
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "KAYO-Discovery/1.0"})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.read(max_bytes).decode("utf-8", "ignore"), r.status
    except urllib.error.HTTPError as e:
        return "", e.code
    except Exception:
        return "", 0


def get_js_bundles(html, base_url):
    """Extract JS bundle URLs from HTML."""
    bundles = []
    for match in re.finditer(r'src=["\']([^"\']+\.js)["\']', html):
        src = match.group(1)
        if src.startswith("http"):
            bundles.append(src)
        elif src.startswith("/"):
            parsed = re.match(r'(https?://[^/]+)', base_url)
            if parsed:
                bundles.append(parsed.group(1) + src)
    return bundles[:10]  # cap at 10 bundles


def scan_for_backends(content):
    """Scan JS/HTML content for backend API URLs."""
    found = set()

    # Cloud provider patterns
    for pattern in CLOUD_PATTERNS:
        for match in re.finditer(pattern, content):
            url = match.group(0).rstrip('",\'\\')
            # Extract just the base URL (no path beyond /api)
            base = re.match(r'(https?://[^/]+(?:/api)?)', url)
            if base:
                found.add(base.group(1))

    # Environment variable patterns
    for pattern in ENV_VAR_PATTERNS:
        for match in re.finditer(pattern, content, re.IGNORECASE):
            url = match.group(1).rstrip('",\'\\')
            base = re.match(r'(https?://[^/]+(?:/api)?)', url)
            if base:
                found.add(base.group(1))

    return found


def probe_backend(url, timeout=10):
    """Check if a URL is a live backend (returns JSON or has API indicators)."""
    # Also try the base URL without path
    from urllib.parse import urlparse
    parsed = urlparse(url)
    base_only = f"{parsed.scheme}://{parsed.netloc}"
    urls_to_try = list(dict.fromkeys([url, base_only]))  # deduplicate, preserve order

    for try_url in urls_to_try:
        content, status = fetch(try_url, timeout=timeout, max_bytes=2000)

        # Any response (including 404) means the server exists
        if status == 0:
            continue

        # Check for JSON response (API indicator)
        is_json = content.strip().startswith("{") or content.strip().startswith("[")
        # Check for OpenAPI spec
        has_openapi = "openapi" in content.lower() or "swagger" in content.lower()
        # Check for common API response patterns
        has_api_patterns = any(p in content.lower() for p in [
            '"status"', '"message"', '"data"', '"error"', '"success"',
            '"version"', '"api"', '"endpoints"'
        ])
        # 404 from a real server (not a CDN/SPA catch-all) is still a backend
        is_real_server = status in [200, 201, 400, 401, 403, 404, 405, 422, 500]
        is_html_spa = content.strip().lower().startswith("<!doctype") or "<html" in content[:200].lower()

        is_backend = (is_json or has_openapi or has_api_patterns) or (is_real_server and not is_html_spa)
        if is_backend:
            return True, {
                "url": base_only,  # always return base URL, not /api path
                "status": status,
                "is_json": is_json,
                "has_openapi": has_openapi,
                "response_preview": content[:200]
            }

    return False, None


def discover(frontend_url, timeout=10):
    if not frontend_url.startswith("http"):
        frontend_url = "https://" + frontend_url

    print(json.dumps({"step": "fetching_frontend", "url": frontend_url}), flush=True)

    html, status = fetch(frontend_url, timeout=timeout)
    if not html:
        print(json.dumps({"success": False, "error": f"Could not fetch frontend ({status})"}), flush=True)
        return

    candidates = set()

    # Scan HTML directly
    candidates.update(scan_for_backends(html))

    # Scan JS bundles
    bundles = get_js_bundles(html, frontend_url)
    print(json.dumps({"step": "scanning_bundles", "count": len(bundles)}), flush=True)

    for bundle_url in bundles:
        content, _ = fetch(bundle_url, timeout=timeout, max_bytes=500000)
        if content:
            candidates.update(scan_for_backends(content))

    # Filter out the frontend URL itself AND known third-party services
    THIRD_PARTY = [
        "emailjs.com", "stripe.com", "paypal.com", "googleapis.com",
        "cloudflare.com", "sentry.io", "mixpanel.com", "segment.com",
        "intercom.io", "hubspot.com", "analytics.google.com",
        "fonts.googleapis.com", "cdn.jsdelivr.net", "unpkg.com",
        "cdnjs.cloudflare.com", "twilio.com", "sendgrid.com",
        "auth0.com", "firebase.com", "firebaseapp.com",
    ]
    parsed_frontend = re.match(r'https?://[^/]+', frontend_url)
    frontend_host = parsed_frontend.group(0) if parsed_frontend else ""
    candidates = {
        c for c in candidates
        if not c.startswith(frontend_host)
        and not any(tp in c for tp in THIRD_PARTY)
    }

    print(json.dumps({"step": "probing_candidates", "count": len(candidates)}), flush=True)

    # Probe each candidate
    confirmed = []
    for url in candidates:
        is_backend, info = probe_backend(url, timeout=timeout)
        if is_backend:
            confirmed.append(info)
            print(json.dumps({"found": True, "url": url, "status": info["status"]}), flush=True)
        else:
            print(json.dumps({"found": False, "url": url}), flush=True)

    result = {
        "success": True,
        "frontend_url": frontend_url,
        "backends_found": len(confirmed),
        "backends": confirmed,
        "all_candidates": list(candidates)
    }

    print(json.dumps({"result": result}), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", required=True, help="Frontend URL to scan")
    parser.add_argument("--timeout", type=int, default=10)
    args = parser.parse_args()
    discover(args.url, args.timeout)
