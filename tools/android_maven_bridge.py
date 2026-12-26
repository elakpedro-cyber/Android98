#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
# Optional loopback-only cache of the official Maven repositories.
import http.server, urllib.request, urllib.error, pathlib, os, re, threading, shutil
from urllib.parse import urlsplit
root=pathlib.Path(__file__).resolve().parents[1]/'build'/'android-material'/'maven-cache'
root.mkdir(exist_ok=True)
bases={'google':'https://dl.google.com/dl/android/maven2/', 'central':'https://repo.maven.apache.org/maven2/'}
locks={}; guard=threading.Lock()
class Bridge(http.server.BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def do_GET(self): self.send(False)
    def do_HEAD(self): self.send(True)
    def send(self,head):
        path=urlsplit(self.path).path.lstrip('/')
        if not re.fullmatch(r'(google|central)/[A-Za-z0-9._+/-]+',path) or '..' in path.split('/'):
            self.send_error(400);return
        group,rel=path.split('/',1)
        f=root/path
        with guard: lock=locks.setdefault(path,threading.Lock())
        with lock:
            if not f.exists():
                try:
                    r=urllib.request.urlopen(bases[group]+rel,timeout=60)
                    f.parent.mkdir(parents=True,exist_ok=True)
                    tmp=f.with_suffix(f.suffix+'.tmp')
                    with r, tmp.open('wb') as o: shutil.copyfileobj(r,o)
                    tmp.replace(f)
                except urllib.error.HTTPError as e:
                    self.send_error(e.code); return
                except Exception as e:
                    print('fetch failed',path,type(e).__name__,flush=True)
                    self.send_error(502); return
        try:
            self.send_response(200);self.send_header('Content-Length',str(f.stat().st_size));self.end_headers()
            if not head:
                with f.open('rb') as r: shutil.copyfileobj(r,self.wfile)
        except (BrokenPipeError,ConnectionResetError): pass
server=http.server.ThreadingHTTPServer(('127.0.0.1',18765),Bridge)
print('Maven bridge listening on loopback',flush=True)
import subprocess,sys
threading.Thread(target=server.serve_forever,daemon=True).start()
try:
    args=sys.argv[1:]
    print("Starting Gradle via loopback cache",flush=True)
    proc=subprocess.run(args)
    sys.exit(proc.returncode)
finally: server.shutdown()


