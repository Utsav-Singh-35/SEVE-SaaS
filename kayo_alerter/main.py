#!/usr/bin/env python3
"""
KAYO Alerter — Runs on GCP Cloud Run 24/7
Subscribes to Pub/Sub, parses Cloud Run logs, sends WhatsApp alerts.
Completely independent of SEVE desktop app.
"""
import os
import json
import time
import base64
import subprocess
import threading
from datetime import datetime, timezone
from http.server import HTTPServer, BaseHTTPRequestHandler

# ── Config from environment variables ─────────────────────────────────────────
PROJECT_ID = os.environ.get("GCP_PROJECT", "bhojaniq-14f7a")
SUBSCRIPTION = os.environ.get("PUBSUB_SUBSCRIPTION", "kayo-alerts-sub")
WHATSAPP_NUMBER = os.environ.get("WHATSAPP_NUMBER", "")  # comma-separated numbers
PORT = int(os.environ.get("PORT", 8080))

# Alert thresholds
ERROR_RATE_THRESHOLD = float(os.environ.get("ERROR_RATE_THRESHOLD", "0.3"))  # 30%
SPIKE_MULTIPLIER = float(os.environ.get("SPIKE_MULTIPLIER", "5.0"))  # 5x baseline

# ── State ──────────────────────────────────────────────────────────────────────
service_baselines = {}
service_windows = {}
alert_history = []

# ── WhatsApp sender ─────────────────────────────────────────────────────────────

def send_whatsapp(number, message):
    """Send WhatsApp message to one or more comma-separated numbers."""
    numbers = [n.strip() for n in number.split(",") if n.strip()] if number else []
    if not numbers:
        print(f"[KAYO Alerter] [DEMO] No number configured: {message}")
        return False

    send_script = os.path.join(os.path.dirname(__file__), "send_wa.js")
    if not os.path.exists(send_script):
        print(f"[KAYO Alerter] [DEMO] send_wa.js not found: {message}")
        return False

    success = False
    for num in numbers:
        try:
            result = subprocess.run(
                ["node", send_script, num, message],
                capture_output=True, text=True, timeout=35
            )
            if result.returncode == 0 and "sent" in result.stdout:
                print(f"[KAYO Alerter] ✅ WhatsApp sent to {num}")
                success = True
            else:
                print(f"[KAYO Alerter] ⚠️ Send failed to {num}: {result.stderr[:100]}")
        except subprocess.TimeoutExpired:
            print(f"[KAYO Alerter] ⚠️ Timeout for {num}")
        except Exception as e:
            print(f"[KAYO Alerter] ⚠️ Error for {num}: {e}")
    return success

def record_alert(service, alert_type, message, severity="info"):
    entry = {
        "ts": datetime.now(timezone.utc).isoformat(),
        "service": service,
        "type": alert_type,
        "message": message,
        "severity": severity
    }
    alert_history.insert(0, entry)
    if len(alert_history) > 100:
        alert_history.pop()
    print(f"[KAYO Alerter] [{severity.upper()}] {service}: {message}")
    return entry

# ── Log event parser ───────────────────────────────────────────────────────────

def parse_log_entry(log_data):
    """Parse a Cloud Run log entry from Pub/Sub message."""
    try:
        resource = log_data.get("resource", {})
        labels = resource.get("labels", {})
        service_name = labels.get("service_name", "unknown")
        text = log_data.get("textPayload", "") or json.dumps(log_data.get("jsonPayload", {}))
        severity = log_data.get("severity", "DEFAULT")
        timestamp = log_data.get("timestamp", "")
        http_req = log_data.get("httpRequest", {})
        status = http_req.get("status", 0)
        latency = http_req.get("latency", "0s")

        return {
            "service": service_name,
            "text": text,
            "severity": severity,
            "timestamp": timestamp,
            "status": status,
            "latency": latency,
        }
    except Exception:
        return None

