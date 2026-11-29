import tkinter as tk
from tkinter import messagebox
import customtkinter as ctk
import webbrowser
from PIL import Image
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

def get_json(url):
    req=urllib.request.Request(url,headers={"Accept":"application/json","User-Agent":"MyLifeMovies/0.4.1"})
    with urllib.request.urlopen(req,timeout=10) as res:
        return json.loads(res.read(2_000_000))

def poster_url(value):
    u=urllib.parse.urlsplit(value or "")
    if u.scheme=="https" and u.hostname in ("m.media-amazon.com","ia.media-imdb.com","images-na.ssl-images-amazon.com","static.tvmaze.com"):
        return value
    return ""

def search_titles(title,kind,token):
    matches=[]
    if kind=="movie":
        data=get_json("https://www.omdbapi.com/?"+urllib.parse.urlencode({"apikey":token,"s":title,"type":"movie","r":"json"}))
        if data.get("Response")=="False" and data.get("Error")!="Movie not found!":
            raise ValueError("OMDb no disponible")
        for item in data.get("Search",[])[:15]:
            iid=item.get("imdbID","")
            if not re.fullmatch(r"tt[0-9]+",iid): continue
            matches.append({"name":item.get("Title",""),"year":item.get("Year",""),"poster":poster_url(item.get("Poster")),"url":"https://www.imdb.com/title/"+iid+"/","kind":"movie","source":"OMDb"})
    else:
        data=get_json("https://api.tvmaze.com/search/shows?"+urllib.parse.urlencode({"q":title}))
        for entry in data[:15]:
            item=entry.get("show",{})
            if item.get("type")=="Adult":continue
            img=item.get("image") or {}
            url=item.get("url","")
            if not url.startswith("https://www.tvmaze.com/"): url="https://www.tvmaze.com/shows/"+str(int(item["id"]))
            matches.append({"name":item.get("name",""),"year":(item.get("premiered") or "")[:4],"poster":poster_url(img.get("original") or img.get("medium")),"url":url,"kind":"tv","source":"TVmaze"})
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
        self.root=root;root.title("My Life Movies · 0.4.1");root.geometry("1060x690");root.minsize(820,620)
        ctk.set_appearance_mode("dark");ctk.set_default_color_theme("blue")
        bg="#111119";panel="#1b1b28";field="#242432";border="#40374f";purple="#7546d9";hover="#8d61ed";muted="#a7a3b8";white="#f7f4fc"
        root.configure(fg_color=bg)
        self.events=queue.Queue(maxsize=64);self.ui=queue.Queue();self.server=None;self.last=0;self.seen=set();self.pending=None;self.matches=[];self.chosen=None;self.img=None;self.search_id=0
        self.ip=tk.StringVar(value=local_ip());self.code=tk.StringVar(value="Sin conexión");self.status=tk.StringVar(value="TV desconectada");self.title=tk.StringVar();self.kind=tk.StringVar(value="Película");self.season=tk.StringVar(value="1");self.episode=tk.StringVar(value="1");self.token=tk.StringVar();self.webhook=tk.StringVar();self.note=tk.StringVar(value="Conecta tu TV o registra un título manualmente.")
        def label(parent,text="",**kwargs):
            return ctk.CTkLabel(parent,text=text,text_color=kwargs.pop("text_color",white),font=kwargs.pop("font",("Segoe UI",13)),**kwargs)
        def frame(parent,color=panel):
            return ctk.CTkFrame(parent,fg_color=color,corner_radius=12,border_width=1,border_color=border)
        def entry(parent,var,width=140,secret=False,placeholder=""):
            return ctk.CTkEntry(parent,textvariable=var,width=width,height=34,corner_radius=8,fg_color=field,border_color=border,text_color=white,show="*" if secret else "",placeholder_text=placeholder)
        def button(parent,text,command,primary=False,width=120):
            return ctk.CTkButton(parent,text=text,command=command,width=width,height=34,corner_radius=9,fg_color=purple if primary else field,hover_color=hover if primary else "#393249",border_width=0 if primary else 1,border_color=border,text_color=white,font=("Segoe UI",13,"bold"))
        outer=ctk.CTkFrame(root,fg_color="transparent");outer.pack(fill="both",expand=True,padx=20,pady=14)
        head=ctk.CTkFrame(outer,fg_color="transparent");head.pack(fill="x",pady=(0,8))
        label(head,"MY LIFE MOVIES",font=("Segoe UI",26,"bold")).pack(side="left")
        label(head," / WINDOWS",font=("Segoe UI",23,"bold"),text_color="#b68aff").pack(side="left")
        label(head,"v0.4.1",text_color=muted).pack(side="right")
        pair=ctk.CTkFrame(outer,fg_color="transparent");pair.pack(fill="x",pady=(0,8))
        label(pair,"IP del PC",text_color=muted).pack(side="left",padx=(0,6))
        entry(pair,self.ip,138).pack(side="left",padx=(0,8))
        button(pair,"Conectar TV",self.start,True).pack(side="left",padx=(0,8))
        button(pair,"Desconectar",self.stop).pack(side="left")
        self.code_entry=ctk.CTkEntry(pair,textvariable=self.code,state="readonly",width=290,height=34,corner_radius=8,fg_color=field,border_color=border,font=("Segoe UI",12))
        self.code_entry.pack(side="right",fill="x",expand=True,padx=(12,0))
        status_box=frame(outer,"#292139");status_box.pack(fill="x",pady=(0,10))
        label(status_box,textvariable=self.status,font=("Segoe UI",16,"bold"),anchor="w").pack(fill="x",padx=14,pady=8)
        form=frame(outer);form.pack(fill="x",pady=(0,10))
        form.columnconfigure(1,weight=1)
        label(form,"Clave OMDb",anchor="w",text_color=muted).grid(row=0,column=0,sticky="w",padx=12,pady=(10,3))
        entry(form,self.token,secret=True).grid(row=0,column=1,columnspan=3,sticky="ew",padx=(0,12),pady=(10,3))
        label(form,"Webhook Discord",anchor="w",text_color=muted).grid(row=1,column=0,sticky="w",padx=12,pady=3)
        entry(form,self.webhook,secret=True).grid(row=1,column=1,columnspan=3,sticky="ew",padx=(0,12),pady=3)
        label(form,"Título",anchor="w",text_color=muted).grid(row=2,column=0,sticky="w",padx=12,pady=3)
        self.title_entry=entry(form,self.title);self.title_entry.grid(row=2,column=1,sticky="ew",pady=3);self.title_entry.bind("<Return>",lambda e:self.search())
        ctk.CTkOptionMenu(form,variable=self.kind,values=["Película","Serie"],width=116,height=34,corner_radius=8,fg_color=field,button_color="#55436f",button_hover_color=purple,dropdown_fg_color=panel,dropdown_hover_color="#4c396e").grid(row=2,column=2,padx=8)
        button(form,"Buscar portada",self.search,True,135).grid(row=2,column=3,padx=(0,12))
        label(form,"Temporada / episodio",anchor="w",text_color=muted).grid(row=3,column=0,sticky="w",padx=12,pady=(3,10))
        seasonrow=ctk.CTkFrame(form,fg_color="transparent");seasonrow.grid(row=3,column=1,sticky="w",pady=(3,10))
        entry(seasonrow,self.season,55).pack(side="left");entry(seasonrow,self.episode,55).pack(side="left",padx=8)
        label(seasonrow,"Solo para series",text_color=muted).pack(side="left")
        middle=ctk.CTkFrame(outer,fg_color="transparent");middle.pack(fill="both",expand=True,pady=(0,10))
        results=frame(middle);results.pack(side="left",fill="both",expand=True,padx=(0,10))
        label(results,"Resultados de búsqueda",font=("Segoe UI",15,"bold")).pack(anchor="w",padx=12,pady=(8,4))
        self.list=tk.Listbox(results,bg=panel,fg=white,selectbackground="#5a3b89",selectforeground=white,font=("Segoe UI",13),exportselection=False,relief="flat",borderwidth=0,highlightthickness=0,activestyle="none")
        self.list.pack(fill="both",expand=True,padx=12,pady=(4,12));self.list.bind("<<ListboxSelect>>",self.select)
        self.list.insert("end","Escribe un título para buscar.")
        poster_panel=frame(middle);poster_panel.pack(side="right",fill="y")
        label(poster_panel,"Portada",font=("Segoe UI",15,"bold")).pack(anchor="w",padx=12,pady=(8,4))
        self.poster=ctk.CTkLabel(poster_panel,text="Sin portada",text_color=muted,fg_color="#252135",corner_radius=10,width=210,height=240)
        self.poster.pack(fill="both",expand=True,padx=12,pady=(4,8))
        self.source=label(poster_panel,"OMDb / TVmaze",text_color=muted);self.source.pack(padx=8,pady=(0,8));self.source.bind("<Button-1>",lambda e:self.open_source())
        controls=ctk.CTkFrame(outer,fg_color="transparent");controls.pack(fill="x")
        self.publish=button(controls,"Confirmar y publicar",self.send,True,195);self.publish.pack(side="left")
        button(controls,"Descartar / nuevo registro",self.clear,False,200).pack(side="left",padx=8)
        label(outer,textvariable=self.note,wraplength=780,anchor="w",text_color=muted).pack(fill="x",pady=(5,0))
        root.protocol("WM_DELETE_WINDOW",self.close);root.after(250,self.tick)
    def open_source(self):
        if self.chosen:webbrowser.open(self.chosen["url"])
    def start(self):
        if self.server: return
        host=self.ip.get().strip()
        if not private_ip(host): messagebox.showerror("Conexión","Introduce la IPv4 privada de tu PC.");return
        try:
            server=Receiver((host,PORT),Handler);server.token=secrets.token_hex(12);server.events=self.events
        except OSError: messagebox.showerror("Conexión","No se pudo abrir la conexión en esa IP y puerto.");return
        self.server=server;self.last=0;self.seen.clear()
        self.code.set(server.token)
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
        self.pending=None;self.title.set("");self.chosen=None;self.matches=[];self.list.delete(0,"end");self.search_id+=1;self.img=None;self.poster.configure(image=None,text="Sin portada");self.source.configure(text="OMDb / TVmaze");self.note.set("Registro descartado. Inicia otro seguimiento en la TV si quieres.")
    def search(self):
        title=self.title.get().strip();kind="movie" if self.kind.get()=="Película" else "tv";token=self.token.get().strip()
        if not title:self.note.set("Escribe un título.");return
        if kind=="movie" and not token:self.note.set("Introduce la clave OMDb para buscar películas. Las series no necesitan clave.");return
        self.search_id+=1;sid=self.search_id;self.chosen=None;self.matches=[];self.list.delete(0,"end");self.poster.configure(image=None,text="Buscando...");self.source.configure(text="OMDb / TVmaze");self.note.set("Buscando coincidencias...")
        def run():
            try:
                found=search_titles(title,kind,token)
                self.ui.put(lambda:self.show_matches(sid,found))
            except Exception:self.ui.put(lambda:self.note.set("No se pudo buscar. Revisa la clave OMDb y tu conexión.") if sid==self.search_id else None)
        threading.Thread(target=run,daemon=True).start()
    def show_matches(self,sid,found):
        if sid!=self.search_id:return
        self.matches=found
        for m in found:self.list.insert("end",m["name"]+" ("+m["year"]+")")
        self.poster.configure(image=None,text="Selecciona una coincidencia")
        self.note.set("Selecciona el resultado correcto." if found else "Sin coincidencias. Puedes registrar el título sin portada.")
    def select(self,event):
        sel=self.list.curselection()
        if not sel or sel[0]>=len(self.matches):return
        item=self.matches[sel[0]];self.chosen=item;self.title.set(item["name"]);self.poster.configure(image=None,text="Cargando portada...");self.source.configure(text="Fuente: "+item["source"]+" (abrir)")
        if not item["poster"]:self.poster.configure(text="Sin portada");return
        def run():
            try:
                with urllib.request.urlopen(item["poster"],timeout=10) as res: raw=res.read(4_000_000)
                img=Image.open(io.BytesIO(raw));img.thumbnail((210,275));img.load()
                self.ui.put(lambda:self.show_image(item,img))
            except Exception:self.ui.put(lambda:self.poster.configure(text="Portada no disponible") if self.chosen is item else None)
        threading.Thread(target=run,daemon=True).start()
    def show_image(self,item,img):
        if self.chosen is item:self.img=ctk.CTkImage(light_image=img,dark_image=img,size=img.size);self.poster.configure(image=self.img,text="")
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
            embed["url"]=item["url"];embed["footer"]={"text":"Datos y portada: "+item["source"]}
            if item["poster"]:embed["image"]={"url":item["poster"]}
        payload=json.dumps({"embeds":[embed],"allowed_mentions":{"parse":[]}}).encode()
        self.publish.configure(state="disabled");self.note.set("Enviando registro...")
        def run():
            try:
                req=urllib.request.Request(webhook,data=payload,headers={"Content-Type":"application/json","User-Agent":"MyLifeMovies/0.4"},method="POST")
                with urllib.request.urlopen(req,timeout=10) as r: pass
                self.ui.put(lambda:self.sent(True))
            except Exception:self.ui.put(lambda:self.sent(False))
        threading.Thread(target=run,daemon=True).start()
    def sent(self,ok):
        self.publish.configure(state="normal")
        if ok:self.clear();self.note.set("Registro publicado.")
        else:self.note.set("No se confirmó el envío. Revisa Discord antes de reintentar.")

if __name__=="__main__":
    root=ctk.CTk();App(root);root.mainloop()
