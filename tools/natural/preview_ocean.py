# Natural+: previa do mar fora do jogo com os shaders de verdade (pip install moderngl; roda ate sem placa de video).
#   python3 tools/natural/preview_ocean.py <nome>   -> /tmp/claude-0/prev/<nome>_{clear,rain,storm,sunset}.png
# Preview offline do mar do Natural+ com os shaders de verdade (moderngl + llvmpipe)
import moderngl, numpy as np, math, json, sys, re
from PIL import Image
import os
ROOT=os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..') + '/'
SH=ROOT+'natural/src/main/resources/assets/binosnatural/shaders/core/'
W,H=960,540
ctx=moderngl.create_standalone_context(backend='egl',require=330)

def waves(rain,thunder,daytime=6000,gametime=1234,scale=1.0, cfg=None):
    import importlib
    c=cfg
    G=9.81; LOOP=1200.0; PER=len(c['LEN'])
    LEN=c['LEN']; SPREAD=c['SPREAD']; CALM=c['CALM']; STORM=c['STORM']
    h=c['H'](rain,thunder)*scale
    storm=min(1,max(0,c['STORMK'](h)))
    sharp=c['SHARP'](storm)
    t=(gametime%(int(LOOP*20)))/20.0
    def hsh(v):
        z=(v+0x9E3779B97F4A7C15)&0xFFFFFFFFFFFFFFFF
        z=((z^(z>>30))*0xBF58476D1CE4E5B9)&0xFFFFFFFFFFFFFFFF
        z=((z^(z>>27))*0x94D049BB133111EB)&0xFFFFFFFFFFFFFFFF
        z=z^(z>>31); return (z>>11)*2.0**-53
    day=daytime//24000; tod=daytime%24000; w=min(1,tod/2400); w=w*w*(3-2*w)
    WS=[]
    GW=[1.0,1.0,0.95,0.85,0.7,0.55,0.4,0.3]; GR=[]
    for o,dd,wt in ((0,day,w),(PER,day-1,1-w)):
        windg=hsh(dd*7919+13)*math.pi*2
        for g in range(2):
            ga=windg+(hsh(dd*389+g*7)-0.5)*1.2; gl=(200 if g==0 else 330)*(0.85+0.3*hsh(dd*211+g))
            n=max(1,round((0.07 if g==0 else 0.045)*LOOP/(2*math.pi)))
            GR.append((math.cos(ga),math.sin(ga),2*math.pi/gl,n*2*math.pi/LOOP,hsh(dd*613+g*17)*math.pi*2))
        wind=hsh(dd*7919+13)*math.pi*2
        for i in range(PER):
            a=wind+SPREAD[i]*(0.6+0.8*hsh(dd*71+i))+(hsh(dd*131+i)-0.5)*0.9
            k=2*math.pi/(LEN[i]*(0.8+0.4*hsh(dd*53+i*3))); om=math.sqrt(G*k); n=max(1,round(om*LOOP/(2*math.pi))); om=n*2*math.pi/LOOP
            full=h*(CALM[i]+(STORM[i]-CALM[i])*storm)
            amp=full*wt; qa=min(sharp/(k*PER),full)*wt
            seed=hsh(dd*977+i*31+5)*math.pi*2
            WS.append((math.cos(a),math.sin(a),k,amp,qa,om,seed,GW[i]))
    wind=hsh(day*7919+13)*math.pi*2
    return dict(W=WS,G=GR,t=t,storm=storm,h=h,wind=(math.cos(wind),math.sin(wind)))

