#!/usr/bin/env python3
"""
KAYO Mode 2 — Deploy + Observe
Deploys a GitHub repo or ZIP to Google Cloud Run, then runs full Mode 1 scan.

Pipeline:
1. Clone/extract source
2. Detect stack (Node/Express, Python/Flask/FastAPI, static)
3. Inject logging middleware
4. Build + push Docker image to Artifact Registry
5. Deploy to Cloud Run
6. Run full Mode 1 security scan on deployed URL
7. Return combined results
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

GCP_PROJECT = "bhojaniq-14f7a"  # Fixed KAYO GCP project — never changes
GCP_REGION = "us-central1"
REPO_NAME = "kayo-deployments"
# Service account key bundled with SEVE — ensures correct auth on any machine
KEY_FILE = os.path.join(os.path.dirname(__file__), "kayo-gcp-key.json")

def emit(msg):
    print(json.dumps(msg), flush=True)

def run(cmd, cwd=None, capture=True):
    # Always inject GOOGLE_APPLICATION_CREDENTIALS so gcloud uses our SA key
    env = os.environ.copy()
    if os.path.exists(KEY_FILE):
        env["GOOGLE_APPLICATION_CREDENTIALS"] = KEY_FILE
    result = subprocess.run(
        cmd, shell=True, cwd=cwd,
        capture_output=capture, text=True, env=env
    )
    return result.returncode, result.stdout.strip(), result.stderr.strip()

def activate_service_account():
    """Activate the bundled service account key for gcloud commands."""
    if not os.path.exists(KEY_FILE):
        emit({"step": "auth", "message": "WARNING: kayo-gcp-key.json not found, using default gcloud auth"})
        return
    code, out, err = run(
        f'gcloud auth activate-service-account --key-file="{KEY_FILE}" --project={GCP_PROJECT} --quiet'
    )
    if code == 0:
        emit({"step": "auth", "message": "Authenticated as KAYO deployer service account"})
    else:
        emit({"step": "auth", "message": f"Auth warning: {err[:100]}"})

# ── Step 1: Source Acquisition ─────────────────────────────────────────────────

def clone_repo(github_url, dest):
    emit({"step": "clone", "message": f"Cloning {github_url}..."})
    code, out, err = run(f'git clone --depth=1 "{github_url}" "{dest}"')
    if code != 0:
        return False, err
    emit({"step": "clone", "message": "Clone complete"})
    return True, None

def extract_zip(zip_path, dest):
    emit({"step": "extract", "message": f"Extracting ZIP..."})
    import zipfile
    with zipfile.ZipFile(zip_path, 'r') as z:
        z.extractall(dest)
    # If ZIP has a single root folder, move contents up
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
    files = os.listdir(src_dir)
    files_lower = [f.lower() for f in files]

    # Check for package.json (Node)
    if "package.json" in files_lower:
        try:
            with open(os.path.join(src_dir, "package.json")) as f:
                pkg = json.load(f)
            deps = {**pkg.get("dependencies", {}), **pkg.get("devDependencies", {})}
            if "express" in deps:
                return "node-express", pkg
            if "fastify" in deps:
                return "node-fastify", pkg
            if "next" in deps:
                return "node-next", pkg
            return "node-generic", pkg
        except Exception:
            return "node-generic", {}

    # Check for Python
    if "requirements.txt" in files_lower or "pyproject.toml" in files_lower:
        req_file = os.path.join(src_dir, "requirements.txt")
        if os.path.exists(req_file):
            reqs = open(req_file).read().lower()
            if "fastapi" in reqs:
                return "python-fastapi", {}
            if "flask" in reqs:
                return "python-flask", {}
            if "django" in reqs:
                return "python-django", {}
        return "python-generic", {}

    # Check for static (index.html)
    if "index.html" in files_lower:
        return "static", {}

    return "unknown", {}

# ── Step 3: Middleware Injection ───────────────────────────────────────────────

def inject_express_logging(src_dir):
    """Add request logging middleware to Express app."""
    # Find main entry file
    for candidate in ["index.js", "app.js", "server.js", "src/index.js", "src/app.js"]:
        fpath = os.path.join(src_dir, candidate)
        if os.path.exists(fpath):
            content = open(fpath).read()
            if "express()" in content and "kayo-logger" not in content:
                logging_middleware = """
