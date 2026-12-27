"""The Android smoke-test server, plus real (tiny) video for live, movie and episode URLs."""
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
source = open(os.path.join(HERE, "..", "..", ".github", "mock_xtream.py"), encoding="utf-8").read()
source = source.replace("10.0.2.2", "127.0.0.1").replace("HTTPServer((", "Server((")

from http.server import ThreadingHTTPServer as Server  # noqa: E402

VIDEO = open(os.path.join(HERE, "sample.ts"), "rb").read()
source = source.replace("    def do_GET(self):\n", """    def do_GET(self):
        if re.match(r"/(live|movie|series)/", self.path):
            try:
                self.send_response(200)
                self.send_header("Content-Type", "video/mp2t")
                self.send_header("Content-Length", str(len(VIDEO)))
                self.end_headers()
                self.wfile.write(VIDEO)
            except OSError:
                pass
            return
""", 1)
exec(compile(source, "mock_xtream", "exec"))