def render(out, patch=None, cz=100.0, rain=0, thunder=0, sun_deg=35, sun_az=0, cam_h=2.2, pitch=-6, yaw=0, cfg=None, sky=(0.47,0.65,1.0), fog=(0.75,0.85,1.0), daylight=1.0, linear=0):
    s=waves(rain,thunder,cfg=cfg)
    vsh=open(SH+'natural_ocean.vsh').read(); fsh=open(SH+'natural_ocean.fsh').read()
    if patch: fsh=patch(fsh)
    prog=ctx.program(vertex_shader=vsh.replace('#version 150','#version 330'), fragment_shader=fsh.replace('#version 150','#version 330'))
    # mesh polar
    SEG,RINGS=192,152; b=2*math.pi/SEG; a=0.25/b
    r=[a*(math.exp(b*i)-1) for i in range(RINGS+1)]
    verts=[]
    for i in range(RINGS):
        for j in range(SEG):
            t0,t1=j*b,(j+1)*b; r0,r1=r[i],r[i+1]
            p=[(math.cos(t0)*r0,0,math.sin(t0)*r0),(math.cos(t0)*r1,0,math.sin(t0)*r1),(math.cos(t1)*r1,0,math.sin(t1)*r1),(math.cos(t1)*r0,0,math.sin(t1)*r0)]
            verts+= [p[0],p[1],p[2],p[0],p[2],p[3]]
    vbo=ctx.buffer(np.array(verts,'f4').tobytes())
    vao=ctx.vertex_array(prog,[(vbo,'3f','Position')])
    # textures: mask (deep ocean, island at +x far), color
    N=1024
    yy,xx=np.mgrid[0:N,0:N]
    camx,camz=100.0,cz   # camera world pos (anchor 0)
    # depth field: 25 everywhere, shore toward z=-? : island centered at (100,-120)->wrap
    dx=((xx-100+512)%1024)-512; dz=((yy-(100-90)+512)%1024)-512
    dist=np.sqrt(dx**2+(dz*1.0)**2)  # ilha em (100,10)
    depth=np.clip((dist-25)*0.4,0,20).astype(int)
    drawn=depth>=cfg.get('MIN_DEPTH',3)
    def ampOf(d):
        md=cfg.get('AMP0',3); fd=14
        k=np.clip((d-md)/(fd-md),0,1); return k*k*(3-2*k)
    m=np.zeros((N,N,4),np.uint8)
    m[...,0]=np.where(drawn,np.round(ampOf(depth)*255),0); m[...,1]=np.minimum(255,depth*12); m[...,3]=np.where(drawn,255,0)
    m[...,2]=np.clip((dist-25)*2,0,255).astype(np.uint8)   # distancia ate a terra (ilha de raio 25)
    mask=ctx.texture((N,N),4,m.tobytes()); mask.filter=(moderngl.NEAREST,moderngl.NEAREST)
    col=np.zeros((N,N,4),np.uint8); col[...]=(0x3F,0x76,0xE4,255)
    colt=ctx.texture((N,N),4,col.tobytes()); colt.filter=(moderngl.NEAREST,moderngl.NEAREST)
    det=Image.open(ROOT+'natural/src/main/resources/assets/binosnatural/textures/environment/ocean_detail.png').convert('RGBA')
    dt=ctx.texture(det.size,4,det.tobytes()); dt.build_mipmaps(); dt.filter=(moderngl.LINEAR_MIPMAP_LINEAR,moderngl.LINEAR); dt.repeat_x=dt.repeat_y=True
    # matrices
    fov=70; asp=W/H; f=1/math.tan(math.radians(fov)/2); n_,fa=0.05,1000
    P=np.array([[f/asp,0,0,0],[0,f,0,0],[0,0,(fa+n_)/(n_-fa),2*fa*n_/(n_-fa)],[0,0,-1,0]],'f4')
    cy,sy=math.cos(math.radians(yaw)),math.sin(math.radians(yaw)); cp,sp=math.cos(math.radians(pitch)),math.sin(math.radians(pitch))
    # MC: look dir for yaw 0 = +Z. view matrix: rotate so +Z forward -> -Z
    Ry=np.array([[-cy,0,sy,0],[0,1,0,0],[-sy,0,-cy,0],[0,0,0,1]],'f4')  # yaw 0: x->-x, z->-z (look +z)
    Rx=np.array([[1,0,0,0],[0,cp,sp,0],[0,-sp,cp,0],[0,0,0,1]],'f4')
    MV=Rx@Ry
    def U(name,val):
        if name in prog: prog[name].value=val
    U('ModelViewMat',tuple(MV.T.flatten())); U('ProjMat',tuple(P.T.flatten()))
    U('CamMod',(camx,camz)); U('SnapRel',(math.floor(camx*4)/4-camx, math.floor(camz*4)/4-camz)); U('SurfaceRel',-cam_h); U('MaxDist',300.0)
    for i,(dx_,dz_,k,amp,qa,om,seed,gw) in enumerate(s['W']):
        off=(-om*s['t']+seed)%(2*math.pi)
        U(f'WaveA{i}',(dx_,dz_,k,amp)); U(f'WaveB{i}',(off,qa,om,gw))
    for j,(gx,gz,gk,gom,gs) in enumerate(s['G']):
        U(f'Group{j//2}{j%2}',(gx,gz,gk,(-gom*s['t']+gs)%(2*math.pi)))
    U('Near',n_); U('Far',fa); U('ShoreH',min(2.8,0.9+0.35*s['h'])); U('ShoreW',round(0.9*1200/(2*math.pi))*2*math.pi/1200)
    sa=math.radians(sun_deg); az=math.radians(sun_az)
    U('SunDir',(math.cos(sa)*-math.sin(az), math.sin(sa), math.cos(sa)*math.cos(az)))
    U('SkyCol',sky); U('DayLight',daylight); U('Storm',s['storm']); U('Rain',float(rain)); U('Time',s['t']); U('Wind',s['wind'])
    U('WaveH',max(0.3,s['h'])); U('UseSceneDepth',0.0); U('ScreenSize',(W,H)); U('OFogColor',(*fog,1.0)); U('OFogStart',150.0); U('OFogEnd',200.0); U('OFogShape',1)
    U('MaskTex',0); U('ColorTex',1); U('DetailTex',2)
    mask.use(0); colt.use(1); dt.use(2)
    fbo=ctx.simple_framebuffer((W,H)); fbo.use()
    # background sky gradient
    img=np.zeros((H,W,3),'f4')
    for yrow in range(H):
        ndc=1-2*yrow/H; ang=math.degrees(math.atan(ndc/f))+(-pitch)*-1
        k=min(1,max(0,(ang)/30))
        img[yrow]=np.array(fog)*(1-k)+np.array(sky)*k
    bg=(np.clip(img,0,1)*255).astype(np.uint8)
    seabed=ctx.program(vertex_shader='#version 330\nin vec3 p;uniform mat4 M;uniform mat4 Pm;out float d;void main(){d=length(p);gl_Position=Pm*M*vec4(p,1);}',
        fragment_shader='#version 330\nin float d;out vec4 c;void main(){c=vec4(mix(vec3(0.55,0.5,0.35),vec3(0.75,0.85,1.0),clamp(d/200.,0.,1.)),1);}')
    fbo.clear(0,0,0,1)
    ctx.enable(moderngl.DEPTH_TEST)
    # draw bg as texture quad
    bt=ctx.texture((W,H),3,np.flipud(bg).tobytes())
    q=ctx.program(vertex_shader='#version 330\nin vec2 p;out vec2 uv;void main(){uv=p*0.5+0.5;gl_Position=vec4(p,0.9999,1);}',fragment_shader='#version 330\nin vec2 uv;uniform sampler2D t;out vec4 c;void main(){c=texture(t,uv);}')
    qb=ctx.buffer(np.array([-1,-1,1,-1,1,1,-1,-1,1,1,-1,1],'f4').tobytes()); bt.use(3); q['t']=3
    ctx.disable(moderngl.DEPTH_TEST); ctx.vertex_array(q,[(qb,'2f','p')]).render(); ctx.enable(moderngl.DEPTH_TEST)
    # seabed at -12 (deep) - approximate
    # fundo/ilha seguindo a profundidade da mascara (relativo a camera)
    G=2.0; R=260; tv=[]
    def hgt(wx,wz):
        ddx=((wx-100+512)%1024)-512; ddz=((wz-10+512)%1024)-512; dd=math.hypot(ddx,ddz)
        return (-min(max((dd-25)*0.4,0),20) + (max(0,25-dd)*0.25)) - 0.11
    for gx in np.arange(-R,R,G):
        for gz in np.arange(-R,R,G):
            q=[(gx,gz),(gx+G,gz),(gx+G,gz+G),(gx,gz+G)]
            pts=[(x,hgt(camx+x,camz+z)-cam_h,z) for x,z in q]
            tv+=[pts[0],pts[1],pts[2],pts[0],pts[2],pts[3]]
    tbuf=ctx.buffer(np.array(tv,'f4').tobytes())
    seabed['M'].value=tuple(MV.T.flatten()); seabed['Pm'].value=tuple(P.T.flatten())
    dtex=ctx.depth_texture((W,H)); dtex.compare_func=''; dfbo=ctx.framebuffer(depth_attachment=dtex); dfbo.use(); dfbo.clear(depth=1.0)
    ctx.vertex_array(seabed,[(tbuf,'3f','p')]).render()
    fbo.use()
    ctx.vertex_array(seabed,[(tbuf,'3f','p')]).render()
    dtex.use(4); U('SceneDepth',4); U('SceneDepth2',4)
    ctx.enable(moderngl.BLEND); ctx.blend_func=moderngl.SRC_ALPHA,moderngl.ONE_MINUS_SRC_ALPHA
    vao.render()
    data=fbo.read(components=3)
    Image.frombytes('RGB',(W,H),data).transpose(Image.FLIP_TOP_BOTTOM).save(out)
    ctx.disable(moderngl.BLEND)


