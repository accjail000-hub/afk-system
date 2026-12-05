import asyncio, hashlib, hmac, os, secrets, time, uuid
from datetime import datetime, timedelta, timezone
from typing import Annotated
import psycopg
from fastapi import Depends, FastAPI, Header, HTTPException, Request, Response, WebSocket, WebSocketDisconnect
from fastapi.responses import HTMLResponse
from pydantic import BaseModel, Field

DATABASE_URL=os.environ["DATABASE_URL"]
ADMIN_TOKEN=os.environ["AFK_ADMIN_TOKEN"]
MAX_IMAGE_BYTES=4*1024*1024
app=FastAPI(title="AFK System API",version="1.0.0",docs_url=None,redoc_url=None)\nstream_viewers: dict[str, set[WebSocket]] = {}\nstream_tickets: dict[str, tuple[str, float]] = {}

def db(): return psycopg.connect(DATABASE_URL,connect_timeout=10)
def digest(value:str)->str: return hashlib.sha256(value.encode()).hexdigest()
def require_admin(authorization:Annotated[str|None,Header()]=None):
    if not authorization or not hmac.compare_digest(authorization,f"Bearer {ADMIN_TOKEN}"):
        raise HTTPException(401,"Unauthorized")
def require_device(device_id:str,authorization:Annotated[str|None,Header()]=None):
    if not authorization or not authorization.startswith("Bearer "): raise HTTPException(401,"Device token required")
    with db() as conn:
        row=conn.execute("SELECT id FROM devices WHERE id=%s AND token_hash=%s AND revoked_at IS NULL",
                         (device_id,digest(authorization[7:]))).fetchone()
    if not row: raise HTTPException(401,"Invalid or revoked device")
    return device_id

@app.on_event("startup")
def startup():
    with db() as conn:
        conn.execute("""CREATE TABLE IF NOT EXISTS pairing_codes(code_hash TEXT PRIMARY KEY,
            expires_at TIMESTAMPTZ NOT NULL,used_at TIMESTAMPTZ)""")
        conn.execute("""CREATE TABLE IF NOT EXISTS devices(id UUID PRIMARY KEY,name TEXT NOT NULL,
            token_hash TEXT NOT NULL,created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
            last_seen_at TIMESTAMPTZ,revoked_at TIMESTAMPTZ)""")
        conn.execute("""CREATE TABLE IF NOT EXISTS latest_captures(device_id UUID PRIMARY KEY
            REFERENCES devices(id) ON DELETE CASCADE,image_jpeg BYTEA NOT NULL,
            captured_at TIMESTAMPTZ NOT NULL,received_at TIMESTAMPTZ NOT NULL DEFAULT NOW())""")

class PairRequest(BaseModel):
    code:str=Field(min_length=20,max_length=128)
    device_name:str=Field(min_length=1,max_length=60)

@app.get("/healthz")
def health():
    with db() as conn: conn.execute("SELECT 1")
    return {"status":"ok","service":"afk-system-api"}

@app.post("/v1/pairing-codes",dependencies=[Depends(require_admin)])
def create_pairing_code():
    code=secrets.token_urlsafe(24); expires=datetime.now(timezone.utc)+timedelta(minutes=10)
    with db() as conn: conn.execute("INSERT INTO pairing_codes(code_hash,expires_at) VALUES (%s,%s)",(digest(code),expires))
    return {"code":code,"expires_at":expires.isoformat(),"single_use":True}

@app.post("/v1/devices/pair")
def pair_device(payload:PairRequest):
    token=secrets.token_urlsafe(40); device_id=uuid.uuid4()
    with db() as conn:
        row=conn.execute("""UPDATE pairing_codes SET used_at=NOW() WHERE code_hash=%s
            AND used_at IS NULL AND expires_at>NOW() RETURNING code_hash""",(digest(payload.code),)).fetchone()
        if not row: raise HTTPException(400,"Pairing code invalid, expired or already used")
        conn.execute("INSERT INTO devices(id,name,token_hash) VALUES (%s,%s,%s)",
                     (device_id,payload.device_name.strip(),digest(token)))
    return {"device_id":str(device_id),"device_token":token,"warning":"Save securely; shown only once."}

