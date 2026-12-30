"""Packs UVs, paints textures, writes <Name>Geometry.java.  python tools/build_models.py . [model ...]
Only the *_dust.png files, from the textures as they are: python tools/build_models.py . dust"""
import sys,os,numpy as np
from PIL import Image
from spec import MODELS
OUT=sys.argv[1]
JAVA=f'{OUT}/src/main/java/dev/danya/behindtheglass/client/model'; TEX=f'{OUT}/src/main/resources/assets/behindtheglass/textures/entity'
os.makedirs(JAVA,exist_ok=True); os.makedirs(TEX,exist_ok=True)
rng=np.random.default_rng(3); G=rng.random((32,32,32))
def vn(p,f):
    q=p*f; i=np.floor(q).astype(int); t=q-i; t=t*t*(3-2*t); r=0
    for a in (0,1):
        for b in (0,1):
            for c in (0,1):
                w=(t[...,0] if a else 1-t[...,0])*(t[...,1] if b else 1-t[...,1])*(t[...,2] if c else 1-t[...,2])
                r=r+w*G[(i[...,0]+a)%32,(i[...,1]+b)%32,(i[...,2]+c)%32]
    return r
def fbm(p,f): return .5*vn(p,f)+.3*vn(p+7.3,f*2.1)+.2*vn(p+3.1,f*4.3)
C=lambda h: np.array([int(h[i:i+2],16) for i in (0,2,4)],float)
def mix(a,b,t): t=np.clip(t,0,1)[...,None]; return a*(1-t)+b*t
PAL=dict(listener=dict(hi='ece2d4',mid='c0b0a2',lo='7a645c',vein='8a5c6c',blood='6a1c18',grime='1c1612'),
         snatcher=dict(hi='8c8590',mid='4a4450',lo='1b1820',vein='3a1a2a',blood='4a1020',grime='120e14'),
         tenant=dict(hi='b9b2a4',mid='8a8377',lo='4a4541',vein='4b4a5c',blood='4a1512',grime='17130f'),
         bent=dict(hi='c0a99a',mid='8f7268',lo='4b302c',vein='5a2b35',blood='5c120f',grime='1a100d'),
         knocker=dict(hi='94907c',mid='6a6858',lo='35352c',vein='3a4038',blood='55130f',grime='12120e'),
         ripper=dict(hi='a89f98',mid='5d5654',lo='262122',vein='5a2a2a',blood='38100e',grime='0d0a0a'),
         mauler=dict(hi='6a6866',mid='232224',lo='0b0b0d',vein='1a1416',blood='3a0a0a',grime='060607'),
         gallows=dict(hi='7d725c',mid='3f392f',lo='1a1713',vein='2c1f1c',blood='3a1210',grime='0b0a08'))
