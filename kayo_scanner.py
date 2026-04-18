"""
KAYO Scanner - Mode 1: Observe Existing Website
Kernel Aware Yielding Orchestrator

Checks:
  Core:    Sensitive files, admin exposure, missing headers, error leakage,
           credential leakage, broken auth, open redirects, server disclosure
  Port:    15 common ports (DB, SSH, dev servers)
  SSL:     Certificate expiry, weak ciphers, self-signed, HTTP->HTTPS redirect
  DNS:     SPF/DMARC records, subdomain enumeration
  Rate:    Rate limit testing on /login (20 rapid requests)
  CORS:    Wildcard and origin-reflection checks
  Cookie:  Secure, HttpOnly, SameSite flag audit
  Methods: TRACE, DELETE, OPTIONS audit
  Sniff:   X-Content-Type-Options nosniff check
"""

import sys
import json
import argparse
import requests
import socket
import ssl
import time
import re
import threading
from urllib.parse import urljoin, urlparse
from datetime import datetime, timezone

requests.packages.urllib3.disable_warnings()

# ── Constants ──────────────────────────────────────────────────────────────────

SENSITIVE_HEADERS = [
    # x-content-type-options handled separately by check_content_type_sniffing
    # to avoid duplicate findings
    "x-frame-options",
    "strict-transport-security",
    "content-security-policy",
]

AUTH_PATTERNS = [
    r"(password|passwd|pwd|secret|token|api_key|apikey)\s*[:=]\s*\S+",
]

ERROR_PATTERNS = [
    r"stack trace", r"traceback", r"exception in thread",
    r"sql syntax", r"mysql_fetch", r"ORA-\d+",
    r"syntax error", r"undefined variable",
]

COMMON_PORTS = [
    (21, "FTP"), (22, "SSH"), (23, "Telnet"), (25, "SMTP"),
    # 80 and 443 intentionally excluded — standard web ports, not vulnerabilities
    (3000, "Node/Dev"),
    (3306, "MySQL"), (5000, "Flask/Dev"), (5432, "PostgreSQL"),
    (6379, "Redis"), (8080, "HTTP-Alt"), (8443, "HTTPS-Alt"),
    (27017, "MongoDB"), (9200, "Elasticsearch"),
]

# Domains that are infrastructure/CDN — SPF/DMARC checks are irrelevant on these
CDN_DOMAINS = [
    "cloudfront.net", "amazonaws.com", "azurewebsites.net", "azurefd.net",
    "cloudflare.net", "fastly.net", "akamaiedge.net", "akamaized.net",
    "googleusercontent.com", "appspot.com", "run.app", "web.app",
    "vercel.app", "netlify.app", "pages.dev", "github.io", "herokuapp.com",
    "railway.app", "render.com", "fly.dev",
]

def is_cdn_domain(host):
    return any(host.endswith(cdn) for cdn in CDN_DOMAINS)

COMMON_SUBDOMAINS = [
    "api", "admin", "dev", "staging", "test", "mail",
    "ftp", "vpn", "portal", "dashboard", "app", "beta",
]


# ── OpenAPI Parser ─────────────────────────────────────────────────────────────

def fetch_spec(spec_url, base_url, timeout=10):
    candidates = []
    if spec_url:
        candidates.append(spec_url)
    for p in ["/openapi.json", "/swagger.json", "/api-docs",
              "/swagger/v1/swagger.json", "/v1/openapi.json",
              "/docs/openapi.json", "/api/openapi.json"]:
        candidates.append(urljoin(base_url.rstrip("/") + "/", p.lstrip("/")))
    for url in candidates:
        try:
            r = requests.get(url, timeout=timeout, verify=False)
            if r.status_code == 200:
                ct = r.headers.get("content-type", "")
                if "json" in ct or "yaml" in ct or url.endswith(".json"):
                    try:
                        return r.json(), url
                    except Exception:
                        pass
        except Exception:
            continue
    return None, None


def extract_endpoints(spec, base_url):
    endpoints = []
    if not spec:
        return endpoints
    servers = spec.get("servers", [])
    server_url = servers[0].get("url", base_url) if servers else base_url
    if server_url.startswith("/"):
        server_url = base_url.rstrip("/") + server_url
    for path, methods in spec.get("paths", {}).items():
        for method, details in methods.items():
            if method.lower() not in ["get", "post", "put", "delete", "patch"]:
                continue
            full_url = re.sub(r"\{[^}]+\}", "1", server_url.rstrip("/") + path)
            endpoints.append({
                "method": method.upper(), "url": full_url, "path": path,
                "summary": details.get("summary", ""),
                "requires_auth": "security" in details or "security" in spec,
                "params": list(details.get("parameters", [])),
            })
    return endpoints


def infer_endpoints(base_url):
    common = [
        ("GET", "/"), ("GET", "/api"), ("GET", "/api/v1"),
        ("GET", "/health"), ("GET", "/status"), ("GET", "/users"),
        ("GET", "/admin"), ("GET", "/login"), ("POST", "/login"),
        ("GET", "/api/users"), ("GET", "/api/auth"),
        ("POST", "/api/auth/login"), ("GET", "/robots.txt"),
        ("GET", "/.env"), ("GET", "/config"), ("GET", "/api/config"),
    ]
    return [
        {"method": m, "url": base_url.rstrip("/") + p, "path": p,
         "summary": "", "requires_auth": False, "params": []}
        for m, p in common
    ]