@app.post("/v1/devices/{device_id}/capture")
async def upload_capture(device_id:str,request:Request,authenticated_device:str=Depends(require_device)):
    if authenticated_device!=device_id: raise HTTPException(403,"Device mismatch")
    if request.headers.get("content-type","").split(";")[0].lower()!="image/jpeg": raise HTTPException(415,"Send image/jpeg")
    body=await request.body()
    if not body or len(body)>MAX_IMAGE_BYTES: raise HTTPException(413,"Image must be between 1 byte and 4 MB")
    if not (body.startswith(b"\xff\xd8\xff") and body.endswith(b"\xff\xd9")): raise HTTPException(400,"Invalid JPEG payload")
    now=datetime.now(timezone.utc)
    with db() as conn:
        conn.execute("""INSERT INTO latest_captures(device_id,image_jpeg,captured_at,received_at)
            VALUES (%s,%s,%s,NOW()) ON CONFLICT(device_id) DO UPDATE SET
            image_jpeg=EXCLUDED.image_jpeg,captured_at=EXCLUDED.captured_at,received_at=NOW()""",
            (uuid.UUID(device_id),body,now))
        conn.execute("UPDATE devices SET last_seen_at=NOW() WHERE id=%s",(uuid.UUID(device_id),))
    return {"accepted":True,"bytes":len(body),"received_at":now.isoformat()}


@app.post("/v1/stream-ticket/{device_id}",dependencies=[Depends(require_admin)])
def create_stream_ticket(device_id:str):
    with db() as conn:
        row=conn.execute("SELECT id FROM devices WHERE id=%s AND revoked_at IS NULL",(uuid.UUID(device_id),)).fetchone()
    if not row: raise HTTPException(404,"Device not found or revoked")
    ticket=secrets.token_urlsafe(32)
    stream_tickets[ticket]=(device_id,time.time()+60)
    return {"ticket":ticket,"expires_in_seconds":60,"single_use":True}

@app.websocket("/v1/stream/device/{device_id}")
async def device_stream(websocket:WebSocket,device_id:str):
    authorization=websocket.headers.get("authorization","")
    valid=False
    if authorization.startswith("Bearer "):
        try:
            with db() as conn:
                row=conn.execute("SELECT id FROM devices WHERE id=%s AND token_hash=%s AND revoked_at IS NULL",
                    (uuid.UUID(device_id),digest(authorization[7:]))).fetchone()
            valid=row is not None
        except Exception:
            valid=False
    if not valid:
        await websocket.close(code=4401)
        return
    await websocket.accept()
    viewers=stream_viewers.setdefault(device_id,set())
    last_seen_update=0.0
    try:
        while True:
            frame=await websocket.receive_bytes()
            if not frame or len(frame)>1024*1024 or not (frame.startswith(b"\xff\xd8\xff") and frame.endswith(b"\xff\xd9")):
                await websocket.close(code=1003)
                break
            if time.monotonic()-last_seen_update >= 30:
                with db() as conn:
                    conn.execute("UPDATE devices SET last_seen_at=NOW() WHERE id=%s",(uuid.UUID(device_id),))
                last_seen_update=time.monotonic()
            stale=[]
            for viewer in list(viewers):
                try: await viewer.send_bytes(frame)
                except Exception: stale.append(viewer)
            for viewer in stale: viewers.discard(viewer)
    except WebSocketDisconnect:
        pass
    finally:
        if not viewers: stream_viewers.pop(device_id,None)

