import json, uuid, base64, io, random
from PIL import Image
random.seed(7)
d=json.load(open('tools/blockbench/christmas/gingerbread.bbmodel'))
W=H=64
def faces(u,v,w,h,dd):
    return {"north":[u+dd,v+dd,u+dd+w,v+dd+h],"east":[u,v+dd,u+dd,v+dd+h],"south":[u+2*dd+w,v+dd,u+2*dd+2*w,v+dd+h],
            "west":[u+dd+w,v+dd,u+2*dd+w,v+dd+h],"up":[u+dd+w,v+dd,u+dd,v],"down":[u+dd+2*w,v,u+dd+w,v+dd]}
# partes do modelo do golem do jogo: nome, pivo (java), rotacao (rad, java), caixa (x,y,z,w,h,d), uv
import math
parts=[("head",(0,4,0),(0,0,0),(-4,-8,-4,8,8,8),(0,0)),
       ("left_arm",(5,6,1),(0,0,1.0),(-1,0,-1,12,2,2),(32,0)),
       ("right_arm",(-5,6,-1),(0,math.pi,-1.0),(-1,0,-1,12,2,2),(32,0)),
       ("upper_body",(0,13,0),(0,0,0),(-5,-10,-5,10,10,10),(0,16)),
       ("lower_body",(0,24,0),(0,0,0),(-6,-12,-6,12,12,12),(0,36))]
tmpl_g=d['groups'][1]; tmpl_e=d['elements'][0]
groups=[];elements=[];outl=[]
for name,(px,py,pz),(rx,ry,rz),(bx,by,bz,w,h,dd),(u,v) in parts:
    gid=str(uuid.uuid4()); eid=str(uuid.uuid4())
    g=dict(tmpl_g); g.update(name=name,uuid=gid,origin=[-px,24-py,pz],
        rotation=[round(-math.degrees(rx),4),round(-math.degrees(ry),4),round(math.degrees(rz),4)],children=[])
    groups.append(g)
    e=json.loads(json.dumps(tmpl_e)); e.update(name=name,uuid=eid,origin=[-px,24-py,pz],
        **{"from":[-(px+bx+w),24-(py+by+h),pz+bz],"to":[-(px+bx),24-(py+by),pz+bz+dd]},uv_offset=[u,v],inflate=-0.5)
    e['faces']={k:{"uv":uv,"texture":0} for k,uv in faces(u,v,w,h,dd).items()}
    elements.append(e); outl.append({"uuid":gid,"isOpen":True,"children":[eid]})
# textura original (provisoria, para pintar por cima): neve com sombra leve, galho marrom
img=Image.new('RGBA',(W,H),(0,0,0,0))
def paint(u,v,w,h,dd,kind):
    for f,(a,b,c,e) in faces(u,v,w,h,dd).items():
        x0,x1=sorted((a,c)); y0,y1=sorted((b,e))
        for y in range(int(y0),int(y1)):
            for x in range(int(x0),int(x1)):
                if kind=='snow':
                    t=(y-y0)/max(1,(y1-y0)); base=246-int(14*t) if f not in('down',) else 214
                    if f=='up': base=252
                    n=random.randint(-5,4); bl=random.choice([0,0,0,6])
                    img.putpixel((x,y),(base+n-4-bl,base+n-2,min(255,base+n+4),255))
                else:
                    n=random.randint(-10,10); c=(104+n,74+n,44+n,255) if (x+y)%5 else (82+n,57+n,33+n,255)
                    img.putpixel((x,y),c)
paint(0,0,8,8,8,'snow'); paint(32,0,12,2,2,'stick'); paint(0,16,10,10,10,'snow'); paint(0,36,12,12,12,'snow')
buf=io.BytesIO(); img.save(buf,'PNG'); img.save('tools/blockbench/christmas/golem/snow_golem.png')
t=dict(d['textures'][0]); t.update(name='snow_golem',uuid=str(uuid.uuid4()),source='data:image/png;base64,'+base64.b64encode(buf.getvalue()).decode())
d.update(name='snow_golem',model_identifier='snow_golem',elements=elements,groups=groups,outliner=outl,textures=[t],animations=[])
d['modded_entity_entity_class']='SnowGolem'
json.dump(d,open('tools/blockbench/christmas/golem/snow_golem.bbmodel','w'))
for e in elements: print(e['name'],e['from'],e['to'],e['origin'])
for g in groups: print(g['name'],g['rotation'])