# ── Traffic Simulation ─────────────────────────────────────────────────────────

def simulate_traffic(endpoints, timeout=8):
    results = []
    session = requests.Session()
    session.headers.update({
        "User-Agent": "KAYO-Security-Scanner/1.0",
        "Accept": "application/json, text/html, */*",
    })
    for ep in endpoints:
        result = {
            "method": ep["method"], "url": ep["url"],
            "path": ep.get("path", ""), "requires_auth": ep.get("requires_auth", False),
            "status_code": None, "latency_ms": None,
            "response_headers": {}, "response_body": "",
            "cookies": [], "error": None,
        }
        try:
            start = time.time()
            r = session.request(ep["method"], ep["url"], timeout=timeout,
                                verify=False, allow_redirects=True)
            result["latency_ms"] = round((time.time() - start) * 1000)
            result["status_code"] = r.status_code
            result["response_headers"] = dict(r.headers)
            result["response_body"] = r.text[:2000]
            result["cookies"] = [
                {
                    "name": c.name,
                    "secure": c.secure,
                    "httponly": "httponly" in str(c).lower(),
                    "samesite": c.get_nonstandard_attr("SameSite") if hasattr(c, "get_nonstandard_attr") else None,
                }
                for c in r.cookies
            ]
        except requests.exceptions.ConnectionError:
            result["error"] = "connection_refused"
        except requests.exceptions.Timeout:
            result["error"] = "timeout"
        except Exception as e:
            result["error"] = str(e)
        results.append(result)
        print(json.dumps({"progress": True, "url": ep["url"],
                          "status": result["status_code"]}), flush=True)
    return results


# ── Module 1: Port Scanner ─────────────────────────────────────────────────────

def scan_ports(host, timeout=2):
    findings = []
    open_ports = []

    def check(port, service):
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            s.settimeout(timeout)
            if s.connect_ex((host, port)) == 0:
                open_ports.append((port, service))
            s.close()
        except Exception:
            pass

    threads = [threading.Thread(target=check, args=(p, s)) for p, s in COMMON_PORTS]
    for t in threads: t.start()
    for t in threads: t.join()

    db_services = {"MySQL", "PostgreSQL", "Redis", "MongoDB", "Elasticsearch"}
    for port, service in open_ports:
        if service in db_services or service == "Telnet":
            sev = "critical"
        elif service == "SSH":
            sev = "high"
        elif service in ("Node/Dev", "Flask/Dev", "HTTP-Alt"):
            sev = "medium"
        else:
            sev = "low"
        findings.append({
            "severity": sev,
            "endpoint": f"{host}:{port}",
            "type": "Open Port",
            "description": f"Port {port} ({service}) is open and reachable from the internet.",
            "fix": f"Firewall port {port} ({service}) if not required publicly. Database and cache ports should never be internet-facing.",
        })
    return findings


# ── Module 2: SSL/TLS Analysis ─────────────────────────────────────────────────

def check_ssl(host, timeout=8):
    findings = []
    try:
        ctx = ssl.create_default_context()
        with ctx.wrap_socket(socket.socket(), server_hostname=host) as s:
            s.settimeout(timeout)
            s.connect((host, 443))
            cert = s.getpeercert()
            cipher = s.cipher()

            expire_str = cert.get("notAfter", "")
            if expire_str:
                expire_dt = datetime.strptime(expire_str, "%b %d %H:%M:%S %Y %Z").replace(tzinfo=timezone.utc)
                days_left = (expire_dt - datetime.now(timezone.utc)).days
                if days_left < 0:
                    findings.append({
                        "severity": "critical", "endpoint": host,
                        "type": "SSL Certificate Expired",
                        "description": f"SSL certificate expired {abs(days_left)} days ago.",
                        "fix": "Renew the SSL certificate immediately. Use Let's Encrypt for free auto-renewal.",
                    })
                elif days_left < 30:
                    findings.append({
                        "severity": "high", "endpoint": host,
                        "type": "SSL Certificate Expiring Soon",
                        "description": f"SSL certificate expires in {days_left} days.",
                        "fix": "Renew the SSL certificate. Set up auto-renewal with certbot.",
                    })

            if cipher:
                cipher_name = cipher[0] or ""
                if any(w in cipher_name.upper() for w in ["RC4", "DES", "3DES", "NULL", "EXPORT", "MD5"]):
                    findings.append({
                        "severity": "high", "endpoint": host,
                        "type": "Weak SSL Cipher",
                        "description": f"Weak cipher suite in use: {cipher_name}",
                        "fix": "Configure server to use only TLS 1.2+ with strong ciphers (AES-GCM, ChaCha20).",
                    })

    except ssl.SSLCertVerificationError:
        findings.append({
            "severity": "high", "endpoint": host,
            "type": "SSL Certificate Invalid",
            "description": "SSL certificate is self-signed or from an untrusted CA.",
            "fix": "Use a certificate from a trusted CA (e.g. Let's Encrypt).",
        })
    except ssl.SSLError as e:
        findings.append({
            "severity": "high", "endpoint": host,
            "type": "SSL/TLS Error",
            "description": f"SSL handshake failed: {str(e)}",
            "fix": "Ensure TLS 1.2 or 1.3 is enabled. Disable TLS 1.0 and 1.1.",
        })
    except Exception:
        pass

    try:
        r = requests.get(f"http://{host}", timeout=5, verify=False, allow_redirects=False)
        if r.status_code < 400 and "https" not in r.headers.get("location", "").lower():
            findings.append({
                "severity": "medium", "endpoint": host,
                "type": "HTTP Not Redirecting to HTTPS",
                "description": "Site accessible over plain HTTP without redirect to HTTPS.",
                "fix": "Add 301 redirect from HTTP to HTTPS. Enable HSTS header.",
            })
    except Exception:
        pass

    return findings


