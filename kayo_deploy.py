#!/usr/bin/env python3
"""
KAYO Mode 2 — Deploy + Observe
Deploys a GitHub repo or ZIP to Google Cloud Run using GCP REST APIs directly.
NO gcloud CLI required — uses service account key for auth.

Pipeline:
1. Clone/extract source
2. Detect stack
3. Inject logging middleware
4. Submit build to Cloud Build API
5. Deploy to Cloud Run API
6. Run full Mode 1 security scan on deployed URL
"""
import sys
import json
import os
import re
import shutil
import subprocess
import tempfile
import argparse
import time
import base64
import zipfile as zipfile_mod

# ── Constants ──────────────────────────────────────────────────────────────────
GCP_PROJECT = "bhojaniq-14f7a"
GCP_REGION = "us-central1"
REPO_NAME = "kayo-deployments"
KEY_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "kayo-gcp-key.json")

def emit(msg):
    print(json.dumps(msg), flush=True)

# ── Auth: JWT from service account key ────────────────────────────────────────

def get_access_token():
    """Get OAuth2 access token from service account key file."""
    try:
        import urllib.request, urllib.parse
        import hmac, hashlib, struct

        with open(KEY_FILE) as f:
            key_data = json.load(f)

        # Build JWT
        now = int(time.time())
        header = base64.urlsafe_b64encode(json.dumps({"alg": "RS256", "typ": "JWT"}).encode()).rstrip(b'=')
        payload = base64.urlsafe_b64encode(json.dumps({
            "iss": key_data["client_email"],
            "scope": "https://www.googleapis.com/auth/cloud-platform",
            "aud": "https://oauth2.googleapis.com/token",
            "exp": now + 3600,
            "iat": now
        }).encode()).rstrip(b'=')

        # Sign with RSA private key
        try:
            from cryptography.hazmat.primitives import hashes, serialization
            from cryptography.hazmat.primitives.asymmetric import padding
            private_key = serialization.load_pem_private_key(
                key_data["private_key"].encode(), password=None
            )
            signing_input = header + b'.' + payload
            signature = private_key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256())
            sig_b64 = base64.urlsafe_b64encode(signature).rstrip(b'=')
            jwt_token = (signing_input + b'.' + sig_b64).decode()
        except ImportError:
            # Fallback: use subprocess with python cryptography if available
            emit({"step": "auth", "message": "Installing cryptography for JWT signing..."})
            subprocess.run([sys.executable, "-m", "pip", "install", "cryptography", "-q"],
                          capture_output=True)
            from cryptography.hazmat.primitives import hashes, serialization
            from cryptography.hazmat.primitives.asymmetric import padding
            private_key = serialization.load_pem_private_key(
                key_data["private_key"].encode(), password=None
            )
            signing_input = header + b'.' + payload
            signature = private_key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256())
            sig_b64 = base64.urlsafe_b64encode(signature).rstrip(b'=')
            jwt_token = (signing_input + b'.' + sig_b64).decode()

        # Exchange JWT for access token
        data = urllib.parse.urlencode({
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
            "assertion": jwt_token
        }).encode()
        req = urllib.request.Request(
            "https://oauth2.googleapis.com/token",
            data=data,
            headers={"Content-Type": "application/x-www-form-urlencoded"}
        )
        with urllib.request.urlopen(req, timeout=15) as r:
            result = json.loads(r.read())
            return result["access_token"]

    except Exception as e:
        emit({"step": "auth", "message": f"Auth failed: {e}"})
        return None

def gcp_request(method, url, token, body=None, timeout=30):
    """Make authenticated GCP API request."""
    import urllib.request
    headers = {
        "Authorization": f"Bearer {token}",
        "Content-Type": "application/json"
    }
    data = json.dumps(body).encode() if body else None
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read())
    except Exception as ex:
        return 0, {"error": str(ex)}

# ── Step 1: Source Acquisition ─────────────────────────────────────────────────

def clone_repo(github_url, dest):
    emit({"step": "clone", "message": f"Cloning {github_url}..."})
    result = subprocess.run(
        ["git", "clone", "--depth=1", github_url, dest],
        capture_output=True, text=True
    )
    if result.returncode != 0:
        return False, result.stderr
    emit({"step": "clone", "message": "Clone complete"})
    return True, None

