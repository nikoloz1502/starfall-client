import math, os, sys, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png import write, hexc, mix, upscale
T = (0,0,0,0)
def axis(x, y, p0, p1):
    ax, ay = p1[0]-p0[0], p1[1]-p0[1]; L = math.hypot(ax, ay); ux, uy = ax/L, ay/L
    dx, dy = x-p0[0], y-p0[1]
    t = (dx*ux + dy*uy)/L
    s = dx*(-uy) + dy*ux   # signed perpendicular
    return t, s
def outline(g, col):
    n=len(g)
    out=[row[:] for row in g]
    for y in range(n):
        for x in range(n):
            if g[y][x][3]==0:
                for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)):
                    xx,yy=x+dx,y+dy
                    if 0<=xx<n and 0<=yy<n and g[yy][xx][3] and g[yy][xx]!=col:
                        out[y][x]=col; break
    return out
P0,P1=(1.5,14.5),(14.6,1.4)
def sword(pal, sparkle=True):
    g=[[T]*16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            t,s=axis(x+.5,y+.5,P0,P1); d=abs(s)
            c=None
            if t<0.07 and d<1.0: c=pal['gem']
            elif t<0.24 and d<0.8: c=pal['grip'] if (x+y)%2 else pal['grip2']
            elif 0.24<=t<0.31 and d<2.9: c=pal['guard'] if s<0.6 else pal['guard2']
            elif t>=0.31:
                w=1.75*max(0.0,1-(t-0.31)/0.69)**0.55+0.35
                if d<w and t<0.985:
                    k=(t-0.31)/0.69
                    base=mix(pal['blade1'],pal['blade2'],k)
                    if s<-w+0.85: c=mix(base,(255,255,255,255),0.45)   # light edge
                    elif d<0.45: c=mix(base,pal['core'],0.6)
                    else: c=base
            if c: g[y][x]=c
    if sparkle and pal.get('spark'):
        for (x,y) in pal.get('sparkpos',[(11,4)]): g[y][x]=pal['spark']
    return outline(g,pal['out'])
def axe(pal):
    g=[[T]*16 for _ in range(16)]
    A0,A1=(2.0,14.0),(13.0,3.0)
    for y in range(16):
        for x in range(16):
            t,s=axis(x+.5,y+.5,A0,A1); d=abs(s)
            c=None
            if 0.58<=t<=1.02 and 0.3<s<=5.2-13.2*abs(t-0.8)**1.3 and s<5.4:
                k=min(1,(s)/5.0)
                c=mix(pal['head1'],pal['head2'],k)
                if s>4.0-13.2*abs(t-0.8)**1.3: c=mix(c,(255,255,255,255),0.4)
                if pal.get('rune') and abs(t-0.8)<0.05 and 1.6<s<3.2: c=pal['rune']
            elif 0.66<=t<=0.92 and -2.0<s<=-0.3: c=pal['head2'] if s>-1.2 else pal['head1']
            elif t<=1.0 and d<0.75: c=pal['grip'] if t<0.55 and (x+y)%2 else pal['grip2']
            if t<0.06 and d<1.0: c=pal['gem']
            if c: g[y][x]=c
    return outline(g,pal['out'])
def hammer(pal):
    g=[[T]*16 for _ in range(16)]
    A0,A1=(2.0,14.0),(12.2,3.8)
    for y in range(16):
        for x in range(16):
            t,s=axis(x+.5,y+.5,A0,A1); d=abs(s)
            c=None
            # head: block across the handle near the top
            if 0.78<=t<=1.12 and d<4.6:
                face = t>1.06 or t<0.82 or d>4.0
                c=pal['head2'] if face else pal['head1']
                if pal.get('rune') and 0.88<t<1.0 and d<3.2 and (round(s*1.3)%2==0): c=pal['rune']
                if t>=1.06 and d<3.6: c=mix(pal['head1'],(255,255,255,255),0.35)
            elif t<0.78 and d<0.8:
                c = pal['band'] if 0.70<t<0.78 else (pal['grip'] if (x+y)%2 else pal['grip2'])
            if t<0.07 and d<1.1: c=pal['gem']
            if c: g[y][x]=c
    return outline(g,pal['out'])

C=hexc
SWORDS={
 'starfall':dict(blade1=C('3b4fd8'),blade2=C('b56cff'),core=C('1d1f6b'),guard=C('ffd36b'),guard2=C('c9922e'),grip=C('3a2a5c'),grip2=C('231a3a'),gem=C('ff6be6'),out=C('120d24'),spark=C('ffffff'),sparkpos=[(11,4),(8,7)]),
 'emerald':dict(blade1=C('1f9e5a'),blade2=C('8dffb0'),core=C('0d5a33'),guard=C('d9c27a'),guard2=C('9a8341'),grip=C('5a3b22'),grip2=C('3a2614'),gem=C('5cff9d'),out=C('0b2416'),spark=C('e6fff0'),sparkpos=[(10,5)]),
 'flame':dict(blade1=C('d8341f'),blade2=C('ffc23b'),core=C('7a1208'),guard=C('3a3a3a'),guard2=C('1f1f1f'),grip=C('5a1a12'),grip2=C('2e0d09'),gem=C('ff8a1f'),out=C('2a0904'),spark=C('fff3c4'),sparkpos=[(12,3)]),
 'frost':dict(blade1=C('5ab8f0'),blade2=C('e6fbff'),core=C('2a6fa8'),guard=C('c7e6ff'),guard2=C('7fa8c9'),grip=C('2b3f5c'),grip2=C('1a283b'),gem=C('8ff0ff'),out=C('0d1d2e'),spark=C('ffffff'),sparkpos=[(9,6)]),
 'shadow':dict(blade1=C('2a1838'),blade2=C('7a2ea8'),core=C('0d0614'),guard=C('5e5e6e'),guard2=C('34343f'),grip=C('1e1e24'),grip2=C('101014'),gem=C('ff3b8a'),out=C('050308'),spark=C('ff7ad9'),sparkpos=[(11,4)]),
 'solar':dict(blade1=C('e0a020'),blade2=C('fff2a0'),core=C('9a6a0c'),guard=C('fff6d6'),guard2=C('c9b27a'),grip=C('7a4a1e'),grip2=C('4a2c10'),gem=C('ff5a3b'),out=C('2e1d06'),spark=C('ffffff'),sparkpos=[(10,5)]),
}
AXES={
 'norse':dict(head1=C('b8c0c8'),head2=C('5f6a75'),rune=C('5ad1ff'),grip=C('6b4426'),grip2=C('4a2d18'),gem=C('8a8a8a'),out=C('14181c')),
 'frost':dict(head1=C('e6fbff'),head2=C('5ab8f0'),rune=C('ffffff'),grip=C('2b3f5c'),grip2=C('1a283b'),gem=C('8ff0ff'),out=C('0d1d2e')),
 'ember':dict(head1=C('3a3a3a'),head2=C('1a1a1a'),rune=C('ff7a1f'),grip=C('5a1a12'),grip2=C('2e0d09'),gem=C('ff8a1f'),out=C('0a0a0a')),
}
HAMMERS={
 'storm':dict(head1=C('aeb6bf'),head2=C('59626c'),rune=C('4fd2ff'),band=C('c9a44a'),grip=C('5c3a22'),grip2=C('3b2414'),gem=C('4fd2ff'),out=C('12161a')),
 'stone':dict(head1=C('8a8f86'),head2=C('4b4f49'),rune=None,band=C('6b4426'),grip=C('6b4426'),grip2=C('4a2d18'),gem=C('6b6b6b'),out=C('171914')),
 'frost':dict(head1=C('e6fbff'),head2=C('6fb8e6'),rune=C('ffffff'),band=C('c7e6ff'),grip=C('2b3f5c'),grip2=C('1a283b'),gem=C('8ff0ff'),out=C('0d1d2e')),
}
out=sys.argv[1]
os.makedirs(out,exist_ok=True)
made={}
for kind,table,fn in (('sword',SWORDS,sword),('axe',AXES,axe),('mace',HAMMERS,hammer)):
    for name,pal in table.items():
        px=fn(pal); key=f'{kind}_{name}'; made[key]=px
        write(os.path.join(out,key+'.png'),16,16,px)
# preview sheet
keys=list(made); k=10; cols=6; rows=(len(keys)+cols-1)//cols
sheet=[[(40,40,48,255)]*(cols*(16*k+8)) for _ in range(rows*(16*k+8))]
for i,key in enumerate(keys):
    up=upscale(made[key],k); ox=(i%cols)*(16*k+8)+4; oy=(i//cols)*(16*k+8)+4
    for y,row in enumerate(up):
        sheet[oy+y][ox:ox+len(row)]=row
write(os.path.join(out,'_preview.png'),len(sheet[0]),len(sheet),sheet)
print(keys)
