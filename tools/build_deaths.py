"""Finds how a dead monster lies on the ground, from the boxes in spec.py: flat, nothing below the ground, no limb inside the body.
Writes LyingPoses.java.  python tools/build_deaths.py ."""
import sys,numpy as np
from concurrent.futures import ProcessPoolExecutor
from scipy.optimize import minimize
from spec import MODELS
rad=np.pi/180
def rot(d):
    (sx,sy,sz),(cx,cy,cz)=np.sin(np.multiply(d,rad)),np.cos(np.multiply(d,rad))
    return np.array([[cz*cy,cz*sy*sx-sz*cx,cz*sy*cx+sz*sx],[sz*cy,sz*sy*sx+cz*cx,sz*sy*cx-cz*sx],[-sy,cy*sx,cy*cx]])

class Rig:
    def __init__(s,name):
        s.parts=[]; s.parent=[]; root=MODELS[name][0]()
        def walk(p,k):
            i=len(s.parts); s.parts.append(p); s.parent.append(k)
            for q in p.kids: walk(q,i)
        for q in root.kids: walk(q,-1)
        s.name={}
        for i,p in enumerate(s.parts): s.name.setdefault(p.name,i)
        s.rest=np.array([[*p.pivot,*p.rot] for p in s.parts],float)
        s.lo=[np.array([b['o'] for b in p.cubes],float).reshape(-1,3) for p in s.parts]; s.size=[np.array([b['s'] for b in p.cubes],float).reshape(-1,3) for p in s.parts]
        k=np.array([[a,b,c] for a in (0,1) for b in (0,1) for c in (0,1)],float)
        s.corner=[(l[:,None]+k[None]*z[:,None]).reshape(-1,3) for l,z in zip(s.lo,s.size)]
    def frames(s,pose):
        out=[]
        for i,k in enumerate(s.parent):
            m=rot(pose[i,3:]); o=pose[i,:3]
            out.append((m,o) if k<0 else (out[k][0]@m,out[k][1]+out[k][0]@o))
        return out
    def points(s,f): return [o+c@m.T for (m,o),c in zip(f,s.corner)]