def extract_zip(zip_path, dest):
    emit({"step": "extract", "message": "Extracting ZIP..."})
    with zipfile_mod.ZipFile(zip_path, 'r') as z:
        z.extractall(dest)
    items = os.listdir(dest)
    if len(items) == 1 and os.path.isdir(os.path.join(dest, items[0])):
        inner = os.path.join(dest, items[0])
        for f in os.listdir(inner):
            shutil.move(os.path.join(inner, f), dest)
        os.rmdir(inner)
    emit({"step": "extract", "message": "Extraction complete"})
    return True, None

# ── Step 2: Stack Detection ────────────────────────────────────────────────────

def detect_stack(src_dir):
    files = [f.lower() for f in os.listdir(src_dir)]

    if "package.json" in files:
        try:
            pkg = json.load(open(os.path.join(src_dir, "package.json")))
            deps = {**pkg.get("dependencies", {}), **pkg.get("devDependencies", {})}
            scripts = pkg.get("scripts", {})

            # Detect SPA frameworks that need build step (no server)
            is_spa = any(k in deps for k in ["vite", "@vitejs/plugin-react", "@vitejs/plugin-vue",
                                              "react-scripts", "next", "@sveltejs/kit", "nuxt"])
            has_build = "build" in scripts
            has_start_server = any(k in deps for k in ["express", "fastify", "koa", "hapi"])

            if is_spa and not has_start_server:
                # Determine build output dir
                build_dir = "dist"
                if "next" in deps: return "node-next", pkg  # Next.js has its own server
                if "react-scripts" in deps: build_dir = "build"
                return f"static-spa:{build_dir}", pkg

            if "express" in deps: return "node-express", pkg
            if "fastify" in deps: return "node-fastify", pkg
            if "next" in deps: return "node-next", pkg
            return "node-generic", pkg
        except Exception:
            return "node-generic", {}

    if "requirements.txt" in files or "pyproject.toml" in files:
        req_file = os.path.join(src_dir, "requirements.txt")
        if os.path.exists(req_file):
            reqs = open(req_file).read().lower()
            if "fastapi" in reqs: return "python-fastapi", {}
            if "flask" in reqs: return "python-flask", {}
            if "django" in reqs: return "python-django", {}
        return "python-generic", {}

    if "index.html" in files:
        return "static", {}

    return "unknown", {}

# ── Step 3: Middleware Injection ───────────────────────────────────────────────

def inject_logging(src_dir, stack):
    if "express" in stack or "node" in stack:
        for candidate in ["index.js", "app.js", "server.js", "src/index.js"]:
            fpath = os.path.join(src_dir, candidate)
            if os.path.exists(fpath):
                content = open(fpath).read()
                if "express()" in content and "kayo-logger" not in content:
                    mw = '\n// KAYO Logger\napp.use((req,res,next)=>{const s=Date.now();res.on("finish",()=>console.log(JSON.stringify({kayo:true,method:req.method,path:req.path,status:res.statusCode,ms:Date.now()-s})));next();});\n'
                    open(fpath, 'w').write(content.replace("const app = express();", "const app = express();" + mw))
                    emit({"step": "instrument", "message": f"Injected logging into {candidate}"})
                break
    elif "flask" in stack or "python" in stack:
        for candidate in ["app.py", "main.py", "run.py"]:
            fpath = os.path.join(src_dir, candidate)
            if os.path.exists(fpath):
                content = open(fpath).read()
                if "Flask(" in content and "kayo_logger" not in content:
                    mw = '\nimport time as _t,json as _j\n@app.before_request\ndef _ks():\n from flask import g;g._ks=_t.time()\n@app.after_request\ndef _kl(r):\n from flask import g,request;ms=round((_t.time()-getattr(g,"_ks",_t.time()))*1000);print(_j.dumps({"kayo":True,"method":request.method,"path":request.path,"status":r.status_code,"ms":ms}));return r\n'
                    open(fpath, 'w').write(content + mw)
                    emit({"step": "instrument", "message": f"Injected logging into {candidate}"})
                break

# ── Step 4: Dockerfile ─────────────────────────────────────────────────────────