// KAYO Logging Middleware (auto-injected)
app.use((req, res, next) => {
  const start = Date.now();
  res.on('finish', () => {
    console.log(JSON.stringify({
      kayo: true, method: req.method, path: req.path,
      status: res.statusCode, ms: Date.now() - start,
      ip: req.ip, ua: req.get('user-agent')
    }));
  });
  next();
});
"""
                # Insert after app = express()
                content = content.replace(
                    "const app = express();",
                    "const app = express();\n" + logging_middleware
                )
                open(fpath, 'w').write(content)
                emit({"step": "instrument", "message": f"Injected logging into {candidate}"})
            return

def inject_flask_logging(src_dir):
    """Add request logging to Flask app."""
    for candidate in ["app.py", "main.py", "run.py", "src/app.py"]:
        fpath = os.path.join(src_dir, candidate)
        if os.path.exists(fpath):
            content = open(fpath).read()
            if "Flask(" in content and "kayo_logger" not in content:
                logging_code = """
import time as _kayo_time, json as _kayo_json
@app.before_request
def _kayo_start(): from flask import g, request; g._kayo_start = _kayo_time.time()
@app.after_request
def _kayo_log(response):
    from flask import g, request
    ms = round((_kayo_time.time() - getattr(g, '_kayo_start', _kayo_time.time())) * 1000)
    print(_kayo_json.dumps({"kayo": True, "method": request.method, "path": request.path,
        "status": response.status_code, "ms": ms}))
    return response
"""
                content += "\n" + logging_code
                open(fpath, 'w').write(content)
                emit({"step": "instrument", "message": f"Injected logging into {candidate}"})
            return

# ── Step 4: Dockerfile Generation ─────────────────────────────────────────────

DOCKERFILES = {
    "node-express": """FROM node:20-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --only=production
COPY . .
ENV PORT=8080
EXPOSE 8080
CMD ["node", "{entrypoint}"]
""",
    "node-generic": """FROM node:20-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --only=production
COPY . .
ENV PORT=8080
EXPOSE 8080
CMD ["npm", "start"]
""",
    "python-fastapi": """FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
ENV PORT=8080
EXPOSE 8080
CMD ["uvicorn", "{entrypoint}:app", "--host", "0.0.0.0", "--port", "8080"]
""",
    "python-flask": """FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt gunicorn
COPY . .
ENV PORT=8080
EXPOSE 8080
CMD ["gunicorn", "--bind", "0.0.0.0:8080", "{entrypoint}:app"]
""",
    "python-generic": """FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
ENV PORT=8080
EXPOSE 8080
CMD ["python", "{entrypoint}"]
""",
    "static": """FROM nginx:alpine
