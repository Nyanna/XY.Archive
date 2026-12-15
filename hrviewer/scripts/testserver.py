#!/usr/bin/env python3
"""Kleiner lokaler Static-Server.

Aufruf: python3 serve.py [verzeichnis] [-p PORT] [-b HOST]
"""
import argparse
import functools
import http.server
import os


class Handler(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        # Kein Caching, praktisch zum Testen
        self.send_header("Cache-Control", "no-store")
        super().end_headers()


def main():
    p = argparse.ArgumentParser()
    p.add_argument("directory", nargs="?", default="./statics")
    p.add_argument("-p", "--port", type=int, default=8000)
    p.add_argument("-b", "--bind", default="127.0.0.1")
    a = p.parse_args()

    root = os.path.abspath(a.directory)
    handler = functools.partial(Handler, directory=root)
    with http.server.ThreadingHTTPServer((a.bind, a.port), handler) as srv:
        print(f"Serving {root} on http://{a.bind}:{a.port}  (Ctrl+C zum Beenden)")
        try:
            srv.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()