# ── Module 3: DNS Reconnaissance ──────────────────────────────────────────────

def check_dns(host, timeout=4):
    findings = []

    # Skip SPF/DMARC on CDN/infrastructure domains — they don't send email
    if is_cdn_domain(host):
        print(json.dumps({"progress": True, "url": host,
                          "status": f"Skipping SPF/DMARC — {host} is a CDN domain"}), flush=True)
    else:
        try:
            import subprocess
            result = subprocess.run(
                ["nslookup", "-type=TXT", host],
                capture_output=True, text=True, timeout=timeout
            )
            output = result.stdout.lower()
            if "v=spf1" not in output:
                findings.append({
                    "severity": "medium", "endpoint": host,
                    "type": "Missing SPF Record",
                    "description": "No SPF DNS record found. Domain is vulnerable to email spoofing.",
                    "fix": "Add SPF TXT record: 'v=spf1 include:yourmailprovider.com ~all'",
                })
            if "v=dmarc1" not in output:
                findings.append({
                    "severity": "medium", "endpoint": host,
                    "type": "Missing DMARC Record",
                    "description": "No DMARC record found. Attackers can spoof emails from your domain.",
                    "fix": "Add DMARC TXT record at _dmarc.yourdomain.com: 'v=DMARC1; p=reject;'",
                })
        except Exception:
            pass

    live_subs = []
    def check_sub(sub):
        fqdn = f"{sub}.{host}"
        try:
            socket.setdefaulttimeout(timeout)
            socket.gethostbyname(fqdn)
            # Verify it's not just a wildcard catch-all by checking HTTP response
            import urllib.request
            req = urllib.request.Request(f"https://{fqdn}", headers={"User-Agent": "KAYO/1.0"})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                body = r.read(200).decode("utf-8", "ignore")
                # Skip if it returns a generic "not found" or Vercel/CDN default page
                skip_phrases = ["vercel", "this domain", "not found", "no such app",
                                 "doesn't exist", "404", "coming soon"]
                if not any(p in body.lower() for p in skip_phrases):
                    live_subs.append(fqdn)
        except Exception:
            pass

    threads = [threading.Thread(target=check_sub, args=(s,)) for s in COMMON_SUBDOMAINS]
    for t in threads: t.start()
    for t in threads: t.join()

    for sub in live_subs:
        findings.append({
            "severity": "low", "endpoint": sub,
            "type": "Subdomain Discovered",
            "description": f"Subdomain {sub} resolves — may expose additional attack surface.",
            "fix": "Audit all subdomains. Remove unused ones. Ensure dev/staging are not publicly accessible.",
        })

    return findings


# ── Module 4: Rate Limit Testing ──────────────────────────────────────────────

def check_rate_limiting(base_url, timeout=5):
    findings = []
    test_url = base_url.rstrip("/") + "/login"
    responses = []
    try:
        session = requests.Session()
        for _ in range(20):
            try:
                r = session.post(test_url, json={"username": "test", "password": "test"},
                                 timeout=timeout, verify=False)
                responses.append(r.status_code)
            except Exception:
                break
        if responses and not any(c in responses for c in [429, 503, 403]):
            findings.append({
                "severity": "high", "endpoint": "/login",
                "type": "No Rate Limiting",
                "description": "Sent 20 rapid POST requests to /login with no 429 response. Brute force attacks are possible.",
                "fix": "Implement rate limiting. Return 429 after N failed attempts. Add CAPTCHA on login.",
            })
    except Exception:
        pass
    return findings


# ── Module 5: CORS Misconfiguration ───────────────────────────────────────────

def check_cors(base_url, timeout=6):
    findings = []
    try:
        r = requests.get(base_url, headers={"Origin": "https://evil.com"},
                         timeout=timeout, verify=False)
        acao = r.headers.get("access-control-allow-origin", "")
        acac = r.headers.get("access-control-allow-credentials", "")

        if acao == "*":
            findings.append({
                "severity": "medium", "endpoint": "/",
                "type": "CORS Wildcard",
                "description": "Access-Control-Allow-Origin: * allows any domain to make cross-origin requests.",
                "fix": "Replace wildcard with explicit allowed origins. Never use * with credentials.",
            })
        elif acao == "https://evil.com":
            sev = "critical" if acac.lower() == "true" else "high"
            findings.append({
                "severity": sev, "endpoint": "/",
                "type": "CORS Origin Reflection",
                "description": f"Server reflects arbitrary Origin header (ACAO: {acao}, ACAC: {acac}). Cross-origin requests with credentials possible.",
                "fix": "Validate Origin against a strict allowlist. Never reflect the Origin header directly.",
            })
    except Exception:
        pass
    return findings


# ── Module 6: Cookie Security Flags ───────────────────────────────────────────