# name: (where the search starts, what may change and how far, limbs, trunk). Angles in degrees, y in units
def sides(d): return {k.replace('*',c):([v[0],v[1]*g,v[2]*g] if len(v)==3 else v) for k,v in d.items() for c,g in (('l',1),('r',-1))}
START=dict(
 tenant={'pelvis':[84,0,0],'abdomen':[2,0,3],'chest':[2,0,3],'neck1':[2,0,0],'neck2':[0,0,6],'head':[-4,58,0],'jaw':[10,0,0],'hair_l':[4,0,-10],'hair_r':[4,0,10],'hair_b':[0,0,0],
   'thigh_l':[2,0,-10],'thigh_r':[-6,0,18],'shin_l':[4,0,-4],'shin_r':[10,0,-26],'foot_l':[62,0,0],'foot_r':[62,0,0],
   'arm_l':[-4,0,-128],'arm_r':[-4,0,48],'fore_l':[0,0,-34],'fore_r':[0,0,-40],'hand_l':[0,0,0],'hand_r':[0,0,0],'thumb_l':[0,0,38],'thumb_r':[0,0,-38]},
 knocker={'pelvis':[80,0,0],'chest':[4,0,0],'neck':[-10,0,0],'head':[0,50,6],'door_l':[0,2,0],'door_r':[0,-2,0],'inner':[0,0,0],'inner_head':[0,0,0],'inner_jaw':[6,0,0],'inner_arm_l':[-8,0,-6],'inner_arm_r':[-8,0,6],
   'thigh_l':[4,0,-10],'thigh_r':[4,0,8],'shin_l':[6,0,-4],'shin_r':[6,0,4],'foot_l':[60,0,0],'foot_r':[60,0,0],
   'arm_l':[-4,0,-120],'arm_r':[-4,0,34],'fore_l':[0,0,-30],'fore_r':[0,0,-24],'hand_l':[0,0,0],'fist':[0,0,0]},
 mauler={'pelvis':[80,0,0],'abdomen':[4,0,2],'chest':[4,0,0],'neck':[-6,0,0],'head':[-8,24,30],'jaw':[8,0,0],
   'thigh_l':[2,0,-24],'thigh_r':[2,0,16],'shin_l':[8,0,20],'shin_r':[8,0,-10],'hock_l':[6,0,2],'hock_r':[6,0,-2],'paw_l':[50,0,0],'paw_r':[50,0,0],
   'arm_l':[-4,0,-122],'arm_r':[-4,0,46],'fore_l':[0,0,-26],'fore_r':[0,0,-30],'hand_l':[0,0,0],'hand_r':[0,0,0]},
 listener={'pelvis':[82,0,0],'abdomen':[2,0,3],'chest':[2,0,2],'neck':[2,0,4],'head':[-6,54,0],'jaw':[10,0,0],'ear_l':[0,20,-6],'ear_r':[0,-20,6],'fold_l':[0,-10,0],'fold_r':[0,10,0],'lobe_l':[0,0,0],'lobe_r':[0,0,0],
   'thigh_l':[2,0,-12],'thigh_r':[-6,0,16],'shin_l':[4,0,-4],'shin_r':[10,0,-22],'foot_l':[62,0,0],'foot_r':[62,0,0],
   'arm_l':[-4,0,-124],'arm_r':[-4,0,52],'fore_l':[0,0,-34],'fore_r':[0,0,-40],'hand_l':[0,0,0],'hand_r':[0,0,0],'thumb_l':[0,0,38],'thumb_r':[0,0,-38]},
 bent={'body':[0,4,0],'chest':[2,0,0],'neck1':[6,0,0],'neck2':[6,0,0],'head':[0,30,0],'jaw':[-10,0,0],'tongue':[0,0,0],'tongue2':[0,0,0],'hair':[0,0,0],'abdomen':[-2,0,0],'pelvis':[-2,0,0],
   'up_fl':[0,24,-92],'up_fr':[0,-10,92],'up_bl':[0,-26,-92],'up_br':[0,34,92],'lo_fl':[50,0,4],'lo_fr':[30,0,-4],'lo_bl':[-46,0,4],'lo_br':[-34,0,-4],'hand_fl':[0,0,4],'hand_fr':[0,0,-4],'hand_bl':[0,0,4],'hand_br':[0,0,-4]},
 ripper={'body':[0,-4,0],'chest':[2,0,0],'neck':[6,0,0],'head':[0,18,4],'jaw_l':[0,-8,0],'jaw_r':[0,16,0],'tongue':[4,0,0],'abdomen':[-2,0,0],'pelvis':[-2,0,0],
   'up_fl':[0,40,-92],'up_fr':[0,-28,92],'up_ml':[0,2,-92],'up_mr':[0,6,92],'up_bl':[0,-28,-92],'up_br':[0,38,92],'lo_fl':[34,0,4],'lo_fr':[46,0,-4],'lo_ml':[24,0,4],'lo_mr':[-22,0,-4],'lo_bl':[-36,0,4],'lo_br':[-24,0,-4],
   **{f'hand_{a}{c}':[0,0,-4 if c=='r' else 4] for a in 'fmb' for c in 'lr'}},
 snatcher={'body':[2,0,0],'abdomen':[-2,0,0],'abdomen2':[0,0,0],'neck':[4,0,0],'head':[-34,0,14],'jaw':[14,0,0],'beard':[-20,0,0],
   **{f'up_{i}':[-91,0,0] for i in range(6)},**{f'lo_{i}':[2,0,[24,-20,-34,-34,18,30][i]] for i in range(6)},
   'wing_l':[-30,0,88],'wing_r':[-24,0,-88],'tip_l':[0,0,4],'tip_r':[0,0,-4]})