@app.websocket("/v1/stream/view/{device_id}")
async def viewer_stream(websocket:WebSocket,device_id:str,ticket:str):
    issued=stream_tickets.pop(ticket,None)
    if not issued or issued[0]!=device_id or issued[1]<time.time():
        await websocket.close(code=4401)
        return
    await websocket.accept()
    viewers=stream_viewers.setdefault(device_id,set())
    viewers.add(websocket)
    try:
        while True:
            await websocket.receive_text()
    except WebSocketDisconnect:
        pass
    finally:
        viewers.discard(websocket)
        if not viewers: stream_viewers.pop(device_id,None)

@app.get("/v1/devices",dependencies=[Depends(require_admin)])
def list_devices():
    with db() as conn:
        rows=conn.execute("""SELECT d.id,d.name,d.created_at,d.last_seen_at,d.revoked_at,c.captured_at,c.received_at
            FROM devices d LEFT JOIN latest_captures c ON c.device_id=d.id ORDER BY d.created_at DESC""").fetchall()
    return [{"device_id":str(r[0]),"name":r[1],"created_at":r[2].isoformat(),
        "last_seen_at":r[3].isoformat() if r[3] else None,"revoked":r[4] is not None,
        "captured_at":r[5].isoformat() if r[5] else None,"received_at":r[6].isoformat() if r[6] else None} for r in rows]

@app.get("/v1/devices/{device_id}/latest",dependencies=[Depends(require_admin)])
def latest_capture(device_id:str):
    with db() as conn:
        row=conn.execute("""SELECT image_jpeg,captured_at,received_at FROM latest_captures
            WHERE device_id=%s AND EXISTS(SELECT 1 FROM devices WHERE id=%s AND revoked_at IS NULL)""",
            (uuid.UUID(device_id),uuid.UUID(device_id))).fetchone()
    if not row: raise HTTPException(404,"No capture available")
    return Response(bytes(row[0]),media_type="image/jpeg",headers={
        "Cache-Control":"no-store, no-cache, must-revalidate","X-AFK-Captured-At":row[1].isoformat(),
        "X-AFK-Received-At":row[2].isoformat(),"X-Content-Type-Options":"nosniff"})

@app.delete("/v1/devices/{device_id}",dependencies=[Depends(require_admin)])
def revoke_device(device_id:str):
    with db() as conn:
        result=conn.execute("UPDATE devices SET revoked_at=NOW() WHERE id=%s AND revoked_at IS NULL",(uuid.UUID(device_id),))
        conn.execute("DELETE FROM latest_captures WHERE device_id=%s",(uuid.UUID(device_id),))
    if result.rowcount==0: raise HTTPException(404,"Device not found or already revoked")
    return {"revoked":True,"captures_deleted":True}

@app.get("/",response_class=HTMLResponse)
def dashboard(): return HTMLResponse(DASHBOARD,headers={"Cache-Control":"no-store"})