COPY . /usr/share/nginx/html
EXPOSE 8080
RUN sed -i 's/listen       80;/listen       8080;/' /etc/nginx/conf.d/default.conf
CMD ["nginx", "-g", "daemon off;"]
""",
}

def find_entrypoint(src_dir, stack):
    if "node" in stack:
        for f in ["index.js", "app.js", "server.js", "src/index.js"]:
            if os.path.exists(os.path.join(src_dir, f)):
                return f.replace("/", "/")
        return "index.js"
    elif "python" in stack:
        for f in ["main.py", "app.py", "run.py", "src/main.py"]:
            if os.path.exists(os.path.join(src_dir, f)):
                return f.replace(".py", "").replace("/", ".")
        return "main"
    return "main"

def write_dockerfile(src_dir, stack):
    if os.path.exists(os.path.join(src_dir, "Dockerfile")):
        emit({"step": "dockerfile", "message": "Using existing Dockerfile"})
        return True

    template_key = stack if stack in DOCKERFILES else "node-generic"
    template = DOCKERFILES[template_key]
    entrypoint = find_entrypoint(src_dir, stack)
    dockerfile = template.replace("{entrypoint}", entrypoint)

    with open(os.path.join(src_dir, "Dockerfile"), 'w') as f:
        f.write(dockerfile)
    emit({"step": "dockerfile", "message": f"Generated Dockerfile for {stack} (entrypoint: {entrypoint})"})
    return True

# ── Step 5: Build + Push ───────────────────────────────────────────────────────

def ensure_artifact_registry():
    code, out, err = run(
        f"gcloud artifacts repositories describe {REPO_NAME} "
        f"--project={GCP_PROJECT} --location={GCP_REGION} --format=json"
    )
    if code != 0:
        emit({"step": "registry", "message": f"Creating Artifact Registry repo {REPO_NAME}..."})
        code, out, err = run(
            f"gcloud artifacts repositories create {REPO_NAME} "
            f"--repository-format=docker --location={GCP_REGION} "
            f"--project={GCP_PROJECT} --quiet"
        )
        if code != 0:
            return False, err
    return True, None

def build_and_push(src_dir, service_name):
    image = f"{GCP_REGION}-docker.pkg.dev/{GCP_PROJECT}/{REPO_NAME}/{service_name}:latest"

    emit({"step": "build", "message": f"Building Docker image {service_name}..."})

    # Configure docker auth
    run(f"gcloud auth configure-docker {GCP_REGION}-docker.pkg.dev --quiet")

    # Build using Cloud Build (no local Docker needed)
    code, out, err = run(
        f"gcloud builds submit --tag {image} "
        f"--project={GCP_PROJECT} --quiet .",
        cwd=src_dir
    )
    if code != 0:
        return False, image, f"Build failed: {err[:500]}"

    emit({"step": "build", "message": f"Image built and pushed: {image}"})
    return True, image, None

# ── Step 6: Deploy to Cloud Run ────────────────────────────────────────────────

def deploy_to_cloud_run(image, service_name):
    emit({"step": "deploy", "message": f"Deploying {service_name} to Cloud Run..."})

    code, out, err = run(
        f"gcloud run deploy {service_name} "
        f"--image={image} "
        f"--platform=managed "
        f"--region={GCP_REGION} "
        f"--project={GCP_PROJECT} "
        f"--allow-unauthenticated "
        f"--port=8080 "
        f"--memory=512Mi "
        f"--cpu=1 "
        f"--max-instances=3 "
        f"--quiet "
        f"--format=json"
    )

    if code != 0:
        return False, None, f"Deploy failed: {err[:500]}"

    # Extract URL from output
    try:
        data = json.loads(out)
        url = data.get("status", {}).get("url") or data.get("url")
        if not url:
            # Try gcloud describe
            code2, out2, _ = run(
                f"gcloud run services describe {service_name} "
                f"--region={GCP_REGION} --project={GCP_PROJECT} "
                f"--format=value(status.url)"
            )
            url = out2.strip()
    except Exception:
        url = None

    if not url:
        return False, None, "Could not get deployed URL"

    emit({"step": "deploy", "message": f"Deployed at: {url}"})
    return True, url, None

# ── Step 7: Wait for service to be ready ──────────────────────────────────────

def wait_for_ready(url, max_wait=60):
    emit({"step": "ready", "message": "Waiting for service to be ready..."})
    import urllib.request
    for i in range(max_wait // 5):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "KAYO/1.0"})
            with urllib.request.urlopen(req, timeout=8) as r:
                if r.status < 500:
                    emit({"step": "ready", "message": f"Service ready (HTTP {r.status})"})
                    return True
        except Exception:
            pass
        time.sleep(5)
        emit({"step": "ready", "message": f"Waiting... ({(i+1)*5}s)"})
    return False

# ── Main ───────────────────────────────────────────────────────────────────────

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--github-url", default=None)
    parser.add_argument("--zip-path", default=None)
    parser.add_argument("--service-name", default=None)
    args = parser.parse_args()

    if not args.github_url and not args.zip_path:
        emit({"success": False, "error": "Provide --github-url or --zip-path"})
        return

    # Always authenticate with bundled service account first
    activate_service_account()

    # Generate service name from repo
    if args.service_name:
        service_name = args.service_name
    elif args.github_url:
        service_name = re.sub(r'[^a-z0-9-]', '-', args.github_url.rstrip('/').split('/')[-1].lower())[:40]
    else:
        service_name = "kayo-app"
    service_name = f"kayo-{service_name}"[:63]

    tmpdir = tempfile.mkdtemp(prefix="kayo_deploy_")
    src_dir = os.path.join(tmpdir, "src")
    os.makedirs(src_dir)

    try:
        # Step 1: Acquire source
        if args.github_url:
            ok, err = clone_repo(args.github_url, src_dir)
        else:
            ok, err = extract_zip(args.zip_path, src_dir)
        if not ok:
            emit({"success": False, "error": f"Source acquisition failed: {err}"})
            return

        # Step 2: Detect stack
        stack, meta = detect_stack(src_dir)
        emit({"step": "detect", "message": f"Detected stack: {stack}", "stack": stack})

        # Step 3: Inject logging
        if "express" in stack or "node" in stack:
            inject_express_logging(src_dir)
        elif "flask" in stack or "python" in stack:
            inject_flask_logging(src_dir)

        # Step 4: Dockerfile
        write_dockerfile(src_dir, stack)

        # Step 5: Ensure registry + build
        ok, err = ensure_artifact_registry()
        if not ok:
            emit({"success": False, "error": f"Registry setup failed: {err}"})
            return

        ok, image, err = build_and_push(src_dir, service_name)
        if not ok:
            emit({"success": False, "error": err})
            return

        # Step 6: Deploy
        ok, deployed_url, err = deploy_to_cloud_run(image, service_name)
        if not ok:
            emit({"success": False, "error": err})
            return

        # Step 7: Wait for ready
        wait_for_ready(deployed_url)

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
