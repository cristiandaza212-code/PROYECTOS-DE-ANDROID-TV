import tkinter as tk
from tkinter import ttk, messagebox
from PIL import Image, ImageTk
import socket, socketserver, threading, queue, secrets, hmac, ipaddress
import json, urllib.request, urllib.parse, io, time, re

PORT=8765
def private_ip(s):
    try:
        ip=ipaddress.IPv4Address(s)
        return any(ip in ipaddress.IPv4Network(n) for n in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16"))
    except ValueError: return False

def local_ip():
    try:
        with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
            s.connect(("192.168.0.1",9))
            ip=s.getsockname()[0]
            return ip if private_ip(ip) else ""
    except OSError: return ""

def get_json(url,token=""):
    req=urllib.request.Request(url,headers={"Accept":"application/json",**({"Authorization":"Bearer "+token} if token else {})})
    with urllib.request.urlopen(req,timeout=10) as res:
        return json.loads(res.read(2_000_000))

def tmdb_search(title,kind,token):
    query=urllib.parse.urlencode({"query":title,"language":"es-ES","include_adult":"false"})
    data=get_json("https://api.themoviedb.org/3/search/"+kind+"?"+query,token)
    matches=[]
    for item in data.get("results",[])[:15]:
        if item.get("adult"): continue
        name=item.get("title") or item.get("name") or ""
        date=item.get("release_date") or item.get("first_air_date") or ""
        path=item.get("poster_path") or ""
        poster="https://image.tmdb.org/t/p/w500"+path if re.fullmatch(r"/[A-Za-z0-9_.-]+\.(jpg|png)",path) else ""
        matches.append({"name":name,"year":date[:4],"poster":poster,"url":f"https://www.themoviedb.org/{kind}/{int(item['id'])}","kind":kind})
    return matches

class Receiver(socketserver.TCPServer):
    allow_reuse_address=True
class Handler(socketserver.StreamRequestHandler):
    def handle(self):
        self.request.settimeout(2)
        try:
            if not private_ip(self.client_address[0]): return
            data=json.loads(self.rfile.readline(2048))
            if not hmac.compare_digest(str(data.get("token","")),self.server.token): return
            sid=str(data.get("session",""))
            pos=data.get("position")
            state=data.get("state")
            pending=data.get("pending")
            if not re.fullmatch(r"[a-f0-9-]{36}",sid) or type(pos)!=int or not -1<=pos<=86400000 or not isinstance(state,str) or len(state)>80 or type(pending)!=bool: return
            try: self.server.events.put_nowait((sid,pos,state,pending))
            except queue.Full: return
            self.wfile.write(b"OK\n")
        except (OSError,ValueError,TypeError,AttributeError): pass

class App:
    def __init__(self,root):
        self.root=root;root.title("My Life Movies 0.4.0");root.geometry("840x650");root.minsize(740,580)
        root.configure(bg="#14141a")
        style=ttk.Style();style.theme_use("clam")
        style.configure(".",background="#202028",foreground="#eeeeef",fieldbackground="#292933")
        style.configure("TEntry",foreground="#fff",insertcolor="#fff")
        style.configure("TButton",background="#393345",foreground="#fff",padding=6)
        style.map("TButton",background=[("active","#65518c")])
        style.configure("TLabel",background="#202028",foreground="#eee")
        self.events=queue.Queue(maxsize=64);self.ui=queue.Queue();self.server=None;self.last=0;self.seen=set();self.pending=None;self.matches=[];self.chosen=None;self.img=None;self.search_id=0
        self.ip=tk.StringVar(value=local_ip());self.code=tk.StringVar(value="Sin conexión");self.status=tk.StringVar(value="TV desconectada");self.title=tk.StringVar();self.kind=tk.StringVar(value="Película");self.season=tk.StringVar(value="1");self.episode=tk.StringVar(value="1");self.token=tk.StringVar();self.webhook=tk.StringVar();self.note=tk.StringVar(value="Configura la conexión o registra manualmente.")
        outer=ttk.Frame(root,padding=16);outer.pack(fill="both",expand=True)
        ttk.Label(outer,text="MY LIFE MOVIES  /  WINDOWS",font=("Segoe UI",20,"bold")).pack(anchor="w")
        pair=ttk.Frame(outer);pair.pack(fill="x",pady=8)
        ttk.Label(pair,text="IP del PC:").pack(side="left")
        ttk.Entry(pair,textvariable=self.ip,width=16).pack(side="left",padx=4)
        ttk.Button(pair,text="Conectar TV",command=self.start).pack(side="left",padx=4)
        ttk.Button(pair,text="Desconectar",command=self.stop).pack(side="left")
        ttk.Label(outer,textvariable=self.code).pack(anchor="w")
        ttk.Label(outer,textvariable=self.status,font=("Segoe UI",15,"bold")).pack(anchor="w",pady=8)
        form=ttk.Frame(outer);form.pack(fill="x")
        ttk.Label(form,text="Token autorizado TMDb:").grid(row=0,column=0,sticky="w")
        ttk.Entry(form,textvariable=self.token,show="*",width=45).grid(row=0,column=1,columnspan=3,sticky="ew",pady=3)
        ttk.Label(form,text="Webhook privado Discord:").grid(row=1,column=0,sticky="w")
        ttk.Entry(form,textvariable=self.webhook,show="*").grid(row=1,column=1,columnspan=3,sticky="ew",pady=3)
        ttk.Label(form,text="Título:").grid(row=2,column=0,sticky="w")
        self.title_entry=ttk.Entry(form,textvariable=self.title);self.title_entry.grid(row=2,column=1,sticky="ew",pady=3);self.title_entry.bind("<Return>",lambda e:self.search())
        ttk.Combobox(form,textvariable=self.kind,values=["Película","Serie"],state="readonly",width=10).grid(row=2,column=2,padx=5)
        ttk.Button(form,text="Buscar portada",command=self.search).grid(row=2,column=3)
        ttk.Label(form,text="Si es serie: temporada / episodio").grid(row=3,column=0,sticky="w")
        seasonrow=ttk.Frame(form);seasonrow.grid(row=3,column=1,sticky="w")
        ttk.Entry(seasonrow,textvariable=self.season,width=5).pack(side="left");ttk.Entry(seasonrow,textvariable=self.episode,width=5).pack(side="left",padx=5)
        form.columnconfigure(1,weight=1)
        middle=ttk.Frame(outer);middle.pack(fill="both",expand=True,pady=8)
        self.list=tk.Listbox(middle,bg="#292933",fg="#fff",selectbackground="#65518c",font=("Segoe UI",11),exportselection=False);self.list.pack(side="left",fill="both",expand=True);self.list.bind("<<ListboxSelect>>",self.select)
        self.poster=ttk.Label(middle,text="Sin portada",anchor="center",width=24);self.poster.pack(side="right",fill="y",padx=8)
        controls=ttk.Frame(outer);controls.pack(fill="x")
        self.publish=ttk.Button(controls,text="Confirmar y publicar",command=self.send);self.publish.pack(side="left")
        ttk.Button(controls,text="Descartar / nuevo registro",command=self.clear).pack(side="left",padx=8)
        ttk.Label(outer,textvariable=self.note,wraplength=770).pack(anchor="w",pady=4)
        ttk.Label(outer,text="This product uses the TMDB API but is not endorsed or certified by TMDB.").pack(anchor="w")
        root.protocol("WM_DELETE_WINDOW",self.close);root.after(250,self.tick)
    def start(self):
        if self.server: return
        host=self.ip.get().strip()
        if not private_ip(host): messagebox.showerror("Conexión","Introduce la IPv4 privada de tu PC.");return
        try:
            server=Receiver((host,PORT),Handler);server.token=secrets.token_hex(12);server.events=self.events
        except OSError: messagebox.showerror("Conexión","No se pudo abrir la conexión en esa IP y puerto.");return
        self.server=server;self.last=0;self.seen.clear()
        self.code.set("Código TV: "+server.token+"   |   Puerto 8765")
        threading.Thread(target=server.serve_forever,daemon=True).start()
        self.status.set("Esperando que inicies el seguimiento en tu TV")
    def stop(self):
        if self.server:
            srv=self.server;self.server=None
            threading.Thread(target=lambda:(srv.shutdown(),srv.server_close()),daemon=True).start()
        self.code.set("Sin conexión");self.status.set("TV desconectada");self.last=0
        while not self.events.empty():
            try:self.events.get_nowait()
            except queue.Empty:break
    def close(self): self.stop();self.root.destroy()
    def tick(self):
        while not self.events.empty():
            sid,pos,state,pending=self.events.get_nowait()
            if not self.server: continue
            self.last=time.monotonic()
            duration=max(0,pos//1000);clock=f"{duration//3600:02d}:{duration//60%60:02d}:{duration%60:02d}" if pos>=0 else "--:--:--"
            self.status.set("Netflix  |  "+state+"  |  "+clock)
            if pending and sid not in self.seen:
                self.seen.add(sid);self.pending=sid;self.note.set("Posible final: escribe el título y confirma que terminaste. Si no, descarta.");self.title_entry.focus_set()
        if self.server and self.last and time.monotonic()-self.last>12 and not self.pending:self.status.set("Sin datos recientes de la TV")
        while not self.ui.empty():
            fn=self.ui.get_nowait();fn()
        self.root.after(250,self.tick)
    def clear(self):
        self.pending=None;self.title.set("");self.chosen=None;self.matches=[];self.list.delete(0,"end");self.search_id+=1;self.img=None;self.poster.configure(image="",text="Sin portada");self.note.set("Registro descartado. Inicia otro seguimiento en la TV si quieres.")
    def search(self):
        title=self.title.get().strip();kind="movie" if self.kind.get()=="Película" else "tv";token=self.token.get().strip()
        if not title or not token:self.note.set("Escribe un título y usa un token TMDb autorizado. Sin token puedes publicar solo texto.");return
        self.search_id+=1;sid=self.search_id;self.chosen=None;self.matches=[];self.list.delete(0,"end");self.poster.configure(image="",text="Buscando...");self.note.set("Buscando coincidencias...")
        def run():
            try:
                found=tmdb_search(title,kind,token)
                self.ui.put(lambda:self.show_matches(sid,found))
            except Exception:self.ui.put(lambda:self.note.set("No se pudo buscar. Revisa el token y la conexión.") if sid==self.search_id else None)
        threading.Thread(target=run,daemon=True).start()
    def show_matches(self,sid,found):
        if sid!=self.search_id:return
        self.matches=found
        for m in found:self.list.insert("end",m["name"]+" ("+m["year"]+")")
        self.poster.configure(image="",text="Selecciona una coincidencia")
        self.note.set("Selecciona el resultado correcto." if found else "Sin coincidencias. Puedes registrar el título sin portada.")
    def select(self,event):
        sel=self.list.curselection()
        if not sel:return
        item=self.matches[sel[0]];self.chosen=item;self.title.set(item["name"]);self.poster.configure(image="",text="Cargando portada...")
        if not item["poster"]:self.poster.configure(text="Sin portada");return
        def run():
            try:
                with urllib.request.urlopen(item["poster"],timeout=10) as res: raw=res.read(4_000_000)
                img=Image.open(io.BytesIO(raw));img.thumbnail((220,300));img.load()
                self.ui.put(lambda:self.show_image(item,img))
            except Exception:self.ui.put(lambda:self.poster.configure(text="Portada no disponible") if self.chosen is item else None)
        threading.Thread(target=run,daemon=True).start()
    def show_image(self,item,img):
        if self.chosen is item:self.img=ImageTk.PhotoImage(img);self.poster.configure(image=self.img,text="")
    def send(self):
        title=self.title.get().strip()[:200];kind=self.kind.get();webhook=self.webhook.get().strip()
        u=urllib.parse.urlsplit(webhook)
        if not title or u.scheme!="https" or u.netloc!="discord.com" or not re.fullmatch(r"/api/webhooks/\d+/[\w-]+",u.path) or u.query or u.fragment:
            messagebox.showerror("Registro","Escribe el título y configura un webhook HTTPS válido de tu canal privado.");return
        item=self.chosen if self.chosen and self.chosen["name"]==title and self.chosen["kind"]==("movie" if kind=="Película" else "tv") else None
        desc="Vista en Netflix" if kind=="Película" else "Episodio visto en Netflix"
        if kind=="Serie":
            if not self.season.get().isdigit() or not self.episode.get().isdigit() or int(self.episode.get())<1:
                messagebox.showerror("Registro","Introduce temporada y episodio válidos.");return
            desc+=f" | Temporada {self.season.get()} · Episodio {self.episode.get()}"
        if not messagebox.askyesno("Confirmar","¿Confirmas que tú terminaste "+title+" y quieres publicar el registro en tu canal privado?"):return
        embed={"title":title,"description":desc,"color":0xE50914}
        if item:
            embed["url"]=item["url"];embed["footer"]={"text":"Datos y portada: TMDb"}
            if item["poster"]:embed["image"]={"url":item["poster"]}
        payload=json.dumps({"embeds":[embed],"allowed_mentions":{"parse":[]}}).encode()
        self.publish.state(["disabled"]);self.note.set("Enviando registro...")
        def run():
            try:
                req=urllib.request.Request(webhook,data=payload,headers={"Content-Type":"application/json","User-Agent":"MyLifeMovies/0.4"},method="POST")
                with urllib.request.urlopen(req,timeout=10) as r: pass
                self.ui.put(lambda:self.sent(True))
            except Exception:self.ui.put(lambda:self.sent(False))
        threading.Thread(target=run,daemon=True).start()
    def sent(self,ok):
        self.publish.state(["!disabled"])
        if ok:self.clear();self.note.set("Registro publicado.")
        else:self.note.set("No se confirmó el envío. Revisa Discord antes de reintentar.")

if __name__=="__main__":
    root=tk.Tk();App(root);root.mainloop()