DASHBOARD="""<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>AFK System · Monitor</title><style>
*{box-sizing:border-box}body{margin:0;background:#0b1020;color:#edf2ff;font:16px system-ui,sans-serif}
main{max-width:900px;margin:auto;padding:22px}h1{margin:0 0 6px}.muted{color:#aab6d3}
.card{background:#151e33;border:1px solid #293653;border-radius:14px;padding:16px;margin:16px 0}
input,button{font:inherit;border-radius:9px;padding:12px;border:1px solid #405274}
input{width:100%;background:#0b1020;color:white;margin:8px 0}button{background:#8bb8ff;color:#06152e;font-weight:650;cursor:pointer;margin:4px}
img{width:100%;height:auto;max-height:70vh;object-fit:contain;background:#05070c;border-radius:10px}
.device{padding:12px;border:1px solid #344463;border-radius:10px;margin:8px 0;display:flex;gap:8px;justify-content:space-between;align-items:center;flex-wrap:wrap}
</style></head><body><main><h1>AFK System</h1><div class="muted">Panel privado · vídeo en vivo cuando el dispositivo transmite</div>
<section class="card"><label for="token">Token de administrador</label><input id="token" type="password" autocomplete="off" placeholder="Pega aquí AFK_ADMIN_TOKEN">
<button id="connect">Conectar</button><button id="pair">Crear código de emparejamiento</button><div id="pairout" class="muted"></div><p id="status" class="muted">No conectado</p></section>
<section class="card"><h2>Dispositivos</h2><div id="devices" class="muted">Conecta para cargar dispositivos.</div></section>
<section class="card"><h2>Vídeo en vivo</h2><img id="screen" alt="Captura del dispositivo" hidden><p id="captured" class="muted">Sin captura disponible</p></section></main>
<script>
let selected=null,timer=null,liveSocket=null,lastFrameUrl=null;const $=id=>document.getElementById(id),auth=()=>({Authorization:'Bearer '+$('token').value.trim()});
async function api(path,opts={}){const r=await fetch(path,{...opts,headers:{...auth(),...(opts.headers||{})},cache:'no-store'});if(!r.ok)throw Error((await r.text()).slice(0,200));return r}
async function load(){const items=await (await api('/v1/devices')).json();$('devices').innerHTML='';
items.forEach(d=>{const el=document.createElement('div');el.className='device';const label=document.createElement('span');
const recent=d.last_seen_at && (Date.now()-new Date(d.last_seen_at).getTime()<90000);label.textContent=d.name+' · '+(d.revoked?'Revocado':recent?'Dispositivo conectado':'Sin señal reciente');
const view=document.createElement('button');view.textContent='Ver vídeo en vivo';view.onclick=()=>{selected=d.device_id;connectLive()};el.append(label,view);$('devices').append(el)});
if(!items.length)$('devices').textContent='Todavía no hay dispositivos emparejados.'}
async function connectLive(){if(!selected)return;try{if(liveSocket)liveSocket.close();const ticketData=await (await api('/v1/stream-ticket/'+selected,{method:'POST'})).json();const scheme=location.protocol==='https:'?'wss:':'ws:';liveSocket=new WebSocket(scheme+'//'+location.host+'/v1/stream/view/'+selected+'?ticket='+encodeURIComponent(ticketData.ticket));liveSocket.binaryType='blob';liveSocket.onopen=()=>{$('captured').textContent='Conectando al vídeo en vivo…'};liveSocket.onmessage=ev=>{const url=URL.createObjectURL(ev.data);$('screen').src=url;$('screen').hidden=false;$('captured').textContent='Transmisión en vivo · '+new Date().toLocaleTimeString();if(lastFrameUrl)URL.revokeObjectURL(lastFrameUrl);lastFrameUrl=url};liveSocket.onerror=()=>{$('captured').textContent='Error en la transmisión'};liveSocket.onclose=()=>{$('captured').textContent='Transmisión desconectada'}}catch(e){$('captured').textContent='No se pudo iniciar el vídeo: '+e.message}}\nasync function refreshImage(){if(!selected)return;try{const r=await api('/v1/devices/'+selected+'/latest');const blob=await r.blob();const old=$('screen').src;if(old)URL.revokeObjectURL(old);$('screen').src=URL.createObjectURL(blob);$('screen').hidden=false;$('captured').textContent='Capturada: '+r.headers.get('X-AFK-Captured-At')+' · Recibida: '+r.headers.get('X-AFK-Received-At')}
catch(e){$('captured').textContent='Aún no hay imagen: '+e.message}}
$('connect').onclick=async()=>{try{await load();$('status').textContent='Conectado';if(timer)clearInterval(timer)}catch(e){$('status').textContent='Error: '+e.message}};
$('pair').onclick=async()=>{try{const d=await (await api('/v1/pairing-codes',{method:'POST'})).json();$('pairout').textContent='Código de un solo uso (10 min): '+d.code;await load()}catch(e){$('pairout').textContent='Error: '+e.message}};
</script></body></html>"""