HEIGHT=dict(listener=('pelvis',-6),tenant=('pelvis',-6),knocker=('pelvis',-9),mauler=('pelvis',-10),bent=('body',-8),ripper=('body',-8),snatcher=('body',-10))
# The first half of the fall of those that walk upright
KNEEL=dict(listener={'pelvis':[8,0,0],'abdomen':[20,0,0],'chest':[24,0,0],'thigh_l':[-22,0,-5],'thigh_r':[-14,0,5],'shin_l':[112,0,0],'shin_r':[104,0,0],'foot_l':[50,0,0],'foot_r':[50,0,0],'arm_l':[-36,0,-10],'arm_r':[-32,0,10],'fore_l':[-18,0,4],'fore_r':[-14,0,-4]},
 tenant={'pelvis':[8,0,0],'abdomen':[20,0,0],'chest':[24,0,0],'thigh_l':[-22,0,-5],'thigh_r':[-14,0,5],'shin_l':[112,0,0],'shin_r':[104,0,0],'foot_l':[50,0,0],'foot_r':[50,0,0],'arm_l':[-36,0,-10],'arm_r':[-32,0,10],'fore_l':[-18,0,4],'fore_r':[-14,0,-4]},
 knocker={'pelvis':[6,0,0],'chest':[20,0,0],'thigh_l':[-20,-8,-5],'thigh_r':[-14,8,5],'shin_l':[106,0,0],'shin_r':[100,0,0],'foot_l':[46,0,0],'foot_r':[46,0,0],'arm_l':[-24,0,-12],'arm_r':[-26,0,14],'fore_l':[-18,0,4],'fore_r':[-22,0,-6]},
 mauler={'pelvis':[8,0,0],'abdomen':[20,0,0],'chest':[22,0,0],'thigh_l':[-34,0,-9],'thigh_r':[-26,0,9],'shin_l':[118,0,3],'shin_r':[110,0,-3],'hock_l':[-8,0,2],'hock_r':[-8,0,-2],'paw_l':[46,0,2],'paw_r':[46,0,-2],'arm_l':[-34,0,-24],'arm_r':[-30,0,24],'fore_l':[-14,0,10],'fore_r':[-12,0,-10]})
# Ticks: on its knees at KNEES, lies down during LIE. Written into LyingPoses.java together with the lift every STEP ticks
KNEES,LIE,STEP=24,(16,52),4
LEVEL_LIE=(2,46) # Those on many legs have no knees to sink to
TRUNK={'pelvis','abdomen','abdomen2','chest','body','neck','neck1','neck2','head','inner'}
def solve(name):
    g=Rig(name); pose=g.rest.copy(); start=START[name]; hn,h0=HEIGHT[name]; hi=g.name[hn]
    legs=[i for i,p in enumerate(g.parts) if p.name.startswith('leg_')] # The Snatcher's hips hang on the root, not on the body
    for k,v in start.items(): pose[g.name[k],3:]=v
    off=pose[legs,1]-pose[hi,1]; pose[hi,1]=h0; pose[legs,1]=h0+off
    var=[(g.name[k],a) for k in start for a in (3,4,5)]; trunk=[i for i,p in enumerate(g.parts) if p.name in TRUNK]
    lead=[g.name[k] for k in start if g.name[k] not in trunk and not k.startswith(('jaw','hair','tongue','door','inner','beard','wing','tip','ear','fold','lobe'))]
    # Every limb as a row of points along its bone
    bones=[]
    for i in lead:
        if not len(g.lo[i]): continue
        b=max(range(len(g.lo[i])),key=lambda j:g.size[i][j].max()); c=g.lo[i][b]+g.size[i][b]/2; a=int(g.size[i][b].argmax()); e=np.zeros(3); e[a]=g.size[i][b][a]/2; r=np.sort(g.size[i][b])[0]/2
        bones.append((i,np.array([c+e*t for t in np.linspace(-1,1,7)]),r))
    boxes=[(i,g.lo[i][j],g.lo[i][j]+g.size[i][j]) for i in trunk for j in range(len(g.lo[i])) if np.sort(g.size[i][j])[1]>4]
    weight=np.array([max(1,z.prod(1).sum())**.5 if len(z) else 0 for z in g.size]); weight/=weight.sum()
    def unpack(x):
        q=pose.copy(); q[hi,1]=x[0]; q[legs,1]=x[0]+off
        for (i,a),v in zip(var,x[1:]): q[i,a]=v
        return q
    x0=np.array([h0]+[pose[i,a] for i,a in var])
    def inside(f,worst=False):
        s=0; w=0
        for i,p,r in bones:
            m,o=f[i]; q=o+p@m.T
            for j,lo,hi_ in boxes:
                if g.parent[i]==j: q2=q[3:] # The joint itself is always inside
                else: q2=q
                n,c=f[j]; l=(q2-c)@n; d=np.minimum(l-lo+r*.6,hi_-l+r*.6).min(1); d=np.clip(d,0,None); s+=(d**2).sum(); w=max(w,d.max())
        for a in range(len(bones)):
            for b in range(a):
                i,p,r=bones[a]; j,q,t=bones[b]
                if g.parent[i]==j or g.parent[j]==i: continue
                d=np.linalg.norm((f[i][1]+p@f[i][0].T)[:,None]-(f[j][1]+q@f[j][0].T)[None],axis=2); d=np.clip(r+t-d,0,None); s+=(d**2).sum(); w=max(w,d.max())
        return w if worst else s
    def cost(x):
        q=unpack(x); f=g.frames(q); pts=g.points(f); under=np.concatenate(pts)[:,1]; low=np.clip(under,0,None)
        height=sum(w*-p[:,1].mean() for w,p in zip(weight,pts) if len(p)); d=x[1:]-x0[1:]
        return 3*(low**2).sum()+40*low.max()+1.2*inside(f)+9*height+.006*(d**2).sum()
    x=x0
    for _ in range(3): x=minimize(cost,x,method='L-BFGS-B',options=dict(maxiter=45,maxfun=45*(len(x0)+1))).x
    q=unpack(x); f=g.frames(q); pts=g.points(f); down=np.concatenate(pts)[:,1].max(); q[hi,1]-=down; q[legs,1]-=down; f=g.frames(q); top=-min(p[:,1].min() for p in pts if len(p))+down
    kneel=None
    if name in KNEEL:
        kneel=g.rest.copy()
        for k,v in KNEEL[name].items(): kneel[g.name[k],3:]=v
        low={i for i,p in enumerate(g.parts) if p.name.startswith(('thigh','shin','hock','foot','paw')) and 'tuft' not in p.name}
        kneel[hi,1]-=max(p[:,1].max() for i,p in enumerate(g.points(g.frames(kneel))) if i in low)
    # The way down: how far the whole body has to be lifted so that nothing goes below the ground
    ease=lambda t:(lambda t:t*t*t*(t*(t*6-15)+10))(min(1,max(0,t))); lift=[]; lie=LIE if kneel is not None else LEVEL_LIE
    for t in range(0,LIE[1]+STEP,STEP):
        z=g.rest.copy()
        if kneel is not None: z+=(kneel-z)*ease(t/KNEES)
        z+=(q-z)*ease((t-lie[0])/(lie[1]-lie[0])); lift.append(ease(t/12)*max(0,max(p[:,1].max() for p in g.points(g.frames(z)) if len(p)))) # Starts at 0, otherwise the body would jump
    info=f'{name}: highest point {top:.1f}, pressed {down:.1f}, deepest limb in the body or another limb {inside(f,True):.1f}, lift '+' '.join(f'{v:.0f}' for v in lift)
    seen=set(); rows=[]
    for i,p in enumerate(g.parts):
        if 'tuft' in p.name or p.name in seen: continue
        seen.add(p.name); rows.append((p.name,q[i],None if kneel is None else kneel[i]))
    return name,rows,info,lift