NEW=dict(LEN=[62,39,25,16,10.5,6.8,4.4,2.9],SPREAD=[0,0.4,-0.35,0.75,-0.8,1.1,-1.25,0.25],
  CALM=[.06,.10,.15,.18,.17,.14,.11,.09],STORM=[.34,.24,.15,.10,.07,.05,.03,.02],
  H=lambda r,t:1.0+1.6*r+2.4*t, STORMK=lambda h:(h-1)/4, SHARP=lambda st:0.72+0.18*st, MIN_DEPTH=1, AMP0=1)
if __name__=='__main__':
    import sys
    tag=sys.argv[1] if len(sys.argv)>1 else 'n'
    render(f'/tmp/claude-0/prev/{tag}_clear.png',cfg=NEW,cam_h=1.6)
    render(f'/tmp/claude-0/prev/{tag}_rain.png',rain=1,cfg=NEW,sky=(0.42,0.48,0.56),fog=(0.55,0.6,0.66),daylight=0.75,cam_h=2.0)
    render(f'/tmp/claude-0/prev/{tag}_storm.png',rain=1,thunder=1,cfg=NEW,sky=(0.25,0.28,0.32),fog=(0.32,0.34,0.38),daylight=0.55,cam_h=3.5,pitch=-10)
    render(f'/tmp/claude-0/prev/{tag}_sunset.png',cfg=NEW,sun_deg=6,sun_az=0,sky=(0.35,0.42,0.6),fog=(0.95,0.6,0.35),daylight=0.7,cam_h=1.6)
    render(f'/tmp/claude-0/prev/{tag}_shore.png',cfg=NEW,cam_h=14,pitch=-30,yaw=180)
    render(f'/tmp/claude-0/prev/{tag}_top.png',cfg=NEW,cam_h=60,pitch=-60)
    render(f'/tmp/claude-0/prev/{tag}_night.png',cfg=NEW,sun_deg=-30,sky=(0.02,0.03,0.07),fog=(0.04,0.05,0.09),daylight=0.2,cam_h=2.0)
    render(f'/tmp/claude-0/prev/{tag}_shore2.png',cfg=NEW,cz=52.0,cam_h=5,pitch=-22,yaw=180)
    print('ok')
