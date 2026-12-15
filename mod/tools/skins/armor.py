import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png import write, hexc, mix, upscale
T=(0,0,0,0); W=(255,255,255,255)
def box(u,v,w,h,d):
    """faces of a box in the standard skin layout: name -> (x,y,w,h)"""
    return {'top':(u+d,v,w,d),'bottom':(u+d+w,v,w,d),'right':(u,v+d,d,h),'front':(u+d,v+d,w,h),'left':(u+d+w,v+d,d,h),'back':(u+d+w+d,v+d,w,h)}
HEAD=box(0,0,8,8,8); BODY=box(16,16,8,12,4); ARM=box(40,16,4,12,4); LEG=box(0,16,4,12,4)
def new(): return [[T]*64 for _ in range(32)]
def fill(img,r,pal,rows=None,face='',part=''):
    x,y,w,h=r
    for j in range(h):
        if rows and not (rows[0]<=j<rows[1]): continue
        k=j/max(1,h-1)
        for i in range(w):
            c=mix(pal['base1'],pal['base2'],k)
            hedge = j==(rows[0] if rows else 0) or j==((rows[1] if rows else h)-1)
            vedge = i==0 or i==w-1
            if hedge: c=pal['trim']
            elif vedge: c=mix(c,(0,0,0,255),0.3)
            elif (i+j)%5==0 and pal.get('pattern'): c=mix(c,pal['pattern'],0.5)
            img[y+j][x+i]=c
def humanoid(pal):
    img=new()
    for f,r in HEAD.items():
        fill(img,r,pal)
    x,y,w,h=HEAD['front']
    for j in range(3,7):                       # face opening
        for i in range(1,7): img[y+j][x+i]=T
    for i in range(1,7): img[y+2][x+i]=pal['trim2']
    img[y+1][x+3]=img[y+1][x+4]=pal['gem']     # helmet gem
    for f,r in BODY.items(): fill(img,r,pal)
    x,y,w,h=BODY['front']
    for j,i in ((3,3),(3,4),(4,3),(4,4)): img[y+j][x+i]=pal['gem']
    for i in range(1,7): img[y+2][x+i]=pal['trim2']; img[y+9][x+i]=pal['trim2']
    for f,r in ARM.items(): fill(img,r,pal)
    for f in ('front','back','right','left'):
        x,y,w,h=ARM[f]
        for i in range(w): img[y+3][x+i]=pal['trim2']
    for f,r in LEG.items():                    # boots: lower part only
        if f=='top': continue
        fill(img,r,pal,rows=None if f=='bottom' else (7,12))
    return img
def leggings(pal):
    img=new()
    for f,r in BODY.items():
        if f in ('top',): continue
        fill(img,r,pal,rows=None if f=='bottom' else (7,12))
    for f,r in LEG.items():
        if f=='bottom': continue
        fill(img,r,pal,rows=None if f=='top' else (0,9))
    x,y,w,h=LEG['front']
    img[y+4][x+1]=img[y+4][x+2]=pal['gem']
    return img
C=hexc
SETS={
 'starfall':dict(base1=C('5a6cff'),base2=C('2b2f8a'),trim=C('ffd36b'),trim2=C('c9922e'),gem=C('ff6be6'),pattern=C('b56cff')),
 'emerald':dict(base1=C('3fcf7c'),base2=C('146b3c'),trim=C('d9c27a'),trim2=C('9a8341'),gem=C('8dffb0'),pattern=None),
 'flame':dict(base1=C('ff7a2e'),base2=C('8a1d0c'),trim=C('3a3a3a'),trim2=C('ffc23b'),gem=C('fff3c4'),pattern=C('ffc23b')),
 'frost':dict(base1=C('e6fbff'),base2=C('5ab8f0'),trim=C('2b6fa8'),trim2=C('ffffff'),gem=C('8ff0ff'),pattern=None),
 'shadow':dict(base1=C('4a2a63'),base2=C('140a1f'),trim=C('5e5e6e'),trim2=C('ff3b8a'),gem=C('ff3b8a'),pattern=C('7a2ea8')),
 'norse':dict(base1=C('b8c0c8'),base2=C('59626c'),trim=C('7a5a34'),trim2=C('c9a44a'),gem=C('4fd2ff'),pattern=None),
}
out=sys.argv[1]
for d in ('humanoid','humanoid_leggings'): os.makedirs(os.path.join(out,d),exist_ok=True)
previews=[]
for name,pal in SETS.items():
    a=humanoid(pal); b=leggings(pal)
    write(os.path.join(out,'humanoid',name+'.png'),64,32,a)
    write(os.path.join(out,'humanoid_leggings',name+'.png'),64,32,b)
    # front view 16x32: head, body+arms, legs (leggings under boots)
    v=[[T]*16 for _ in range(32)]
    def blit(src,r,dx,dy):
        x,y,w,h=r
        for j in range(h):
            for i in range(w):
                if src[y+j][x+i][3]: v[dy+j][dx+i]=src[y+j][x+i]
    blit(a,HEAD['front'],4,0)
    blit(b,BODY['front'],4,8); blit(a,BODY['front'],4,8)
    blit(a,ARM['front'],0,8); blit(a,ARM['front'],12,8)
    blit(b,LEG['front'],4,20); blit(b,LEG['front'],8,20); blit(a,LEG['front'],4,20); blit(a,LEG['front'],8,20)
    previews.append(v)
k=8; sheet=[[(40,40,48,255)]*(len(previews)*(16*k+8)) for _ in range(32*k+8)]
for n,v in enumerate(previews):
    up=upscale(v,k,bg=(200,160,130,255))
    for y,row in enumerate(up): sheet[4+y][n*(16*k+8)+4:n*(16*k+8)+4+len(row)]=row
write(os.path.join(out,'_armor_preview.png'),len(sheet[0]),len(sheet),sheet)
print(list(SETS))