def check_cookie_flags(traffic_results):
    findings = []
    seen = set()
    for r in traffic_results:
        for cookie in r.get("cookies", []):
            name = cookie.get("name", "unknown")
            if name in seen:
                continue
            seen.add(name)
            path = r.get("path", "/")
            if not cookie.get("secure"):
                findings.append({
                    "severity": "medium", "endpoint": path,
                    "type": "Cookie Missing Secure Flag",
                    "description": f"Cookie '{name}' lacks Secure flag — can be sent over HTTP.",
                    "fix": f"Set-Cookie: {name}=...; Secure",
                })
            if not cookie.get("httponly"):
                findings.append({
                    "severity": "medium", "endpoint": path,
                    "type": "Cookie Missing HttpOnly Flag",
                    "description": f"Cookie '{name}' lacks HttpOnly — accessible via JavaScript (XSS risk).",
                    "fix": f"Set-Cookie: {name}=...; HttpOnly",
                })
            if not cookie.get("samesite"):
                findings.append({
                    "severity": "low", "endpoint": path,
                    "type": "Cookie Missing SameSite Flag",
                    "description": f"Cookie '{name}' lacks SameSite — vulnerable to CSRF.",
                    "fix": f"Set-Cookie: {name}=...; SameSite=Strict",
                })
    return findings


# ── Module 7: HTTP Methods Audit ──────────────────────────────────────────────

def check_http_methods(base_url, timeout=6):
    findings = []
    for method in ["TRACE", "DELETE", "OPTIONS"]:
        try:
            r = requests.request(method, base_url, timeout=timeout, verify=False)
            # 405 = Method Not Allowed (correct), 403 = Forbidden (also blocked)
            # Only flag if server actually processes the request (2xx or 3xx)
            if method == "TRACE" and r.status_code < 400:
                findings.append({
                    "severity": "medium", "endpoint": "/",
                    "type": "TRACE Method Enabled",
                    "description": "HTTP TRACE enabled — allows Cross-Site Tracing (XST) to steal cookies.",
                    "fix": "Disable TRACE: 'TraceEnable Off' (Apache) or 'deny TRACE' (nginx).",
                })
            elif method == "DELETE" and r.status_code < 400:
                # Only flag 2xx/3xx — 403/405 means it's blocked
                findings.append({
                    "severity": "high", "endpoint": "/",
                    "type": "DELETE Method Allowed",
                    "description": f"HTTP DELETE returned {r.status_code} on root path — may allow unauthenticated deletion.",
                    "fix": "Restrict DELETE to authenticated, authorized users only.",
                })
            elif method == "OPTIONS" and r.status_code < 400:
                allowed = r.headers.get("allow", r.headers.get("Allow", ""))
                if allowed and "TRACE" in allowed.upper():
                    findings.append({
                        "severity": "low", "endpoint": "/",
                        "type": "HTTP Methods Disclosed",
                        "description": f"OPTIONS reveals TRACE in allowed methods: {allowed}",
                        "fix": "Remove TRACE from allowed methods list.",
                    })
        except Exception:
            pass
    return findings


def check_sql_injection(endpoints, timeout=6):
    """
    Test endpoints for SQL injection by sending payloads and detecting DB errors.
    """
    findings = []
    session = requests.Session()
    session.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    sql_payloads = [
        "' OR '1'='1",
        "' OR 1=1--",
        "1; DROP TABLE users--",
        "' UNION SELECT NULL--",
        "1' AND SLEEP(2)--",
        "'; WAITFOR DELAY '0:0:2'--",
    ]

    sql_error_patterns = [
        (r"you have an error in your sql syntax", "MySQL"),
        (r"warning: mysql_", "MySQL"),
        (r"ORA-\d{5}", "Oracle"),
        (r"pg_query\(\)|PostgreSQL.*ERROR|ERROR:.*syntax error", "PostgreSQL"),
        (r"microsoft.*ODBC.*SQL|ODBC SQL Server Driver", "MSSQL"),
        (r"sqlite.*error|SQLiteException", "SQLite"),
        (r"SQLSTATE\[", "PDO"),
        (r"Unclosed quotation mark|Incorrect syntax near", "MSSQL"),
        (r"MongoError.*\$where|MongoServerError", "MongoDB"),
    ]

    # Only test endpoints that likely accept user input
    test_eps = [ep for ep in endpoints if ep.get("method") in ["GET", "POST"]][:8]

    for ep in test_eps:
        for payload in sql_payloads[:3]:
            try:
                url = ep["url"]
                if ep["method"] == "GET":
                    sep = "&" if "?" in url else "?"
                    test_url = url + sep + f"id={requests.utils.quote(payload)}&q={requests.utils.quote(payload)}"
                    r = session.get(test_url, timeout=timeout, verify=False)
                else:
                    r = session.post(url, json={"id": payload, "query": payload, "search": payload},
                                     timeout=timeout, verify=False)

                body = r.text[:3000]
                for pattern, db_type in sql_error_patterns:
                    if re.search(pattern, body, re.IGNORECASE):
                        findings.append({
                            "severity": "critical",
                            "endpoint": ep.get("path", "/"),
                            "type": "SQL Injection",
                            "description": f"Endpoint reflects {db_type} SQL error when payload '{payload[:30]}' is sent. Database queries are not parameterized.",
                            "fix": "Use parameterized queries / prepared statements. Never concatenate user input into SQL strings. Use an ORM.",
                        })
                        break
            except Exception:
                pass

    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique


def check_api_auth_bypass(endpoints, timeout=6):
    """
    Test API authentication by comparing responses with/without auth tokens.
    Also tests common auth bypass techniques.
    """
    findings = []
    session = requests.Session()
    session.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    # Endpoints that should require auth
    sensitive_paths = ["/api/users", "/api/admin", "/api/profile", "/api/settings",
                       "/api/dashboard", "/api/data", "/api/orders", "/api/payments",
                       "/admin", "/dashboard", "/profile", "/settings"]

    auth_bypass_headers = [
        {"Authorization": "Bearer null"},
        {"Authorization": "Bearer undefined"},
        {"Authorization": "Bearer eyJhbGciOiJub25lIiwidHlwIjoiSldUIn0.eyJzdWIiOiIxMjM0NTY3ODkwIiwicm9sZSI6ImFkbWluIn0."},
        {"X-Auth-Token": "admin"},
        {"X-API-Key": "test"},
        {"X-User-ID": "1"},
        {"X-Admin": "true"},
    ]

    for ep in endpoints:
        path = ep.get("path", "")
        if not any(s in path for s in sensitive_paths):
            continue

        url = ep["url"]

        # First check without any auth
        try:
            r_no_auth = session.get(url, timeout=timeout, verify=False)
            if r_no_auth.status_code == 200:
                body = r_no_auth.text[:500]
                is_html = body.strip().lower().startswith("<!doctype") or "<html" in body[:200].lower()
                if not is_html:
                    findings.append({
                        "severity": "high",
                        "endpoint": path,
                        "type": "Unauthenticated API Access",
                        "description": f"Sensitive endpoint {path} returns data (HTTP 200) without any authentication credentials.",
                        "fix": "Add authentication middleware to all sensitive routes. Return 401 for unauthenticated requests.",
                    })
                    continue
        except Exception:
            pass

        # Test bypass headers on 401/403 endpoints
        try:
            r_base = session.get(url, timeout=timeout, verify=False)
            if r_base.status_code in [401, 403]:
                for headers in auth_bypass_headers:
                    try:
                        r_bypass = session.get(url, headers=headers, timeout=timeout, verify=False)
                        if r_bypass.status_code == 200:
                            header_name = list(headers.keys())[0]
                            findings.append({
                                "severity": "critical",
                                "endpoint": path,
                                "type": "Authentication Bypass",
                                "description": f"Endpoint bypassed with '{header_name}: {list(headers.values())[0]}'. Server trusts client-supplied auth headers.",
                                "fix": "Never trust client-supplied authorization headers. Validate tokens server-side against a trusted store.",
                            })
                            break
                    except Exception:
                        pass
        except Exception:
            pass

    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique


def check_database_exposure(base_url, traffic_results, timeout=6):
    """
    Probe for exposed database interfaces, connection strings in responses,
    and common DB admin panels.
    """
    findings = []
    session = requests.Session()
    session.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    # Common DB admin panel paths
    db_admin_paths = [
        "/phpmyadmin", "/pma", "/phpMyAdmin", "/mysql",
        "/adminer", "/adminer.php",
        "/mongo-express", "/mongo",
        "/redis-commander", "/redis",
        "/pgadmin", "/postgres",
        "/kibana", "/elasticsearch",
        "/_cat/indices", "/_cluster/health",  # Elasticsearch
        "/api/graphql", "/graphql",  # GraphQL (can expose schema)
        "/graphiql", "/playground",
    ]

    for path in db_admin_paths:
        url = base_url.rstrip("/") + path
        try:
            r = session.get(url, timeout=timeout, verify=False)
            if r.status_code == 200:
                body = r.text[:1000].lower()
                # Check for actual DB admin content
                db_indicators = ["phpmyadmin", "adminer", "mongo express", "redis commander",
                                  "pgadmin", "kibana", "elasticsearch", "graphql", "graphiql",
                                  '"indices"', '"cluster_name"', '"shards"']
                if any(ind in body for ind in db_indicators):
                    findings.append({
                        "severity": "critical",
                        "endpoint": path,
                        "type": "Database Admin Panel Exposed",
                        "description": f"Database administration interface at {path} is publicly accessible.",
                        "fix": "Restrict database admin panels to internal network only. Add IP allowlisting or VPN requirement.",
                    })
        except Exception:
            pass

    # Check response bodies for connection strings
    conn_string_patterns = [
        (r"mongodb(\+srv)?://[^\s\"'<>]+", "MongoDB connection string"),
        (r"postgres(ql)?://[^\s\"'<>]+", "PostgreSQL connection string"),
        (r"mysql://[^\s\"'<>]+", "MySQL connection string"),
        (r"redis://[^\s\"'<>]+", "Redis connection string"),
        (r"Server=.*;Database=.*;", "MSSQL connection string"),
        (r"Data Source=.*;Initial Catalog=", "MSSQL connection string"),
    ]

    for r in traffic_results:
        body = r.get("response_body", "")
        path = r.get("path", "/")
        for pattern, conn_type in conn_string_patterns:
            if re.search(pattern, body, re.IGNORECASE):
                findings.append({
                    "severity": "critical",
                    "endpoint": path,
                    "type": "Database Connection String Exposed",
                    "description": f"{conn_type} found in API response. Database credentials are publicly visible.",
                    "fix": "Never include connection strings in API responses. Move credentials to environment variables and server-side config only.",
                })
                break

    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique


def check_internal_services(base_url, timeout=5):
    """
    Probe for exposed internal services, debug endpoints, and metadata APIs.
    """
    findings = []
    session = requests.Session()
    session.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    internal_paths = [
        # Debug/diagnostic endpoints
        ("/debug", "Debug endpoint"),
        ("/debug/vars", "Go debug vars"),
        ("/debug/pprof", "Go profiler"),
        ("/__debug__", "Django debug"),
        ("/actuator", "Spring Boot actuator"),
        ("/actuator/env", "Spring Boot env (credentials)"),
        ("/actuator/health", "Spring Boot health"),
        ("/actuator/mappings", "Spring Boot route mappings"),
        ("/metrics", "Prometheus metrics"),
        ("/health/detailed", "Detailed health"),
        # Cloud metadata (SSRF test)
        ("/latest/meta-data", "AWS metadata"),
        # Common exposed internals
        ("/swagger-ui.html", "Swagger UI"),
        ("/api-docs", "API docs"),
        ("/v2/api-docs", "Swagger v2"),
        ("/openapi", "OpenAPI spec"),
        ("/.git/config", "Git config"),
        ("/.git/HEAD", "Git HEAD"),
        ("/server-status", "Apache server status"),
        ("/server-info", "Apache server info"),
        ("/nginx_status", "Nginx status"),
        ("/wp-json/wp/v2/users", "WordPress user enumeration"),
    ]

    for path, description in internal_paths:
        url = base_url.rstrip("/") + path
        try:
            r = session.get(url, timeout=timeout, verify=False)
            if r.status_code == 200:
                body = r.text[:500]
                is_html_spa = body.strip().lower().startswith("<!doctype") or "<html" in body[:200].lower()
                if not is_html_spa:
                    severity = "critical" if any(s in path for s in ["/actuator/env", "/.git", "/meta-data"]) else "high"
                    findings.append({
                        "severity": severity,
                        "endpoint": path,
                        "type": "Internal Service Exposed",
                        "description": f"{description} at {path} is publicly accessible and returns non-HTML content.",
                        "fix": f"Restrict {path} to internal network or authenticated users only. Remove from production if not needed.",
                    })
        except Exception:
            pass

    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique
    """
    Test auth-required endpoints with and without tokens.
    Also checks for JWT weaknesses and X-Powered-By disclosure.
    """
    findings = []
    session_no_auth = requests.Session()
    session_no_auth.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    for r in traffic_results:
        path = r.get("path", "")
        status = r.get("status_code")
        headers = {k.lower(): v for k, v in r.get("response_headers", {}).items()}

        # X-Powered-By disclosure (broader than Server header)
        powered_by = headers.get("x-powered-by", "")
        if powered_by:
            findings.append({
                "severity": "low", "endpoint": path or "/",
                "type": "Technology Disclosure",
                "description": f"X-Powered-By header reveals: '{powered_by}'",
                "fix": "Remove X-Powered-By header. In Express: app.disable('x-powered-by'). In PHP: expose_php = Off.",
            })

        # X-AspNet-Version disclosure
        aspnet = headers.get("x-aspnet-version", "") or headers.get("x-aspnetmvc-version", "")
        if aspnet:
            findings.append({
                "severity": "low", "endpoint": path or "/",
                "type": "Technology Disclosure",
                "description": f"ASP.NET version exposed: '{aspnet}'",
                "fix": "Remove X-AspNet-Version header in web.config: <httpRuntime enableVersionHeader='false'/>",
            })

    # Test auth bypass on endpoints that returned 401/403 during scan
    auth_endpoints = [
        r for r in traffic_results
        if r.get("status_code") in [401, 403] and r.get("method") == "GET"
    ]

    bypass_headers = [
        {"X-Original-URL": "/"},
        {"X-Rewrite-URL": "/"},
        {"X-Forwarded-For": "127.0.0.1"},
        {"X-Custom-IP-Authorization": "127.0.0.1"},
        {"X-Forwarded-Host": "localhost"},
    ]

    for ep in auth_endpoints[:5]:  # cap at 5 to avoid slowness
        url = ep["url"]
        for bypass in bypass_headers:
            try:
                r = session_no_auth.get(url, headers=bypass, timeout=timeout, verify=False)
                if r.status_code == 200:
                    header_name = list(bypass.keys())[0]
                    findings.append({
                        "severity": "critical", "endpoint": ep.get("path", url),
                        "type": "Auth Bypass via Header Injection",
                        "description": f"Endpoint returned 200 when '{header_name}: {list(bypass.values())[0]}' header was added. Authentication bypassed.",
                        "fix": f"Remove trust in '{header_name}' header for access control. Never use client-supplied headers for authorization decisions.",
                    })
                    break
            except Exception:
                pass

    # Deduplicate
    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique


def check_error_leakage_fuzz(base_url, endpoints, timeout=6):
    """
    Send malformed inputs to endpoints to trigger error messages.
    Checks for stack traces, SQL errors, framework details in error responses.
    """
    findings = []
    session = requests.Session()
    session.headers.update({"User-Agent": "KAYO-Security-Scanner/1.0"})

    fuzz_payloads = [
        "' OR 1=1--",
        "<script>x</script>",
        "{{7*7}}",
        "../../../../etc/passwd",
        "%00",
        "undefined",
        "null",
        "NaN",
    ]

    error_signatures = [
        (r"traceback \(most recent call last\)", "Python stack trace"),
        (r"at [A-Za-z]+\.[A-Za-z]+\(.*\.java:\d+\)", "Java stack trace"),
        (r"System\.Exception|NullReferenceException", ".NET exception"),
        (r"mysql_fetch|You have an error in your SQL syntax", "MySQL error"),
        (r"ORA-\d{5}", "Oracle DB error"),
        (r"pg_query\(\)|PostgreSQL.*ERROR", "PostgreSQL error"),
        (r"MongoError|MongoServerError", "MongoDB error"),
        (r"SQLSTATE\[", "PDO SQL error"),
        (r"Warning: .* on line \d+", "PHP warning"),
        (r"Fatal error: .* in .* on line", "PHP fatal error"),
        (r"express.*Error|Cannot (GET|POST|PUT|DELETE)", "Express.js error"),
        (r"django\.core\.exceptions|django\.db", "Django error"),
    ]

    # Only fuzz endpoints that accept parameters (GET with query or POST)
    fuzz_targets = [ep for ep in endpoints if ep.get("method") in ["GET", "POST"]][:5]

    for ep in fuzz_targets:
        for payload in fuzz_payloads[:3]:  # 3 payloads per endpoint
            try:
                url = ep["url"]
                if ep["method"] == "GET":
                    url = url + ("&" if "?" in url else "?") + f"q={requests.utils.quote(payload)}"
                    r = session.get(url, timeout=timeout, verify=False)
                else:
                    r = session.post(url, json={"input": payload}, timeout=timeout, verify=False)

                body = r.text[:3000]
                for pattern, error_type in error_signatures:
                    if re.search(pattern, body, re.IGNORECASE):
                        findings.append({
                            "severity": "high", "endpoint": ep.get("path", "/"),
                            "type": "Error Information Leakage (Fuzz)",
                            "description": f"Fuzzing with '{payload[:30]}' triggered {error_type} in response.",
                            "fix": "Implement global error handler. Return generic 500 responses. Never expose internal errors to clients.",
                        })
                        break
            except Exception:
                pass

    # Deduplicate
    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique

def check_content_type_sniffing(traffic_results):
    findings = []
    for r in traffic_results:
        headers = {k.lower(): v for k, v in r.get("response_headers", {}).items()}
        status = r.get("status_code")
        if not status or status >= 400:
            continue
        xcto = headers.get("x-content-type-options", "")
        ct = headers.get("content-type", "")
        if "nosniff" not in xcto.lower() and ("html" in ct or "javascript" in ct or not ct):
            findings.append({
                "severity": "medium", "endpoint": r.get("path", "/"),
                "type": "Content-Type Sniffing Enabled",
                "description": "Missing 'X-Content-Type-Options: nosniff' — browsers may execute content as wrong MIME type.",
                "fix": "Add header: X-Content-Type-Options: nosniff to all responses.",
            })
            break
    return findings


# ── Core Threat Detection ──────────────────────────────────────────────────────

def detect_threats(traffic_results, base_url):
    findings = []
    for r in traffic_results:
        path = r.get("path", r["url"])
        status = r.get("status_code")
        headers = {k.lower(): v for k, v in r.get("response_headers", {}).items()}
        body = r.get("response_body", "").lower()

        if status == 200 and any(p in path for p in ["/.env", "/config", "/.git"]):
            body_raw = r.get("response_body", "")
            # Only flag if response looks like actual config data, not an HTML page
            is_html = body_raw.strip().lower().startswith("<!doctype") or "<html" in body_raw[:200].lower()
            if not is_html:
                findings.append({
                    "severity": "critical", "endpoint": path,
                    "type": "Sensitive File Exposure",
                    "description": f"Sensitive file {path} is publicly accessible (HTTP {status}).",
                    "fix": "Restrict access to config/env files via server rules.",
                })

        if status == 200 and any(p in path for p in ["/admin", "/dashboard", "/wp-admin"]):
            body_raw = r.get("response_body", "")
            is_html_spa = body_raw.strip().lower().startswith("<!doctype") or "<html" in body_raw[:200].lower()
            # Only flag if it's NOT a generic SPA catch-all (check for admin-specific content)
            has_admin_content = any(kw in body_raw.lower() for kw in ["admin panel", "dashboard", "manage", "administrator"])
            if not is_html_spa or has_admin_content:
                findings.append({
                    "severity": "high", "endpoint": path,
                    "type": "Admin Panel Exposed",
                    "description": f"Admin interface at {path} is publicly accessible.",
                    "fix": "Restrict admin routes to authenticated users. Add IP allowlisting.",
                })

        for header in SENSITIVE_HEADERS:
            # Only report missing headers on the root path to avoid noise
            if header not in headers and status and status < 400 and path in ("/", ""):
                findings.append({
                    "severity": "medium", "endpoint": path,
                    "type": "Missing Security Header",
                    "description": f"Response missing '{header}' security header.",
                    "fix": f"Add '{header}' header to all responses.",
                })

        for pattern in ERROR_PATTERNS:
            if re.search(pattern, body, re.IGNORECASE):
                findings.append({
                    "severity": "high", "endpoint": path,
                    "type": "Error Information Leakage",
                    "description": "Response contains stack trace or error details.",
                    "fix": "Disable detailed errors in production. Log server-side only.",
                })
                break

        for pattern in AUTH_PATTERNS:
            if re.search(pattern, r.get("response_body", ""), re.IGNORECASE):
                findings.append({
                    "severity": "critical", "endpoint": path,
                    "type": "Credential Leakage",
                    "description": "Response body contains credentials or API keys.",
                    "fix": "Never return secrets in API responses.",
                })
                break

        if status == 200 and r.get("requires_auth"):
            findings.append({
                "severity": "critical", "endpoint": path,
                "type": "Broken Authentication",
                "description": "Endpoint returned 200 without authentication credentials.",
                "fix": "Enforce auth middleware. Return 401 for unauthenticated requests.",
            })

        if status in [301, 302]:
            location = headers.get("location", "")
            parsed_base = urlparse(base_url)
            parsed_loc = urlparse(location)
            if location and parsed_loc.netloc and parsed_loc.netloc != parsed_base.netloc:
                findings.append({
                    "severity": "medium", "endpoint": path,
                    "type": "Open Redirect",
                    "description": f"Redirect to external domain: {location}",
                    "fix": "Validate redirect URLs against an allowlist.",
                })

        server = headers.get("server", "")
        if re.search(r"(apache|nginx|iis|express|flask|django)[/\s]\d", server, re.IGNORECASE):
            findings.append({
                "severity": "low", "endpoint": path,
                "type": "Server Version Disclosure",
                "description": f"Server header reveals version: '{server}'",
                "fix": "Remove or genericize the Server header.",
            })

        if r.get("latency_ms") and r["latency_ms"] > 5000:
            findings.append({
                "severity": "low", "endpoint": path,
                "type": "Slow Response",
                "description": f"Endpoint responded in {r['latency_ms']}ms — potential DoS vector.",
                "fix": "Add rate limiting and query optimization.",
            })

    seen = set()
    unique = []
    for f in findings:
        key = (f["endpoint"], f["type"])
        if key not in seen:
            seen.add(key)
            unique.append(f)
    return unique


