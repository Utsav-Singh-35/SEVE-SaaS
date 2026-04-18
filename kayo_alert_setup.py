#!/usr/bin/env python3
"""
KAYO Alert Setup
One-time setup: creates Pub/Sub topic, log sink, deploys kayo-alerter to Cloud Run.
Called from SEVE when user enables WhatsApp alerts in Mode 2.
"""
import sys
import json
import os
import time
import base64
import shutil
import tempfile
import argparse

GCP_PROJECT = "bhojaniq-14f7a"
GCP_REGION = "us-central1"
REPO_NAME = "kayo-deployments"
TOPIC_NAME = "kayo-alerts"
SUBSCRIPTION_NAME = "kayo-alerts-sub"
ALERTER_SERVICE = "kayo-alerter"
KEY_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "kayo-gcp-key.json")

def emit(msg):
    print(json.dumps(msg), flush=True)

def get_token():
    import urllib.request, urllib.parse
    with open(KEY_FILE) as f:
        key_data = json.load(f)
    now = int(time.time())
    header = base64.urlsafe_b64encode(json.dumps({"alg": "RS256", "typ": "JWT"}).encode()).rstrip(b'=')
    payload = base64.urlsafe_b64encode(json.dumps({
        "iss": key_data["client_email"],
        "scope": "https://www.googleapis.com/auth/cloud-platform",
        "aud": "https://oauth2.googleapis.com/token",
        "exp": now + 3600, "iat": now
    }).encode()).rstrip(b'=')
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding
    pk = serialization.load_pem_private_key(key_data["private_key"].encode(), password=None)
    si = header + b'.' + payload
    sig = pk.sign(si, padding.PKCS1v15(), hashes.SHA256())
    jwt = (si + b'.' + base64.urlsafe_b64encode(sig).rstrip(b'=')).decode()
    data = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": jwt}).encode()
    req = urllib.request.Request("https://oauth2.googleapis.com/token", data=data,
        headers={"Content-Type": "application/x-www-form-urlencoded"})
    with urllib.request.urlopen(req, timeout=15) as r:
        return json.loads(r.read())["access_token"]

