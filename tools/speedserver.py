#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 ZYVIX contributors
"""Optional local backend for a compatible ZYVIX HTTPS speed test.
Bind to loopback only; terminate TLS at an operator-controlled reverse proxy.
Rate-limit and restrict access at the proxy before exposing this to a network.
"""
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs
import os

MAX_DOWN = 12_000_000
MAX_UP = 4_000_000
# Random test bytes avoid artificially high results from transfer compression.
PAYLOAD = os.urandom(MAX_DOWN)

class Handler(BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(15)

    def log_message(self, fmt, *args):
        pass  # No application access log; the reverse proxy may log independently.

    def do_GET(self):
        u = urlparse(self.path)
        if u.path != "/__down":
            self.send_error(404); return
        try:
            size = int(parse_qs(u.query)["bytes"][0])
            if not 1 <= size <= MAX_DOWN:
                raise ValueError()
        except (ValueError, KeyError, IndexError):
            self.send_error(400); return
        self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Length", str(size))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(memoryview(PAYLOAD)[:size])

    def do_POST(self):
        if urlparse(self.path).path != "/__up":
            self.send_error(404); return
        try:
            size = int(self.headers["Content-Length"])
            if not 1 <= size <= MAX_UP:
                raise ValueError()
        except (TypeError, ValueError):
            self.send_error(413); return
        remaining = size
        while remaining:
            chunk = self.rfile.read(min(remaining, 32768))
            if not chunk:
                self.send_error(400); return
            remaining -= len(chunk)
        self.send_response(200)
        self.send_header("Content-Length", "0")
        self.send_header("Cache-Control", "no-store")
        self.end_headers()

if __name__ == "__main__":
    HTTPServer(("127.0.0.1", 8765), Handler).serve_forever()