# ── Main ───────────────────────────────────────────────────────────────────────

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--spec-url", default=None)
    parser.add_argument("--timeout", type=int, default=8)
    args = parser.parse_args()

    base_url = args.base_url.rstrip("/")
    if not base_url.startswith("http"):
        base_url = "https://" + base_url

    host = urlparse(base_url).hostname
    all_findings = []

    # Step 1: Spec + Endpoints
    print(json.dumps({"step": 1, "message": "Fetching OpenAPI spec..."}), flush=True)
    spec, spec_found_url = fetch_spec(args.spec_url, base_url, timeout=args.timeout)
    if spec:
        endpoints = extract_endpoints(spec, base_url)
        print(json.dumps({"step": 1, "message": f"Spec found — {len(endpoints)} endpoints"}), flush=True)
    else:
        endpoints = infer_endpoints(base_url)
        print(json.dumps({"step": 1, "message": f"No spec — inferring {len(endpoints)} endpoints"}), flush=True)

    # Step 2: Traffic Simulation
    print(json.dumps({"step": 2, "message": "Simulating traffic..."}), flush=True)
    traffic = simulate_traffic(endpoints, timeout=args.timeout)

    # Step 3: All checks
    print(json.dumps({"step": 3, "message": "Running threat detection..."}), flush=True)
    all_findings += detect_threats(traffic, base_url)

    print(json.dumps({"step": 3, "message": "Scanning ports..."}), flush=True)
    all_findings += scan_ports(host, timeout=2)

    print(json.dumps({"step": 3, "message": "Analyzing SSL/TLS..."}), flush=True)
    all_findings += check_ssl(host, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "DNS reconnaissance..."}), flush=True)
    all_findings += check_dns(host, timeout=4)

    print(json.dumps({"step": 3, "message": "Testing rate limiting..."}), flush=True)
    all_findings += check_rate_limiting(base_url, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Checking CORS policy..."}), flush=True)
    all_findings += check_cors(base_url, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Auditing cookie flags..."}), flush=True)
    all_findings += check_cookie_flags(traffic)

    print(json.dumps({"step": 3, "message": "Auditing HTTP methods..."}), flush=True)
    all_findings += check_http_methods(base_url, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Checking content-type sniffing..."}), flush=True)
    all_findings += check_content_type_sniffing(traffic)

    print(json.dumps({"step": 3, "message": "Testing auth bypass vectors..."}), flush=True)
    all_findings += check_broken_auth(traffic, base_url, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Fuzzing for error leakage..."}), flush=True)
    all_findings += check_error_leakage_fuzz(base_url, endpoints, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Testing SQL injection..."}), flush=True)
    all_findings += check_sql_injection(endpoints, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Testing API authentication..."}), flush=True)
    all_findings += check_api_auth_bypass(endpoints, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Probing database exposure..."}), flush=True)
    all_findings += check_database_exposure(base_url, traffic, timeout=args.timeout)

    print(json.dumps({"step": 3, "message": "Probing internal services..."}), flush=True)
    all_findings += check_internal_services(base_url, timeout=args.timeout)

    # Step 4: Result
    reachable = [r for r in traffic if r.get("status_code") is not None]
    result = {
        "success": True,
        "base_url": base_url,
        "spec_url": spec_found_url,
        "endpointsScanned": len(reachable),
        "totalEndpoints": len(endpoints),
        "findings": all_findings,
        "traffic_log": [
            {"method": r["method"], "url": r["url"],
             "status": r.get("status_code"), "latency_ms": r.get("latency_ms"),
             "error": r.get("error")}
            for r in traffic
        ],
    }

    print(json.dumps({"step": 4, "message": f"Complete — {len(all_findings)} findings across {len(reachable)} endpoints"}), flush=True)
    print(json.dumps({"result": result}), flush=True)


if __name__ == "__main__":
    main()
