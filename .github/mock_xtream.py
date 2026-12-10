import json
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs

class H(BaseHTTPRequestHandler):
    def do_GET(self):
        q = parse_qs(urlparse(self.path).query)
        a = (q.get("action") or [""])[0]
        if a == "get_live_categories":
            r = [{"category_id": "1", "category_name": "Esportes"}, {"category_id": "2", "category_name": "Filmes"}]
        elif a == "get_live_streams":
            r = [{"stream_id": 100 + i, "name": "Canal %02d HD" % i, "category_id": str(1 + i % 2)} for i in range(80)]
        elif a == "get_short_epg":
            r = {"epg_listings": []}
        elif a:
            r = []
        else:
            r = {"user_info": {"auth": 1, "status": "Active"}, "server_info": {}}
        b = json.dumps(r).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)
    def log_message(self, *a): pass

HTTPServer(("0.0.0.0", 8099), H).serve_forever()
