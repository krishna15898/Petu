"""Local llama.cpp or an explicitly selected private chat-completion endpoint."""

import hashlib
import json
import os
import shutil
import socket
import subprocess
import tarfile
import tempfile
import time
import tomllib
from contextlib import contextmanager
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener, urlopen

HERE = Path(__file__).resolve().parent
LOCK = tomllib.loads((HERE / "config/models.lock").read_text())
CACHE = Path(os.getenv("XDG_CACHE_HOME", Path.home() / ".cache")) / "petu-review"


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


# Loopback requests contain source snippets. Never forward them to an HTTP proxy.
LOCAL = build_opener(ProxyHandler({}), NoRedirect())
REMOTE = build_opener(NoRedirect())


def verify(path, digest):
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != digest:
            raise ValueError("review download checksum mismatch")


def download(url, digest):
    CACHE.mkdir(parents=True, exist_ok=True)
    target = CACHE / url.split("/")[-1]
    if not target.exists():
        with tempfile.NamedTemporaryFile(dir=CACHE, delete=False) as tmp:
            try:
                with urlopen(url, timeout=120) as response:
                    shutil.copyfileobj(response, tmp)
                tmp.flush()
                verify(Path(tmp.name), digest)
                os.replace(tmp.name, target)
            finally:
                Path(tmp.name).unlink(missing_ok=True)
    else:
        verify(target, digest)
    return target


def assets(size):
    runtime = LOCK["runtime"]
    build = runtime["build"]
    archive = download(
        f"https://github.com/ggml-org/llama.cpp/releases/download/{build}/llama-{build}-bin-ubuntu-x64.tar.gz",
        runtime["sha256"],
    )
    lock = LOCK[size]
    model = download(
        f"https://huggingface.co/Qwen/Qwen2.5-Coder-{size}B-Instruct-GGUF/resolve/{lock['revision']}/qwen2.5-coder-{size}b-instruct-q4_k_m.gguf",
        lock["sha256"],
    )
    return archive, model


@contextmanager
def server(size, endpoint=None):
    if endpoint:
        url = urlsplit(endpoint)
        if url.scheme != "https" and not (
            url.scheme == "http" and url.hostname in ("localhost", "127.0.0.1", "::1")
        ):
            raise ValueError("Use HTTPS or loopback")
        yield endpoint.rstrip("/")
        return
    archive, model = assets(size)
    with tempfile.TemporaryDirectory() as tmp:
        with tarfile.open(archive) as bundle:
            bundle.extractall(tmp, filter="data")
        binary = Path(tmp) / ("llama-" + LOCK["runtime"]["build"]) / "llama-server"
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = str(sock.getsockname()[1])
        url = f"http://127.0.0.1:{port}"
        proc = subprocess.Popen(
            [
                binary,
                "-t",
                "2",
                "-tb",
                "2",
                "-m",
                model,
                "-c",
                "8192",
                "-np",
                "1",
                "--host",
                "127.0.0.1",
                "--port",
                port,
                "--no-webui",
            ],
            env={"HOME": tmp, "PATH": os.defpath},
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        try:
            for _ in range(120):
                if proc.poll() is not None:
                    raise RuntimeError("llama-server failed to start")
                try:
                    with LOCAL.open(url + "/health", timeout=1):
                        break
                except OSError:
                    time.sleep(0.5)
            else:
                raise TimeoutError("model startup")
            yield url + "/v1"
        finally:
            proc.terminate()
            try:
                proc.wait(timeout=5)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()


def complete(url, model, system, data, schema, timeout=100):
    body = dict(
        model=model,
        temperature=0,
        max_tokens=256,
        messages=[
            dict(role="system", content=system),
            dict(role="user", content=json.dumps(data, ensure_ascii=False)),
        ],
        response_format={
            "type": "json_schema",
            "json_schema": {"name": "review", "strict": True, "schema": schema},
        },
    )
    headers = {"Content-Type": "application/json"}
    if os.getenv("PETU_REVIEW_API_KEY") and os.getenv("PETU_REVIEW_ENDPOINT", "").rstrip("/") == url:
        headers["Authorization"] = "Bearer " + os.environ["PETU_REVIEW_API_KEY"]
    client = LOCAL if urlsplit(url).hostname in ("localhost", "127.0.0.1", "::1") else REMOTE
    with client.open(
        Request(url + "/chat/completions", json.dumps(body).encode(), headers), timeout=timeout
    ) as reply:
        result = json.loads(reply.read(65536))["choices"][0]
    if result["finish_reason"] != "stop":
        raise ValueError("truncated inference")
    return json.loads(result["message"]["content"])
