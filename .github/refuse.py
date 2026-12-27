import http.server,sys,time,threading
mode=sys.argv[2];n=int(sys.argv[3]) if len(sys.argv)>3 else 10**9;c=0;t0=time.time()
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        global c;c+=1
        sys.stderr.write(f"{time.time()-t0:.1f}s #{c} {s.command} {s.path[-40:]}\n");sys.stderr.flush()
        if mode=="hang": time.sleep(60);return
        if mode=="reset": s.connection.close();return
        s.send_response(int(mode));s.send_header("Content-Length","0");s.end_headers()
    do_HEAD=do_GET
    def log_message(s,*a):pass
http.server.ThreadingHTTPServer(("127.0.0.1",int(sys.argv[1])),H).serve_forever()