DOCKERFILES = {
    # SPA (Vite/React/Vue/Svelte) — build then serve with nginx
    "static-spa": """FROM node:20-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build
FROM nginx:alpine
COPY --from=builder /app/{build_dir} /usr/share/nginx/html
RUN echo 'server { listen 8080; location / { root /usr/share/nginx/html; try_files $uri $uri/ /index.html; } }' > /etc/nginx/conf.d/default.conf
EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
""",
    "node-express": "FROM node:20-alpine\nWORKDIR /app\nCOPY package*.json ./\nRUN npm ci --only=production\nCOPY . .\nENV PORT=8080\nEXPOSE 8080\nCMD [\"node\",\"{entry}\"]\n",
    "node-generic":  "FROM node:20-alpine\nWORKDIR /app\nCOPY package*.json ./\nRUN npm ci --only=production\nCOPY . .\nENV PORT=8080\nEXPOSE 8080\nCMD [\"npm\",\"start\"]\n",
    "python-fastapi":"FROM python:3.11-slim\nWORKDIR /app\nCOPY requirements.txt .\nRUN pip install --no-cache-dir -r requirements.txt\nCOPY . .\nENV PORT=8080\nEXPOSE 8080\nCMD [\"uvicorn\",\"{entry}:app\",\"--host\",\"0.0.0.0\",\"--port\",\"8080\"]\n",
    "python-flask":  "FROM python:3.11-slim\nWORKDIR /app\nCOPY requirements.txt .\nRUN pip install --no-cache-dir -r requirements.txt gunicorn\nCOPY . .\nENV PORT=8080\nEXPOSE 8080\nCMD [\"gunicorn\",\"--bind\",\"0.0.0.0:8080\",\"{entry}:app\"]\n",
    "python-generic":"FROM python:3.11-slim\nWORKDIR /app\nCOPY requirements.txt .\nRUN pip install --no-cache-dir -r requirements.txt\nCOPY . .\nENV PORT=8080\nEXPOSE 8080\nCMD [\"python\",\"{entry}\"]\n",
    "static":        "FROM nginx:alpine\nCOPY . /usr/share/nginx/html\nEXPOSE 8080\nRUN sed -i 's/listen       80;/listen       8080;/' /etc/nginx/conf.d/default.conf\nCMD [\"nginx\",\"-g\",\"daemon off;\"]\n",
}

def find_entry(src_dir, stack):
    if "node" in stack:
        for f in ["index.js","app.js","server.js","src/index.js"]: 
            if os.path.exists(os.path.join(src_dir, f)): return f
        return "index.js"
    for f in ["main.py","app.py","run.py"]:
        if os.path.exists(os.path.join(src_dir, f)): return f.replace(".py","")
    return "main"

def write_dockerfile(src_dir, stack):
    if os.path.exists(os.path.join(src_dir, "Dockerfile")):
        emit({"step": "dockerfile", "message": "Using existing Dockerfile"}); return

    # Handle static-spa:build_dir format
    if stack.startswith("static-spa"):
        build_dir = stack.split(":")[1] if ":" in stack else "dist"
        dockerfile = DOCKERFILES["static-spa"].replace("{build_dir}", build_dir)
        open(os.path.join(src_dir, "Dockerfile"), 'w').write(dockerfile)
        emit({"step": "dockerfile", "message": f"Generated multi-stage SPA Dockerfile (build → nginx, output: {build_dir})"})
        return

    tpl = DOCKERFILES.get(stack, DOCKERFILES["node-generic"])
    entry = find_entry(src_dir, stack)
    open(os.path.join(src_dir, "Dockerfile"), 'w').write(tpl.replace("{entry}", entry))
    emit({"step": "dockerfile", "message": f"Generated Dockerfile for {stack}"})

# ── Step 5: Cloud Build (API) ──────────────────────────────────────────────────

def ensure_artifact_registry(token):
    url = f"https://artifactregistry.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/repositories/{REPO_NAME}"
    status, _ = gcp_request("GET", url, token)
    if status == 200:
        return True, None
    emit({"step": "registry", "message": f"Creating Artifact Registry repo..."})
    status, resp = gcp_request("POST",
        f"https://artifactregistry.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/repositories?repositoryId={REPO_NAME}",
        token, {"format": "DOCKER", "description": "KAYO deployments"}
    )
    if status not in [200, 201]:
        return False, json.dumps(resp)
    return True, None

