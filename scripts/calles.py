"""Calles de Cali para el planificador: lee un mapa PMTiles de Protomaps y escribe la red que se camina.

Uso: python3 scripts/calles.py <mapa.pmtiles> <salida.bin.gz>. Ver domain/model/src/main/resources/planner/FUENTE.md
"""
import bisect, collections, gzip, math, struct, sys

W,S,E,N=-76.62,3.27,-76.42,3.56   # Cali urbana, laderas y bordes
f=open(sys.argv[1],'rb'); h=f.read(127); rootO,rootL,_,_,leafO,_,tileO,*_=struct.unpack('<11Q',h[8:96])
def var(b,i):
    r=s=0
    while True:
        c=b[i]; i+=1; r|=(c&127)<<s; s+=7
        if c<128: return r,i
def direc(o,l):
    f.seek(o); b=gzip.decompress(f.read(l)); n,i=var(b,0); ids=[];t=0
    for _ in range(n): d,i=var(b,i); t+=d; ids.append(t)
    runs=[];lens=[];offs=[]
    for _ in range(n): v,i=var(b,i); runs.append(v)
    for _ in range(n): v,i=var(b,i); lens.append(v)
    for k in range(n):
        v,i=var(b,i); offs.append(offs[-1]+lens[k-1] if v==0 and k else v-1)
    return list(zip(ids,runs,lens,offs))
def hid(z,x,y):
    a=((1<<(2*z))-1)//3; n=1<<z; s=n//2; d=0
    while s>0:
        rx=1 if x&s else 0; ry=1 if y&s else 0; d+=s*s*((3*rx)^ry)
        if ry==0:
            if rx==1: x=n-1-x; y=n-1-y
            x,y=y,x
        s//=2
    return a+d
root=direc(rootO,rootL); cache={}
def tile(z,x,y):
    t=hid(z,x,y); D=root
    for _ in range(4):
        k=bisect.bisect_right([e[0] for e in D],t)-1 if D is root else bisect.bisect_right(cache[id(D)],t)-1
        if k<0: return None
        i,r,l,o=D[k]
        if r==0:
            if (o,l) not in cache: cache[(o,l)]=direc(leafO+o,l); cache[id(cache[(o,l)])]=[e[0] for e in cache[(o,l)]]
            D=cache[(o,l)]; continue
        if t>=i+r: return None
        f.seek(tileO+o); return gzip.decompress(f.read(l))
def fields(b):
    i=0
    while i<len(b):
        k,i=var(b,i); t=k&7
        if t==0: v,i=var(b,i)
        elif t==2: l,i=var(b,i); v=b[i:i+l]; i+=l
        elif t==5: v=b[i:i+4]; i+=4
        else: v=b[i:i+8]; i+=8
        yield k>>3,v
def pk(b):
    i=0;r=[]
    while i<len(b): v,i=var(b,i); r.append(v)
    return r
def roads(b):
    for k,l in fields(b):
        if k!=3: continue
        L=list(fields(l))
        if next(v for a,v in L if a==1)!=b'roads': continue
        keys=[v.decode() for a,v in L if a==3]; vals=[]
        for a,v in L:
            if a==4: vals.append(next(((x.decode() if c==1 else x) for c,x in fields(v)),None))
        ext=next((v for a,v in L if a==5),4096)
        for a,v in L:
            if a!=2: continue
            d=dict(fields(v)); tg=pk(d.get(2,b'')); p={keys[tg[q]]:vals[tg[q+1]] for q in range(0,len(tg),2)}
            g=pk(d[4]); i=x=y=0; line=[]
            while i<len(g):
                c=g[i]&7; n=g[i]>>3; i+=1
                if c==1 and line: yield p,ext,line; line=[]
                for _ in range(n):
                    dx,dy=g[i],g[i+1]; i+=2; x+=(dx>>1)^-(dx&1); y+=(dy>>1)^-(dy&1); line.append((x,y))
            if line: yield p,ext,line
EXT=4096; NZ=1<<15
CIRC=40075016.686; M=CIRC*math.cos(math.radians(3.42))/(NZ*EXT)   # metros por unidad
def clip(l,tx,ty):
    x0,y0,x1,y1=tx*EXT,ty*EXT,(tx+1)*EXT,(ty+1)*EXT; out=[];cur=[]
    for (ax,ay),(bx,by) in zip(l,l[1:]):
        t0,t1=0.,1.; dx,dy=bx-ax,by-ay; ok=True
        for p,q in ((-dx,ax-x0),(dx,x1-ax),(-dy,ay-y0),(dy,y1-ay)):
            if p==0:
                if q<0: ok=False;break
            else:
                r=q/p
                if p<0: t0=max(t0,r)
                else: t1=min(t1,r)
        if not ok or t0>t1:
            if cur: out.append(cur);cur=[]
            continue
        a=(ax+t0*dx,ay+t0*dy);b=(ax+t1*dx,ay+t1*dy)
        if not cur: cur=[a]
        elif cur[-1]!=a: out.append(cur);cur=[a]
        cur.append(b)
        if t1<1: out.append(cur);cur=[]
    if cur: out.append(cur)
    return out
def vint(v):
    o=bytearray()
    while True:
        b=v&127; v>>=7; o.append(b|(128 if v else 0))
        if not v: return bytes(o)