def analyze_event(event):
    """Analyze a log event and trigger alerts if needed."""
    if not event:
        return

    service = event["service"]
    status = event["status"]
    text = event["text"].lower()
    severity = event["severity"]

    # ── Deployment events ──────────────────────────────────────────────────────
    if "serving 100% of traffic" in text or "revision is ready" in text:
        msg = f"✅ *{service}* deployed successfully and is serving traffic."
        send_whatsapp(WHATSAPP_NUMBER, msg)
        record_alert(service, "deployment_success", msg, "success")
        return

    if "container failed to start" in text or "healthcheckcontainererror" in text.lower():
        msg = f"❌ *{service}* deployment FAILED: Container crashed on startup. Check PORT=8080 config."
        send_whatsapp(WHATSAPP_NUMBER, msg)
        record_alert(service, "deployment_failed", msg, "critical")
        return

    # ── Error rate tracking ────────────────────────────────────────────────────
    if status > 0:
        now = time.time()
        if service not in service_windows:
            service_windows[service] = []
        service_windows[service].append((now, status))
        # Keep only last 60 seconds
        service_windows[service] = [(t, s) for t, s in service_windows[service] if now - t < 60]

        window = service_windows[service]
        if len(window) >= 10:
            errors = sum(1 for _, s in window if s >= 500)
            error_rate = errors / len(window)
            if error_rate >= ERROR_RATE_THRESHOLD:
                msg = f"🚨 *{service}* high error rate: {round(error_rate*100)}% of {len(window)} requests in last 60s are 5xx errors."
                send_whatsapp(WHATSAPP_NUMBER, msg)
                record_alert(service, "high_error_rate", msg, "critical")

    # ── Traffic spike detection ────────────────────────────────────────────────
    if service in service_windows:
        window = service_windows[service]
        rps = len(window) / 60.0
        if service not in service_baselines:
            service_baselines[service] = rps
        else:
            baseline = service_baselines[service]
            if baseline > 0 and rps > baseline * SPIKE_MULTIPLIER and rps > 5:
                msg = f"⚠️ *{service}* traffic spike: {round(rps, 1)} req/s ({round(rps/baseline, 1)}x baseline of {round(baseline, 1)} req/s)."
                send_whatsapp(WHATSAPP_NUMBER, msg)
                record_alert(service, "traffic_spike", msg, "warning")
            # Update baseline slowly
            service_baselines[service] = baseline * 0.95 + rps * 0.05

    # ── Critical errors ────────────────────────────────────────────────────────
    if severity in ["CRITICAL", "EMERGENCY"] or "panic" in text or "fatal" in text:
        msg = f"🔴 *{service}* critical error: {event['text'][:200]}"
        send_whatsapp(WHATSAPP_NUMBER, msg)
        record_alert(service, "critical_error", msg, "critical")

# ── Pub/Sub subscriber ─────────────────────────────────────────────────────────

def pull_messages():
    """Pull messages from Pub/Sub using REST API."""
    import urllib.request, urllib.error

    # Get access token from metadata server (running on Cloud Run)
    try:
        req = urllib.request.Request(
            "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token",
            headers={"Metadata-Flavor": "Google"}
        )
        with urllib.request.urlopen(req, timeout=5) as r:
            token_data = json.loads(r.read())
            token = token_data["access_token"]
    except Exception as e:
        print(f"[KAYO Alerter] Failed to get metadata token: {e}")
        return []

    sub_path = f"projects/{PROJECT_ID}/subscriptions/{SUBSCRIPTION}"
    url = f"https://pubsub.googleapis.com/v1/{sub_path}:pull"
    body = json.dumps({"maxMessages": 100}).encode()
    req = urllib.request.Request(url, data=body,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            data = json.loads(r.read())
            messages = data.get("receivedMessages", [])
            if messages:
                # Acknowledge messages
                ack_ids = [m["ackId"] for m in messages]
                ack_body = json.dumps({"ackIds": ack_ids}).encode()
                ack_req = urllib.request.Request(
                    f"https://pubsub.googleapis.com/v1/{sub_path}:acknowledge",
                    data=ack_body,
                    headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
                )
                urllib.request.urlopen(ack_req, timeout=10)
            return messages
    except Exception as e:
        print(f"[KAYO Alerter] Pull error: {e}")
        return []

def subscriber_loop():
    """Continuously pull and process Pub/Sub messages."""
    print(f"[KAYO Alerter] Starting subscriber for {SUBSCRIPTION}")
    while True:
        try:
            messages = pull_messages()
            for msg in messages:
                try:
                    data = base64.b64decode(msg["message"]["data"]).decode("utf-8")
                    log_data = json.loads(data)
                    event = parse_log_entry(log_data)
                    analyze_event(event)
                except Exception as e:
                    print(f"[KAYO Alerter] Message parse error: {e}")
        except Exception as e:
            print(f"[KAYO Alerter] Subscriber error: {e}")
        time.sleep(5)  # Poll every 5 seconds

# ── HTTP server (required by Cloud Run for health checks) ─────────────────────

class HealthHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/health":
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps({"status": "ok", "alerts": len(alert_history)}).encode())
        elif self.path == "/alerts":
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps(alert_history[:20]).encode())
        else:
            self.send_response(404)
            self.end_headers()

    def log_message(self, format, *args):
        pass  # Suppress access logs

def main():
    print(f"[KAYO Alerter] Starting on port {PORT}")
    print(f"[KAYO Alerter] Project: {PROJECT_ID}, Subscription: {SUBSCRIPTION}")
    print(f"[KAYO Alerter] WhatsApp: {'configured' if WHATSAPP_NUMBER else 'DEMO MODE (no number)'}")

    # Start subscriber in background thread
    t = threading.Thread(target=subscriber_loop, daemon=True)
    t.start()

    # Start HTTP server (Cloud Run requires a listening port)
    server = HTTPServer(("0.0.0.0", PORT), HealthHandler)
    print(f"[KAYO Alerter] HTTP server listening on :{PORT}")
    server.serve_forever()

if __name__ == "__main__":
    main()