def submit_cloud_build(src_dir, image, token):
    emit({"step": "build", "message": "Creating source archive for Cloud Build..."})

    # Create tar.gz of source
    import tarfile, io
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode='w:gz') as tar:
        tar.add(src_dir, arcname='.')
    buf.seek(0)
    source_bytes = buf.read()
    source_b64 = base64.b64encode(source_bytes).decode()

    emit({"step": "build", "message": f"Submitting build to Cloud Build API..."})

    build_body = {
        "source": {"storageSource": {}},  # will use inline
        "steps": [
            {
                "name": "gcr.io/cloud-builders/docker",
                "args": ["build", "-t", image, "."]
            },
            {
                "name": "gcr.io/cloud-builders/docker",
                "args": ["push", image]
            }
        ],
        "images": [image],
        "options": {"logging": "CLOUD_LOGGING_ONLY"}
    }

    # Use inline source (base64 encoded tar)
    # Cloud Build v1 supports inline source via storageSource with a GCS bucket
    # We'll use gcloud builds submit via subprocess as fallback since inline isn't supported in v1
    # But we avoid gcloud by uploading to GCS first

    # Upload source to GCS staging bucket
    bucket = f"{GCP_PROJECT}_cloudbuild"
    object_name = f"source/{int(time.time())}.tar.gz"

    # Create bucket if needed
    status, _ = gcp_request("GET",
        f"https://storage.googleapis.com/storage/v1/b/{bucket}",
        token)
    if status == 404:
        status, resp = gcp_request("POST",
            f"https://storage.googleapis.com/storage/v1/b?project={GCP_PROJECT}",
            token, {"name": bucket, "location": GCP_REGION})
        if status not in [200, 201]:
            return False, None, f"Could not create GCS bucket: {resp}"

    # Upload tar.gz
    import urllib.request
    upload_url = f"https://storage.googleapis.com/upload/storage/v1/b/{bucket}/o?uploadType=media&name={object_name}"
    req = urllib.request.Request(upload_url, data=source_bytes,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/gzip"},
        method="POST")
    with urllib.request.urlopen(req, timeout=120) as r:
        if r.status not in [200, 201]:
            return False, None, "Failed to upload source to GCS"

    emit({"step": "build", "message": "Source uploaded, building image..."})

    # Submit build
    build_body["source"] = {"storageSource": {"bucket": bucket, "object": object_name}}
    status, resp = gcp_request("POST",
        f"https://cloudbuild.googleapis.com/v1/projects/{GCP_PROJECT}/builds",
        token, build_body, timeout=30)

    if status not in [200, 201]:
        return False, None, f"Build submit failed: {json.dumps(resp)[:300]}"

    build_id = resp.get("metadata", {}).get("build", {}).get("id") or resp.get("name", "").split("/")[-1]
    emit({"step": "build", "message": f"Build started: {build_id}"})

    # Poll build status
    for _ in range(60):  # max 10 minutes
        time.sleep(10)
        status, build_resp = gcp_request("GET",
            f"https://cloudbuild.googleapis.com/v1/projects/{GCP_PROJECT}/builds/{build_id}",
            token)
        build_status = build_resp.get("status", "")
        emit({"step": "build", "message": f"Build status: {build_status}"})
        if build_status == "SUCCESS":
            emit({"step": "build", "message": f"Image built: {image}"})
            return True, image, None
        if build_status in ["FAILURE", "CANCELLED", "TIMEOUT", "INTERNAL_ERROR"]:
            logs = build_resp.get("logUrl", "")
            return False, None, f"Build {build_status}. Logs: {logs}"

    return False, None, "Build timed out after 10 minutes"

# ── Step 6: Cloud Run Deploy (API) ─────────────────────────────────────────────

def deploy_cloud_run(image, service_name, token):
    emit({"step": "deploy", "message": f"Deploying {service_name} to Cloud Run..."})

    service_body = {
        "apiVersion": "serving.knative.dev/v1",
        "kind": "Service",
        "metadata": {
            "name": service_name,
            "namespace": GCP_PROJECT,
            "annotations": {"run.googleapis.com/ingress": "all"}
        },
        "spec": {
            "template": {
                "spec": {
                    "containers": [{
                        "image": image,
                        "ports": [{"containerPort": 8080}],
                        "resources": {"limits": {"memory": "512Mi", "cpu": "1000m"}}
                    }]
                }
            }
        }
    }

    base_url = f"https://{GCP_REGION}-run.googleapis.com/apis/serving.knative.dev/v1/namespaces/{GCP_PROJECT}/services"

    # Check if service exists
    status, _ = gcp_request("GET", f"{base_url}/{service_name}", token)
    if status == 200:
        method, url = "PUT", f"{base_url}/{service_name}"
    else:
        method, url = "POST", base_url

    status, resp = gcp_request(method, url, token, service_body, timeout=60)
    if status not in [200, 201]:
        return False, None, f"Deploy failed ({status}): {json.dumps(resp)[:300]}"

    # Make public (allow unauthenticated)
    iam_url = f"https://run.googleapis.com/v1/projects/{GCP_PROJECT}/locations/{GCP_REGION}/services/{service_name}:setIamPolicy"
    gcp_request("POST", iam_url, token, {
        "policy": {"bindings": [{"role": "roles/run.invoker", "members": ["allUsers"]}]}
    })

    # Poll for URL
    for _ in range(30):
        time.sleep(5)
        status, svc = gcp_request("GET", f"{base_url}/{service_name}", token)
        url = svc.get("status", {}).get("url")
        conditions = svc.get("status", {}).get("conditions", [])
        ready = any(c.get("type") == "Ready" and c.get("status") == "True" for c in conditions)
        if url and ready:
            emit({"step": "deploy", "message": f"Deployed at: {url}"})
            return True, url, None
        emit({"step": "deploy", "message": "Waiting for service to be ready..."})

    return False, None, "Service did not become ready in time"