if __name__=='__main__':
    out=sys.argv[1]; names=list(START)
    with ProcessPoolExecutor(6) as ex: done=list(ex.map(solve,names))
    L=[]
    for n,rows,info,lift in done:
        print(info); fmt=lambda v:'{'+', '.join(f'{c:.1f}F' for c in v)+'}'
        body=',\n'.join(f'            new Joint("{a}", new float[] {fmt(q)}, {"null" if k is None else "new float[] "+fmt(k)})' for a,q,k in rows)
        L.append(f'    static final Death {n.upper()} = new Death(new float[] {fmt(lift)}, new Joint[] {{\n{body}\n    }});')
    open(f'{out}/src/main/java/dev/danya/behindtheglass/client/model/LyingPoses.java','w',encoding='utf-8',newline='\n').write('''package dev.danya.behindtheglass.client.model;

import javax.annotation.Nullable;

/** GENERATED by tools/build_deaths.py from tools/spec.py. Do not edit by hand. */
final class LyingPoses {
    /** Position and rotation (degrees) of one part when it lies dead on the ground, and before that on its knees. */
    record Joint(String part, float[] lying, @Nullable float[] kneeling) {}

    /** Lift: how far the body is raised on its way down so that nothing goes below the ground, one value every LIFT_STEP ticks. */
    record Death(float[] lift, Joint[] joints) {}

''' + f'''    static final int KNEES_TICK = {KNEES};
    static final int LIE_FROM_TICK = {LIE[0]};
    static final int LIE_TICK = {LIE[1]};
    static final int LEVEL_LIE_FROM_TICK = {LEVEL_LIE[0]};
    static final int LEVEL_LIE_TICK = {LEVEL_LIE[1]};
    static final int LIFT_STEP = {STEP};

'''+'\n\n'.join(L)+'\n\n    private LyingPoses() {}\n}\n')
