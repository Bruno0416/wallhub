#!/usr/bin/env python3
"""Tiny local fixture server for emulator smoke tests (stdlib only, loopback only).
Serves static JSON/image fixtures so smoke tests never contact a real wallpaper provider."""
from __future__ import annotations

import argparse
import functools
import http.server
from pathlib import Path


def make_server(directory: Path, port: int, host: str = "127.0.0.1") -> http.server.ThreadingHTTPServer:
    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(directory))
    return http.server.ThreadingHTTPServer((host, port), handler)


def main(argv: list | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--dir", required=True)
    ap.add_argument("--host", default="127.0.0.1")
    ns = ap.parse_args(argv)
    d = Path(ns.dir)
    d.mkdir(parents=True, exist_ok=True)
    with make_server(d, ns.port, ns.host) as srv:
        print(f"serving {d} on {ns.host}:{ns.port}", flush=True)
        srv.serve_forever()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