lines=[]
_n=1<<15
def _tx(lo): return int((lo+180)/360*_n)
def _ty(la): return int((1-math.asinh(math.tan(math.radians(la)))/math.pi)/2*_n)
for X in range(_tx(W),_tx(E)+1):
    for Y in range(_ty(N),_ty(S)+1):
        for p,e,l in roads(tile(15,X,Y) or b''):
            if p.get('kind') in ('rail','aeroway','ferry','other') or p.get('access')=='no' or len(l)<2: continue
            lines.append((2.0 if p.get('access')=='private' else 1.0,[(X*e+x,Y*e+y) for x,y in l],((X,Y),)))
SN=1.5/M
class Snap:
    def __init__(s): s.g=collections.defaultdict(list); s.p=[]
    def add(s,x,y):
        cx,cy=int(x//SN),int(y//SN); best=None
        for i in(-1,0,1):
            for j in(-1,0,1):
                for q in s.g.get((cx+i,cy+j),()):
                    d=(s.p[q][0]-x)**2+(s.p[q][1]-y)**2
                    if d<=SN*SN and(best is None or d<best[0]): best=(d,q)
        if best: return best[1]
        s.p.append((x,y)); s.g[(cx,cy)].append(len(s.p)-1); return len(s.p)-1
def build(tj=True):
    sn=Snap(); E=[]; ends=set()
    for w,l,(t,) in lines:
        for c in clip(l,*t):
            ids=[]
            for x,y in c:
                q=sn.add(x,y)
                if not ids or ids[-1]!=q: ids.append(q)
            if len(ids)>1: ends.update((ids[0],ids[-1])); E+= [(a,b,w) for a,b in zip(ids,ids[1:])]
    P=sn.p
    if tj:
        # Una calle que termina contra otra: se parte la segunda ahí.
        G=collections.defaultdict(list); C=60/M
        for i,(a,b,w) in enumerate(E):
            (ax,ay),(bx,by)=P[a],P[b]
            for cx in range(int((min(ax,bx)-SN)//C),int((max(ax,bx)+SN)//C)+1):
                for cy in range(int((min(ay,by)-SN)//C),int((max(ay,by)+SN)//C)+1): G[(cx,cy)].append(i)
        cut=collections.defaultdict(list)
        for q in ends:
            x,y=P[q]
            for i in G[(int(x//C),int(y//C))]:
                a,b,w=E[i]
                if q in(a,b): continue
                (ax,ay),(bx,by)=P[a],P[b]; L=(bx-ax)**2+(by-ay)**2
                if L==0: continue
                t=((x-ax)*(bx-ax)+(y-ay)*(by-ay))/L
                if 0<t<1 and (ax+t*(bx-ax)-x)**2+(ay+t*(by-ay)-y)**2<=SN*SN: cut[i].append((t,q))
        E2=[]
        for i,(a,b,w) in enumerate(E):
            c=[a]+[q for _,q in sorted(cut.get(i,[]))]+[b]; E2+=[(u,v,w) for u,v in zip(c,c[1:]) if u!=v]
        E=E2; print('uniones en T',sum(map(len,cut.values())))
    A=collections.defaultdict(dict)
    for a,b,w in E:
        d=math.dist(P[a],P[b])*M*w
        if b not in A[a] or d<A[a][b]: A[a][b]=A[b][a]=d
    return P,A
def comps(A):
    seen=set();R=[]
    for s in list(A):
        if s in seen: continue
        st=[s];seen.add(s);c=[]
        while st:
            u=st.pop();c.append(u)
            for v in A[u]:
                if v not in seen: seen.add(v);st.append(v)
        R.append(c)
    return sorted(R,key=len,reverse=True)
zz=lambda v:(v<<1)^(v>>63)
def write(path):
    P,A=build(); C=comps(A)[0]; G={u:dict(A[u]) for u in C}
    for u in list(G):                      # se conserva un punto cada 100 m, para ubicar bien las casas
        if len(G[u])==2:
            (a,x),(b,y)=G[u].items()
            if a!=b and x+y<=100:
                del G[a][u],G[b][u],G[u]; d=x+y
                if d<G[a].get(b,1e18): G[a][b]=G[b][a]=d
    n=NZ*EXT
    def ll(q): x,y=P[q]; return round(math.degrees(math.atan(math.sinh(math.pi*(1-2*y/n))))*1e6),round((x/n*360-180)*1e6)
    at={q:ll(q) for q in G}; order=sorted(G,key=lambda q:(at[q][0]//2000,at[q][1])); ix={q:i for i,q in enumerate(order)}
    out=bytearray(vint(len(order))); la=lo=0
    for q in order:
        a,b=at[q]; out+=vint(zz(a-la))+vint(zz(b-lo)); la,lo=a,b
    m=0
    for i,q in enumerate(order):
        nb=sorted((ix[v],max(1,round(d))) for v,d in G[q].items() if ix[v]>i); out+=vint(len(nb)); p=i
        for v,d in nb: out+=vint(v-p)+vint(d); p=v; m+=1
    b=gzip.compress(bytes(out),9,mtime=0); open(path,'wb').write(b); print('puntos',len(order),'tramos',m,'tamaño',len(b)//1024,'KB')
write(sys.argv[2])