def api(method, url, token, body=None, timeout=30):
    import urllib.request
    data = json.dumps(body).encode() if body else None
    req = urllib.request.Request(url, data=data,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"}, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        try: return e.code, json.loads(e.read())
        except: return e.code, {}
    except Exception as ex:
        return 0, {"error": str(ex)}

def setup_pubsub(token):
    """Create Pub/Sub topic and subscription."""
    emit({"step": "pubsub", "message": "Creating Pub/Sub topic..."})
    topic_url = f"https://pubsub.googleapis.com/v1/projects/{GCP_PROJECT}/topics/{TOPIC_NAME}"
    status, _ = api("GET", topic_url, token)
    if status != 200:
        status, resp = api("PUT", topic_url, token, {})
        if status not in [200, 201]:
            return False, f"Topic creation failed: {resp}"
    emit({"step": "pubsub", "message": "Creating Pub/Sub subscription..."})
    sub_url = f"https://pubsub.googleapis.com/v1/projects/{GCP_PROJECT}/subscriptions/{SUBSCRIPTION_NAME}"
    status, _ = api("GET", sub_url, token)
    if status != 200:
        status, resp = api("PUT", sub_url, token, {
            "topic": f"projects/{GCP_PROJECT}/topics/{TOPIC_NAME}",
            "ackDeadlineSeconds": 60,
            "messageRetentionDuration": "86400s"
        })
        if status not in [200, 201]:
            return False, f"Subscription creation failed: {resp}"
    emit({"step": "pubsub", "message": "Pub/Sub ready"})
    return True, None

def setup_log_sink(token):
    """Create log sink to route Cloud Run logs to Pub/Sub."""
    emit({"step": "logsink", "message": "Creating log sink for Cloud Run logs..."})
    sink_name = "kayo-cloudrun-logs"
    sink_url = f"https://logging.googleapis.com/v2/projects/{GCP_PROJECT}/sinks/{sink_name}"
    status, _ = api("GET", sink_url, token)
    if status == 200:
        emit({"step": "logsink", "message": "Log sink already exists"})
        return True, None
    status, resp = api("POST",
        f"https://logging.googleapis.com/v2/projects/{GCP_PROJECT}/sinks",
        token, {
            "name": sink_name,
            "destination": f"pubsub.googleapis.com/projects/{GCP_PROJECT}/topics/{TOPIC_NAME}",
            "filter": 'resource.type="cloud_run_revision" AND resource.labels.service_name=~"^kayo-"',
            "description": "KAYO Cloud Run log alerts"
        })
    if status not in [200, 201]:
        return False, f"Log sink failed: {resp}"
    # Grant the sink's service account publish rights on the topic
    writer_identity = resp.get("writerIdentity", "")
    if writer_identity:
        topic_iam_url = f"https://pubsub.googleapis.com/v1/projects/{GCP_PROJECT}/topics/{TOPIC_NAME}:setIamPolicy"
        api("POST", topic_iam_url, token, {
            "policy": {"bindings": [{"role": "roles/pubsub.publisher", "members": [writer_identity]}]}
        })
    emit({"step": "logsink", "message": "Log sink created — Cloud Run logs will flow to Pub/Sub"})
    return True, None

def deploy_alerter(token, whatsapp_number):
    """Build and deploy kayo-alerter to Cloud Run."""
    emit({"step": "alerter", "message": "Building kayo-alerter container..."})

    alerter_dir = os.path.join(os.path.dirname(os.path.abspath(__file__)), "kayo_alerter")
    if not os.path.exists(alerter_dir):
        return False, "kayo_alerter/ directory not found"

    image = f"{GCP_REGION}-docker.pkg.dev/{GCP_PROJECT}/{REPO_NAME}/{ALERTER_SERVICE}:latest"

    # Upload source and build
    import tarfile, io, urllib.request
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode='w:gz') as tar:
        tar.add(alerter_dir, arcname='.')
    buf.seek(0)
    source_bytes = buf.read()

    # Upload to GCS
    bucket = f"{GCP_PROJECT}_cloudbuild"
    object_name = f"source/kayo-alerter-{int(time.time())}.tar.gz"
    upload_url = f"https://storage.googleapis.com/upload/storage/v1/b/{bucket}/o?uploadType=media&name={object_name}"
    req = urllib.request.Request(upload_url, data=source_bytes,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/gzip"}, method="POST")
    with urllib.request.urlopen(req, timeout=120) as r:
        if r.status not in [200, 201]:
            return False, "Failed to upload alerter source"

    # Submit Cloud Build
    build_body = {
        "source": {"storageSource": {"bucket": bucket, "object": object_name}},
        "steps": [
            {"name": "gcr.io/cloud-builders/docker", "args": ["build", "-t", image, "."]},
            {"name": "gcr.io/cloud-builders/docker", "args": ["push", image]}
        ],
        "images": [image],
        "options": {"logging": "CLOUD_LOGGING_ONLY"}
    }
    status, resp = api("POST",
        f"https://cloudbuild.googleapis.com/v1/projects/{GCP_PROJECT}/builds",
        token, build_body, timeout=30)
    if status not in [200, 201]:
        return False, f"Build submit failed: {resp}"

    build_id = resp.get("metadata", {}).get("build", {}).get("id") or resp.get("name", "").split("/")[-1]
    emit({"step": "alerter", "message": f"Building alerter image (build: {build_id})..."})

    for _ in range(60):
        time.sleep(10)
        status, build_resp = api("GET",
            f"https://cloudbuild.googleapis.com/v1/projects/{GCP_PROJECT}/builds/{build_id}", token)
        build_status = build_resp.get("status", "")
        if build_status == "SUCCESS":
            break
        if build_status in ["FAILURE", "CANCELLED", "TIMEOUT"]:
            return False, f"Alerter build {build_status}"
        emit({"step": "alerter", "message": f"Build status: {build_status}"})

    # Deploy to Cloud Run
    emit({"step": "alerter", "message": "Deploying kayo-alerter to Cloud Run..."})
    service_body = {
        "apiVersion": "serving.knative.dev/v1",
        "kind": "Service",
        "metadata": {"name": ALERTER_SERVICE, "namespace": GCP_PROJECT},
        "spec": {"template": {"spec": {"containers": [{
            "image": image,
            "env": [
                {"name": "GCP_PROJECT", "value": GCP_PROJECT},
                {"name": "PUBSUB_SUBSCRIPTION", "value": SUBSCRIPTION_NAME},
                {"name": "WHATSAPP_NUMBER", "value": whatsapp_number or ""},
            ],
            "resources": {"limits": {"memory": "256Mi", "cpu": "500m"}}
        }]}}}
    }
    base_url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services"
    status, _ = api("GET", f"{base_url}/{ALERTER_SERVICE}", token)
    method = "PUT" if status == 200 else "POST"
    url = f"{base_url}/{ALERTER_SERVICE}" if status == 200 else base_url
    status, resp = api(method, url, token, service_body, timeout=60)
    if status not in [200, 201]:
        return False, f"Alerter deploy failed: {resp}"

    # Make public
    iam_url = f"https://run.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/services/{ALERTER_SERVICE}:setIamPolicy"
    api("POST", iam_url, token, {"policy": {"bindings": [{"role": "roles/run.invoker", "members": ["allUsers"]}]}})

    # Get URL
    for _ in range(20):
        time.sleep(5)
        status, svc = api("GET", f"{base_url}/{ALERTER_SERVICE}", token)
        url = svc.get("status", {}).get("url")
        ready = any(c.get("type") == "Ready" and c.get("status") == "True"
                    for c in svc.get("status", {}).get("conditions", []))
        if url and ready:
            emit({"step": "alerter", "message": f"kayo-alerter running at {url}"})
            return True, url

    return True, "deployed (URL pending)"

def teardown(token):
    """Remove alerter service, log sink, Pub/Sub."""
    emit({"step": "teardown", "message": "Removing kayo-alerter..."})
    base_url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services"
    api("DELETE", f"{base_url}/{ALERTER_SERVICE}", token)
    api("DELETE", f"https://logging.googleapis.com/v2/projects/{GCP_PROJECT}/sinks/kayo-cloudrun-logs", token)
    api("DELETE", f"https://pubsub.googleapis.com/v1/projects/{GCP_PROJECT}/subscriptions/{SUBSCRIPTION_NAME}", token)
    api("DELETE", f"https://pubsub.googleapis.com/v1/projects/{GCP_PROJECT}/topics/{TOPIC_NAME}", token)
    emit({"success": True, "message": "Alert system removed from GCP"})

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--action", required=True, choices=["setup", "teardown", "status"])
    parser.add_argument("--whatsapp", default="")
    args = parser.parse_args()

    token = get_token()
    if not token:
        emit({"success": False, "error": "Authentication failed"}); return

    if args.action == "teardown":
        teardown(token); return

    if args.action == "status":
        base_url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services"
        status, svc = api("GET", f"{base_url}/{ALERTER_SERVICE}", token)
        if status == 200:
            url = svc.get("status", {}).get("url", "")
            ready = any(c.get("type") == "Ready" and c.get("status") == "True"
                        for c in svc.get("status", {}).get("conditions", []))
            emit({"success": True, "running": ready, "url": url})
        else:
            emit({"success": True, "running": False, "url": None})
        return

    # Setup
    emit({"step": "start", "message": "Setting up KAYO alert system on GCP..."})

    ok, err = setup_pubsub(token)
    if not ok:
        emit({"success": False, "error": err}); return

    ok, err = setup_log_sink(token)
    if not ok:
        emit({"success": False, "error": err}); return

    ok, alerter_url = deploy_alerter(token, args.whatsapp)
    if not ok:
        emit({"success": False, "error": alerter_url}); return

    emit({
        "success": True,
        "alerter_url": alerter_url,
        "message": "KAYO alert system is live on GCP. Alerts will be sent even when SEVE is closed."
    })

if __name__ == "__main__":
    main()