def paint(model,c,face,p,uv,wh):
    """p: local 3d positions per texel, uv: 0..1 on face, wh: face size in texels"""
    P=PAL[model]; m=c['mat']; n=fbm(p+hash(model)%1*0+len(model)*5,.22); fine=rng.random(n.shape)
    y=(p[...,1]-c['o'][1])/max(c['s'][1],1)
    ed=np.minimum(np.minimum(uv[...,0]*wh[0],(1-uv[...,0])*wh[0]),np.minimum(uv[...,1]*wh[1],(1-uv[...,1])*wh[1]))
    col=None; a=np.full(n.shape,255.)
    if m in('skin','pale','raw'):
        hi,mid,lo=C(P['hi']),C(P['mid']),C(P['lo'])
        if m=='pale': hi,mid,lo=C('d8d0c2'),C('b3a798'),C('6b5b52')
        col=mix(lo*np.ones(n.shape+(3,)),mid,(n-.22)*3.2); col=mix(col,hi,(n-.5)*3)
        v=np.abs(vn(p+11,.33)-.5); col=mix(col,C(P['vein']),(v<.035)*.55*(vn(p,.12)>.42))
        s=np.abs(vn(p*np.array([2.2,.35,2.2])+31,.5)-.5); col=mix(col,lo,(s<.06)*.5)           # stretched-skin wrinkles
        st=vn(p+53,.16); col=mix(col,C(P['blood']),np.clip((st-.68)*5,0,.75))
        if c.get('rib'): col=mix(col,hi*1.05,(np.minimum(uv[...,1],1-uv[...,1])>.2)*.35) if face in('n','s','e','w') else col
        if c.get('hollow'): col=mix(col,lo*.45,c['hollow']*(1-np.abs(uv[...,0]-.5)*1.6))
        if m=='raw': col=mix(col,C('6d1a14'),.35+.6*(vn(p,.6)>.45)); col=mix(col,C('d6c9ae'),(vn(p+5,.7)>.72)*.8)
        g=c.get('grime',0)
        if g: col=mix(col,C(P['grime']),np.clip(g*(y*1.1-.25)+ (n-.5)*.7,0,.92))
        col*= (1-.30*(ed<1))[...,None]
        if face=='d': col*=.86
    elif m=='bone':
        col=mix(C('55493a')*np.ones(n.shape+(3,)),C('b5a988'),(n-.2)*2.2); col=mix(col,C(P['blood']),np.clip((vn(p+9,.4)-.62)*4,0,.8)); col*=(1-.25*(ed<1))[...,None]
    elif m=='gore':
        col=mix(C('140504')*np.ones(n.shape+(3,)),C('5b1510'),(n-.3)*2.6); f=np.abs(vn(p*np.array([.6,2.4,.6]),.5)-.5); col=mix(col,C('8c3228'),(f<.05)*.7); col*=(1-.5*c.get('hollow',0))
    elif m=='throat':
        col=mix(C('080202')*np.ones(n.shape+(3,)),C('4a100f'),(n-.32)*2.4)
    elif m=='void': col=C('050304')*np.ones(n.shape+(3,))
    elif m=='teeth':
        col=mix(C('6d5a35')*np.ones(n.shape+(3,)),C('cfc19a'),.35+.65*(1-y)+(n-.5)); col=mix(col,C('3b0d0a'),np.clip((vn(p+3,.5)-.6)*4,0,.8))
    elif m=='nail': col=mix(C('0e0b09')*np.ones(n.shape+(3,)),C('4a3d2c'),n*.8)
    elif m=='hair': col=mix(C('0b0a0a')*np.ones(n.shape+(3,)),C('2a2521'),fine*.5+(n-.4))
    elif m=='fur':
        # Ink strokes: near black, with thin grey hairs that follow the body downwards.
        s=vn(p*np.array([2.6,.32,2.6])+17,.55); s2=vn(p*np.array([3.4,.5,3.4])+71,.7); col=mix(C(P['lo'])*np.ones(n.shape+(3,)),C(P['mid']),(n-.25)*2.2)
        col=mix(col,C(P['hi']),np.clip((s-.58)*4,0,.75)*c.get('light',.8)); col=mix(col,C(P['lo']),np.clip((s2-.55)*5,0,.8))
        if c.get('red'): col=mix(col,C('8c1412'),np.clip((s-.42)*3,0,1)*c['red'])
        if face=='d': col*=.7
        if face=='u': col=mix(col,C(P['hi']),.12)
    elif m=='limb':
        col=mix(C('1c1216')*np.ones(n.shape+(3,)),C('6b3a44'),(n-.2)*1.9); col=mix(col,C('8e2f3c'),c.get('joint',0)*np.clip(1.2-abs(y-.5)*2,0,1)); col*=(1-.2*(ed<1))[...,None]
    elif m=='bugeye': col=C('8c5a4e')*np.ones(n.shape+(3,))
    elif m=='wing':
        # Seen from the side: chord from the front edge to the back, length from the root to the tip.
        L=c['at']+(c['o'][1]+c['s'][1]-p[...,1]); q=(p[...,2]+1); t=L/68; wide=19*np.clip(1.15*np.sin(np.pi*np.clip(t*.86+.1,0,1))**.7,0,1)
        glow=np.clip(1.15-t*1.7,0,1); col=mix(C('54343c')*np.ones(n.shape+(3,)),C('c8323a'),glow*.9+(n-.5)*.5); vein=np.zeros(n.shape,bool)
        for slope,at in ((.03,.5),(.12,-1),(.23,-2),(.36,-3),(.52,-5)): vein|=np.abs(q-(at+slope*L+np.sin(L*.21+slope*30)*.7))<.55
        vein|=(np.abs((L+q*.9)%13-6)<.5)&(q>2); col=np.where(vein[...,None],C('2a0d14')+glow[...,None]*C('4a0808'),col)
        a=np.where(vein,235.,120.+50*glow+30*(n-.5)); a=np.where((q>wide-1.2*fine-(vn(p,.35)>.62)*2.5)&(face in('e','w')),0,a)
        if face not in('e','w'): a=np.zeros(n.shape)
    elif m=='claw': col=mix(C('2a0606')*np.ones(n.shape+(3,)),C('9c120e'),np.clip(1.1*np.sin(np.pi*np.clip(y,0,1))+.8*(n-.5),0,1))
    elif m=='redeye': col=C('ff5a40')*np.ones(n.shape+(3,))
    elif m=='lamp': col=C('f0d98a')*np.ones(n.shape+(3,))
    elif m=='eye': col=C('d9d3c4')*np.ones(n.shape+(3,))
    e=np.zeros(n.shape+(4,))
    if m=='eye':
        if face=='n':
            X=np.floor(uv[...,0]*wh[0]); Y=np.floor(uv[...,1]*wh[1]); pup=(X==1)&(Y==1)      # pinprick pupil in a wide eye
            e[...,:3]=C('4a4438'); e[...,3]=255; col[Y==2]=C('8a4a40'); e[Y==2,:3]=C('241210'); e[pup]=(0,0,0,0); col[pup]=C('040303')
        else: col*=.35
    if m=='glint': col=C('f0e6cc')*np.ones(n.shape+(3,)); e[...,:3]=C('d8c9a0'); e[...,3]=255 if face=='n' else 0; e[...,:3]*=(face=='n')
    if m=='lamp': e[...,:3]=C('e0a838') if face=='n' else C('5a3c10'); e[...,3]=255
    if m=='claw': e[...,:3]=C('1c0302'); e[...,3]=255
    if m=='redeye':
        e[...,:3]=C('ff2a18') if face=='n' else C('7a0c06'); e[...,3]=255
        if face=='n': e[(np.floor(uv[...,0]*wh[0])==wh[0]//2)&(uv[...,1]<.6),:3]=C('ffd0b8')
    if m=='bugeye':
        X=np.floor(uv[...,0]*wh[0]); Y=np.floor(uv[...,1]*wh[1]); pup=(X>=1)&(X<=2)&(Y>=1)&(Y<=2)&(wh[0]>1)&(face=='n')
        e[...,:3]=C('4a1c18'); e[...,3]=255; col[pup]=C('0c0406'); e[pup]=(0,0,0,0)
        if wh[0]>1 and face=='n': e[(X==1)&(Y==1)]=(255,240,235,255)
    if m=='wing': e[...,:3]=C('5a0c10')*np.clip(1-L/40,0,1)[...,None]; e[...,3]=np.where((a>0)&(L<40),255,0)
    if m=='ember': col=C('c8452a')*np.ones(n.shape+(3,)); e[...,:3]=C('b03418') if face=='n' else 0; e[...,3]=255 if face=='n' else 0
    f=c.get('face')
    U=np.floor(uv[...,0]*wh[0]).astype(int); V=np.floor(uv[...,1]*wh[1]).astype(int)
    if f and face=='n':
        dk=C('120a09')
        if f in('tenant_top','bent'):
            for ex in (2,7):
                d=np.hypot((U-ex)*.8,(V-(5 if f=='tenant_top' else 4))*.75); col=mix(col,dk,np.clip(1.25-d*.36,0,.95))
            col=mix(col,C(P['blood'])*.6,((U==2)|(U==7)|(U==8))*(V>5)*(fine>.3)*.8)          # weeping streaks
        if f=='tenant_mid': col=mix(col,dk,((V>=1)*.75)); col=mix(col,C(P['blood'])*.6,((U==2)|(U==7))*.8)
        if f=='sewn':
            col=mix(col,dk,((V==4)&(U>0)&(U<9))*.95); col=mix(col,C('201a16'),(((V==3)|(V==5))&(U%2==1))*.95); col=mix(col,dk,((V==8)&(U>1)&(U<8))*.95); col=mix(col,C('201a16'),(((V==7)|(V==9))&(U%2==0)&(U>0)&(U<9))*.9)
        if f=='inner':
            for ex in (2,5): d=np.hypot(U-ex,(V-4)); col=mix(col,C('3a1a18'),np.clip(1.1-d*.35,0,.9))
        if f=='blind':
            # Skin has grown over the place where the eyes should be
            for ex in (2,6):
                d=np.hypot((U-ex)*.75,(V-4)*.95); col=mix(col,C(P['lo'])*.42,np.clip(1.25-d*.5,0,.92)); col=mix(col,C(P['hi']),(np.abs(d-2.6)<.5)*.4)
            col=mix(col,C(P['vein']),((V==4)&(U!=4))*.35); col=mix(col,dk,(V>=8)*.35*(fine>.35))
        if f=='chin': col=mix(col,C(P['blood'])*.7,(fine>.45)*(1-uv[...,1])*.9)
    if f in('tenant_top','bent') and face in('e','w'): col=mix(col,C(P['lo'])*.6,np.clip((n-.45)*2,0,.5))
    col=np.clip(col*(.93+.14*fine)[...,None],0,255)
    return np.dstack([col,a]),e
def cubes(part):
    for c in part.cubes: yield c
    for k in part.kids: yield from cubes(k)
def build(name):
    fn,size=MODELS[name]; root=fn(); cs=list(cubes(root)); 
    order=sorted(cs,key=lambda c:-(c['s'][1]+c['s'][2])); x=y=sh=0
    for c in order:
        w,h,d=c['s']; assert all(float(v).is_integer() for v in c['s']),c
        W,H=2*(w+d),h+d
        if x+W>size: x=0; y+=sh; sh=0
        c['uv']=(x,y); x+=W; sh=max(sh,H)
    used=y+sh; H=256 if used<=256 else 512; assert used<=H,(name,used)
    img=np.zeros((H,size,4)); em=np.zeros((H,size,4))
    for c in cs:
        w,h,d=c['s']; u,v=c['uv']; X,Y,Z=c['o']
        faces={'u':(u+d,v,w,d),'d':(u+d+w,v,w,d),'w':(u,v+d,d,h),'n':(u+d,v+d,w,h),'e':(u+d+w,v+d,d,h),'s':(u+2*d+w,v+d,w,h)}
        for f,(fx,fy,fw,fh) in faces.items():
            jj,ii=np.mgrid[0:fh,0:fw]; s=(ii+.5)/fw; t=(jj+.5)/fh; o=np.ones_like(s)
            if f=='n': p=(X+s*w,Y+t*h,Z*o)
            elif f=='s': p=(X+(1-s)*w,Y+t*h,(Z+d)*o)
            elif f=='w': p=(X*o,Y+t*h,Z+(1-s)*d)
            elif f=='e': p=((X+w)*o,Y+t*h,Z+s*d)
            elif f=='u': p=(X+s*w,Y*o,Z+(1-t)*d)
            else: p=(X+s*w,(Y+h)*o,Z+(1-t)*d)
            a,e=paint(name,c,f,np.stack(p,-1).astype(float),np.dstack([s,t]),(fw,fh))
            img[fy:fy+fh,fx:fx+fw]=a; em[fy:fy+fh,fx:fx+fw]=e
    Image.fromarray(img.astype('uint8')).save(f'{TEX}/{name}.png'); Image.fromarray(em.astype('uint8')).save(f'{TEX}/{name}_eyes.png')
    cn=name.capitalize()+'Geometry'; L=[]; F=lambda v:f'{round(float(v),4)}F'
    def emit(p,parent,var):
        b='CubeListBuilder.create()'
        for c in p.cubes:
            b+=f'\n            .texOffs({c["uv"][0]}, {c["uv"][1]}).addBox({", ".join(F(v) for v in c["o"]+c["s"])}, new CubeDeformation({F(c["g"])}))'
        pose=f'PartPose.offset({", ".join(F(v) for v in p.pivot)})' if p.rot==(0,0,0) else f'PartPose.offsetAndRotation({", ".join(F(v) for v in p.pivot)}, {", ".join(F(np.radians(v)) for v in p.rot)})'
        L.append(f'        {"PartDefinition "+var+" = " if p.kids else ""}{parent}.addOrReplaceChild("{p.name}", {b},\n            {pose});')
        for k in p.kids: emit(k,var,'p_'+k.name)
    emit(root,'mesh.getRoot()','p_root')
    open(f'{JAVA}/{cn}.java','w',newline='\n').write(f'''package dev.danya.behindtheglass.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * GENERATED by tools/build_models.py from tools/spec.py. Do not edit by hand.
 * {len(cs)} boxes. Built at double resolution (32 units per block); the renderer scales it by 0.5.
 */
public final class {cn} {{
    private {cn}() {{}}

    public static LayerDefinition create() {{
        MeshDefinition mesh = new MeshDefinition();
'''+'\n'.join(L)+f'''
        return LayerDefinition.create(mesh, {size}, {H});
    }}
}}
''')
    print(name,len(cs),'boxes, texture',size,H,'used',used)
def dust(name):
    """The texture for crumbling. Alpha is the order in which texels disappear: clumps first, with a ragged edge."""
    a=np.asarray(Image.open(f'{TEX}/{name}.png').convert('RGBA')).astype(float); h,w=a.shape[:2]; r=np.random.default_rng(5)
    yy,xx=np.mgrid[0:h,0:w]; v=fbm(np.dstack([xx,yy,xx*0]).astype(float),.13)+.22*r.random((h,w)); rank=v.ravel().argsort().argsort().reshape(h,w)/(h*w)
    a[...,:3]*=.72; a[...,3]=np.where(a[...,3]>0,6+244*rank,0); Image.fromarray(a.astype('uint8')).save(f'{TEX}/{name}_dust.png')
def gallows_shape():
    """Middle of every piece of the tentacles on the head, for the hitboxes on the server, which has no model."""
    def rot(d):
        x,y,z=np.radians(d); c,s=np.cos,np.sin
        return np.array([[c(z),-s(z),0],[s(z),c(z),0],[0,0,1]])@np.array([[c(y),0,s(y)],[0,1,0],[-s(y),0,c(y)]])@np.array([[1,0,0],[0,c(x),-s(x)],[0,s(x),c(x)]])
    out=[]
    def walk(p,M,o):
        o=o+M@np.array(p.pivot,float); M=M@rot(p.rot)
        if p.name[0]=='t' and p.name[1].isdigit():
            b=p.cubes[0]; m=o+M@(np.array(b['o'],float)+np.array(b['s'],float)/2); out.append((m[0]/4,-m[1]/4,-m[2]/4))
        for k in p.kids: walk(k,M,o)
    root=MODELS['gallows'][0]()
    for k in root.kids: walk(k,np.eye(3),np.zeros(3))
    rows=',\n'.join('        {'+', '.join(f'{v:.2f}' for v in q)+'}' for q in out)
    open(f'{OUT}/src/main/java/dev/danya/behindtheglass/entity/GallowsShape.java','w',newline='\n').write(f'''package dev.danya.behindtheglass.entity;

/** GENERATED by tools/build_models.py from tools/spec.py. Do not edit by hand. */
final class GallowsShape {{
    /** Pieces of the tentacles on the head at rest, in blocks from the feet: to the side, up, to the front. */
    static final double[][] TENTACLES = {{
{rows}
    }};

    private GallowsShape() {{}}
}}
''')
if sys.argv[2:]==['dust']:
    for n in MODELS: dust(n)
    sys.exit()
for n in sys.argv[2:] or MODELS:
    build(n)
    dust(n)
    if n=='gallows': gallows_shape()
