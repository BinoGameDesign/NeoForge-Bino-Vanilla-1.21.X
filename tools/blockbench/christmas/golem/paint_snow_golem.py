import json, base64, io, random, sys
from PIL import Image
random.seed(11)
d=json.load(open(sys.argv[1])); W,H=d['resolution']['width'],d['resolution']['height']
img=Image.new('RGBA',(W,H),(0,0,0,0))
def kind(n):
    if n.startswith(('head','upper_body','lower_body')): return 'snow'
    if n.startswith(('button','eye')): return 'coal'
    if n.startswith('nose'): return 'carrot'
    if n in ('hat_2',): return 'band'
    if n.startswith('hat'): return 'hat'
    return 'stick'
def clamp(c): return tuple(max(0,min(255,int(x))) for x in c)
def px(k,f,x,y,fx,fy,fw,fh):
    t=fy/max(1,fh-1); r=random.random()
    if k=='snow':
        b=250 if f=='up' else 206 if f=='down' else 248-16*t
        n=random.randint(-4,3)
        if r<0.06: n-=8        # pontinhos de neve mais funda
        if r>0.97: n+=6
        return clamp((b+n-6,b+n-2,b+n+5,255))
    if k=='coal':
        b=38+random.randint(-8,8)
        if r>0.85: b+=26
        return clamp((b,b,b+4,255))
    if k=='carrot':
        ring = (fx if f in('up','down','east','west') else fy)%3==0
        c=(236,128,32) if not ring else (196,96,22)
        n=random.randint(-10,8); return clamp((c[0]+n,c[1]+n,c[2]+n//2,255))
    if k=='stick':
        grain=(fx+fy*2+ (x*7)%3)%5==0
        c=(112,78,46) if not grain else (86,58,34)
        if f in('up',): c=(c[0]+10,c[1]+8,c[2]+6)
        n=random.randint(-8,8); return clamp((c[0]+n,c[1]+n,c[2]+n,255))
    if k=='hat':
        b=30+random.randint(-5,5)
        if f=='up': b+=8
        if fy==0 and f not in('up','down'): b+=14
        return clamp((b,b,b+6,255))
    if k=='band':   # faixa vermelha de natal
        c=(178,30,36) if fy%4!=0 else (150,22,28)
        n=random.randint(-10,8); return clamp((c[0]+n,c[1]+n,c[2]+n,255))
for e in d['elements']:
    k=kind(e['name'])
    for f,fd in e['faces'].items():
        u0,v0,u1,v1=fd['uv']; x0,x1=sorted((int(u0),int(u1))); y0,y1=sorted((int(v0),int(v1)))
        for y in range(y0,y1):
            for x in range(x0,x1):
                img.putpixel((x,y),px(k,f,x,y,x-x0,y-y0,x1-x0,y1-y0))
img.save(sys.argv[3])
b=io.BytesIO(); img.save(b,'PNG')
d['textures'][0]['source']='data:image/png;base64,'+base64.b64encode(b.getvalue()).decode()
d['textures'][0]['width']=W; d['textures'][0]['height']=H; d['textures'][0]['uv_width']=W; d['textures'][0]['uv_height']=H
json.dump(d,open(sys.argv[2],'w'))
