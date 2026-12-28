import hashlib, json, struct, zlib
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs

def png(w=300, h=450):
    raw = b"".join(b"\x00" + b"".join(bytes([x * 255 // w, y * 255 // h, 160]) for x in range(w)) for y in range(h))
    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")

class H(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path.startswith("/update/"):
            apk = open("update.apk", "rb").read()
            if self.path.endswith("json"):
                apk = json.dumps({"versionCode": 999, "versionName": "99.0",
                                  "sha256": hashlib.sha256(apk).hexdigest()}).encode()
            print("UPDATE", self.path, flush=True)
            self.send_response(200)
            self.send_header("Content-Length", str(len(apk)))
            self.end_headers()
            self.wfile.write(apk)
            return
        if self.path.startswith("/img/"):
            b = png()
            print("IMG", self.path, flush=True)
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(b)))
            self.end_headers()
            self.wfile.write(b)
            return
        q = parse_qs(urlparse(self.path).query)
        a = (q.get("action") or [""])[0]
        if a == "get_live_categories":
            r = [{"category_id": "1", "category_name": "Esportes"}, {"category_id": "2", "category_name": "Filmes"}]
        elif a == "get_live_streams":
            r = [{"stream_id": 100 + i, "name": "Canal %02d HD" % i, "category_id": str(1 + i % 2)} for i in range(80)]
        elif a == "get_vod_categories":
            r = [{"category_id": "7", "category_name": "Acao"}]
        elif a == "get_vod_streams":
            r = [{"stream_id": 500 + i, "name": "Filme de teste numero %d" % i, "category_id": "7",
                  "container_extension": "mp4", "stream_icon": "http://10.0.2.2:8099/img/%d.png" % i} for i in range(60)]
        elif a == "get_series_categories":
            r = [{"category_id": "9", "category_name": "Drama"}]
        elif a == "get_series":
            r = [{"series_id": 900 + i, "name": "Serie de teste numero %d" % i, "category_id": "9",
                  "cover": "http://10.0.2.2:8099/img/s%d.png" % i} for i in range(20)]
        elif a == "get_series_info":
            r = {"episodes": {str(sn): [{"id": str(7000 + sn * 10 + e), "title": "Episodio %d" % e, "episode_num": e,
                                         "season": sn, "container_extension": "mp4"} for e in range(1, 5)] for sn in (1, 2, 3)}}
        elif a == "get_short_epg":
            import base64, time
            t = int(time.time())
            r = {"epg_listings": [{"title": base64.b64encode(("Programa %d" % k).encode()).decode(),
                                   "start_timestamp": t + (k - 1) * 3600 - 600, "stop_timestamp": t + k * 3600 - 600}
                                  for k in range(1, 5)]}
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
