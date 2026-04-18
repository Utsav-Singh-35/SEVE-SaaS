#!/usr/bin/env python3
"""
KAYO GCP Manager
Lists, deletes Cloud Run services and cleans up Artifact Registry images.
Uses service account key — no gcloud CLI required.
"""
import sys
import json
import os
import time
import base64
import argparse

GCP_PROJECT = "bhojaniq-14f7a"
GCP_REGION = "us-central1"
REPO_NAME = "kayo-deployments"
KEY_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "kayo-gcp-key.json")

def get_access_token():
    try:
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
        private_key = serialization.load_pem_private_key(key_data["private_key"].encode(), password=None)
        signing_input = header + b'.' + payload
        signature = private_key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256())
        jwt_token = (signing_input + b'.' + base64.urlsafe_b64encode(signature).rstrip(b'=')).decode()
        data = urllib.parse.urlencode({
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
            "assertion": jwt_token
        }).encode()
        req = urllib.request.Request("https://oauth2.googleapis.com/token", data=data,
            headers={"Content-Type": "application/x-www-form-urlencoded"})
        with urllib.request.urlopen(req, timeout=15) as r:
            return json.loads(r.read())["access_token"]
    except Exception as e:
        return None

def gcp_request(method, url, token, body=None, timeout=30):
    import urllib.request
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
    data = json.dumps(body).encode() if body else None
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        try: return e.code, json.loads(e.read())
        except: return e.code, {}
    except Exception as ex:
        return 0, {"error": str(ex)}

def list_services(token):
    """List all KAYO Cloud Run services."""
    url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services"
    status, resp = gcp_request("GET", url, token)
    if status != 200:
        return []
    services = []
    for item in resp.get("items", []):
        name = item.get("metadata", {}).get("name", "")
        # Only show KAYO-deployed services
        if not name.startswith("kayo-"):
            continue
        svc_url = item.get("status", {}).get("url", "")
        conditions = item.get("status", {}).get("conditions", [])
        ready = any(c.get("type") == "Ready" and c.get("status") == "True" for c in conditions)
        created = item.get("metadata", {}).get("creationTimestamp", "")
        # Get image from spec
        containers = item.get("spec", {}).get("template", {}).get("spec", {}).get("containers", [])
        image = containers[0].get("image", "") if containers else ""
        services.append({
            "name": name,
            "url": svc_url,
            "ready": ready,
            "created": created,
            "image": image,
            "status": "running" if ready else "error"
        })
    return services

def delete_service(token, service_name):
    """Delete a Cloud Run service."""
    url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services/{service_name}"
    status, resp = gcp_request("DELETE", url, token)
    return status in [200, 202, 204]

def delete_image(token, service_name):
    """Delete all images for a service from Artifact Registry."""
    # List all versions of the image
    image_name = f"{service_name}"
    list_url = f"https://artifactregistry.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/repositories/{REPO_NAME}/packages/{image_name}/versions"
    status, resp = gcp_request("GET", list_url, token)
    if status == 200:
        for version in resp.get("versions", []):
            version_name = version.get("name", "")
            if version_name:
                gcp_request("DELETE", f"https://artifactregistry.googleapis.com/v1/{version_name}", token)
    # Also try to delete the package itself
    pkg_url = f"https://artifactregistry.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/repositories/{REPO_NAME}/packages/{image_name}"
    gcp_request("DELETE", pkg_url, token)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--action", required=True, choices=["list", "delete", "delete-all"])
    parser.add_argument("--service", default=None)
    args = parser.parse_args()

    token = get_access_token()
    if not token:
        print(json.dumps({"success": False, "error": "Authentication failed"}))
        return

    if args.action == "list":
        services = list_services(token)
        print(json.dumps({"success": True, "services": services}))

    elif args.action == "delete":
        if not args.service:
            print(json.dumps({"success": False, "error": "Provide --service name"}))
            return
        ok = delete_service(token, args.service)
        delete_image(token, args.service)
        print(json.dumps({"success": ok, "deleted": args.service}))

    elif args.action == "delete-all":
        services = list_services(token)
        deleted = []
        for svc in services:
            ok = delete_service(token, svc["name"])
            delete_image(token, svc["name"])
            if ok:
                deleted.append(svc["name"])
        print(json.dumps({"success": True, "deleted": deleted, "count": len(deleted)}))

if __name__ == "__main__":
    main()