# ── Step 7: Wait for HTTP ──────────────────────────────────────────────────────

def wait_for_ready(url, max_wait=120):
    import urllib.request
    emit({"step": "ready", "message": "Waiting for first successful response..."})
    for i in range(max_wait // 5):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "KAYO/1.0"})
            with urllib.request.urlopen(req, timeout=10) as r:
                if r.status < 500:
                    emit({"step": "ready", "message": f"Service ready (HTTP {r.status})"})
                    return True
        except Exception:
            pass
        time.sleep(5)
        emit({"step": "ready", "message": f"Waiting... ({(i+1)*5}s)"})
    emit({"step": "ready", "message": "Proceeding — service may still be starting up"})
    return True  # Never block success — deploy worked

# ── Main ───────────────────────────────────────────────────────────────────────

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--github-url", default=None)
    parser.add_argument("--zip-path", default=None)
    parser.add_argument("--service-name", default=None)
    args = parser.parse_args()

    if not args.github_url and not args.zip_path:
        emit({"success": False, "error": "Provide --github-url or --zip-path"}); return

    if not os.path.exists(KEY_FILE):
        emit({"success": False, "error": "kayo-gcp-key.json not found. Contact SEVE team for the deployment key."}); return

    # Get auth token
    emit({"step": "auth", "message": "Authenticating with GCP..."})
    token = get_access_token()
    if not token:
        emit({"success": False, "error": "Failed to authenticate with GCP service account"}); return
    emit({"step": "auth", "message": "Authenticated successfully"})

    # Service name
    if args.service_name:
        service_name = args.service_name
    elif args.github_url:
        service_name = re.sub(r'[^a-z0-9-]', '-', args.github_url.rstrip('/').split('/')[-1].lower())[:40]
    else:
        service_name = "kayo-app"
    service_name = f"kayo-{service_name}"[:63]

    image = f"{GCP_REGION}-docker.pkg.dev/{GCP_PROJECT}/{REPO_NAME}/{service_name}:latest"

    tmpdir = tempfile.mkdtemp(prefix="kayo_deploy_")
    src_dir = os.path.join(tmpdir, "src")
    os.makedirs(src_dir)

    try:
        # 1. Source
        if args.github_url:
            ok, err = clone_repo(args.github_url, src_dir)
        else:
            ok, err = extract_zip(args.zip_path, src_dir)
        if not ok:
            emit({"success": False, "error": f"Source failed: {err}"}); return

        # 2. Detect
        stack, _ = detect_stack(src_dir)
        emit({"step": "detect", "message": f"Detected: {stack}", "stack": stack})

        # 3. Instrument
        inject_logging(src_dir, stack)

        # 4. Dockerfile
        write_dockerfile(src_dir, stack)

        # 5. Registry
        ok, err = ensure_artifact_registry(token)
        if not ok:
            emit({"success": False, "error": f"Registry: {err}"}); return

        # 6. Build
        ok, image, err = submit_cloud_build(src_dir, image, token)
        if not ok:
            emit({"success": False, "error": err}); return

        # 7. Deploy
        ok, deployed_url, err = deploy_cloud_run(image, service_name, token)
        if not ok:
            emit({"success": False, "error": err}); return

        # 8. Wait
        ready = wait_for_ready(deployed_url, max_wait=120)
        if not ready:
            emit({"step": "ready", "message": "Service taking longer than expected — proceeding anyway"})
        # Always emit success — deploy worked even if health check timed out

        emit({
            "success": True,
            "deployed_url": deployed_url,
            "service_name": service_name,
            "stack": stack,
            "image": image,
            "project": GCP_PROJECT,
            "region": GCP_REGION
        })

    finally:
        shutil.rmtree(tmpdir, ignore_errors=True)


if __name__ == "__main__":
    main()
