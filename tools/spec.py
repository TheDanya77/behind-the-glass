"""Model definitions. Units: 1/32 block, y down, -z = front, ground = y 0 inside 'root'."""
import random
class P:
    def __init__(s,name,pivot,rot=(0,0,0),parent=None):
        s.name,s.pivot,s.rot,s.cubes,s.kids=name,pivot,rot,[],[]
        if parent: parent.kids.append(s)
    def part(s,name,pivot,rot=(0,0,0)): return P(name,pivot,rot,s)
    def box(s,x,y,z,w,h,d,mat='skin',g=0.0,**k): s.cubes.append(dict(o=(x,y,z),s=(w,h,d),mat=mat,g=g,**k)); return s

def fingers(hand,side,n,l1,l2,y,spread,mat='skin',curl=(-6,-22),w=1,tag='f',palmw=5):
    for i in range(n):
        t=i/(n-1)-.5
        ln=l1-abs(t+.1)*3
        ln=int(round(ln))
        a=hand.part(f'{tag}{i}_{side}',(t*(palmw-1),y,0),(curl[0],0,-t*spread))
        a.box(-w/2,0,-w/2,w,ln,w,mat,grime=.75)
        b=a.part(f'{tag}{i}b_{side}',(0,ln,0),(curl[1],0,0))
        b.box(-w/2,-.3,-w/2,w,l2,w,mat,g=-.08,grime=1)
        b.box(-w/2,l2-.6,-w/2,w,2,w,'nail',g=-.22)

def hair(p,pts,rng,mat='hair'):
    for x,y,z,l in pts:
        p.box(x,y,z,1,int(l),1,mat,g=rng.choice([-.22,-.15,-.1,0]))

def teeth(p,xs,y,z,h,rng,up=False,mat='teeth',jit=1):
    for x in xs:
        hh=max(1,h+rng.choice([-1,0,0,1])*jit)
        p.box(x,y-(hh if up else 0),z+rng.uniform(-.2,.2),1,hh,1,mat,g=-.13)

def tenant():
    r=random.Random(5); root=P('root',(0,24,0))
    pel=root.part('pelvis',(0,-43,2),(6,0,0))
    pel.box(-5,-5,-3,10,6,6,'skin').box(-6.5,-5.5,-2,3,5,4,'skin',g=.1).box(3.5,-5.5,-2,3,5,4,'skin',g=.1)
    for s,k in (('l',1),('r',-1)):
        th=pel.part(f'thigh_{s}',(3.8*k,0,0),(-26,0,-3*k)); th.box(-2,-1,-2,4,23,4).box(-2.5,3,-2,5,9,4,'skin',g=-.1)
        th.box(-2.5,20,-3,5,4,5,'skin',g=-.1)
        sh=th.part(f'shin_{s}',(0,22,0),(38,0,0)); sh.box(-1.5,0,-1.5,3,23,3,'skin',grime=.5).box(-1,2,.6,3,9,2,'skin',g=-.1)
        ft=sh.part(f'foot_{s}',(0,22,0),(-18,0,0)); ft.box(-2,-1,-6,4,2,8,'skin',grime=.9)
        for i in range(4): ft.box(-2+i,0,-9+abs(i-1)*.6,1,1,4,'skin',g=-.1,grime=1)
    ab=pel.part('abdomen',(0,-4,0),(12,0,0)); ab.box(-3.5,-14,-2,7,14,4,'skin',hollow=.6)
    for i in range(4): ab.box(-1,-13+i*3.4,1.4,2,2,2,'bone',g=-.1)
    ch=ab.part('chest',(0,-13,0),(16,0,0)); ch.box(-5,-19,-3,10,19,6,'gore',hollow=.5)
    for i in range(6):
        w=[15,15,14,13,12,10][i]; d=[9,9,9,8,8,7][i]
        ch.box(-w/2,-18+i*3,-d/2,w,2,d,'skin',g=-.25,rib=1)
    ch.box(-1,-18,-5.4,2,14,2,'bone')
    for i in range(5): ch.box(-1,-17+i*3.4,3.6,2,2,3,'bone',g=-.1)
    ch.box(-9,-21,-2.5,18,3,5,'skin').box(-7.5,-19,2.6,5,9,2,'skin',g=.05).box(2.5,-19,2.6,5,9,2,'skin',g=.05)
    n1=ch.part('neck1',(0,-20,-.5),(32,0,0)); n1.box(-1.5,-10,-1.5,3,11,3).box(-2.2,-9,-2,1,10,1,'skin',g=-.1).box(1.2,-9,-2,1,10,1,'skin',g=-.1).box(-.5,-8,1.1,1,6,1,'bone',g=.1)
    n2=n1.part('neck2',(0,-9.5,0),(14,0,0)); n2.box(-1.5,-9,-1.5,3,10,3,'skin',g=-.1).box(-.5,-8,1,1,6,1,'bone',g=.1)
    hd=n2.part('head',(0,-8.5,0),(-80,12,0))
    hd.box(-5,-15,-6,10,9,11,'skin',face='tenant_top').box(-5,-6,-6,10,3,10,'skin',face='tenant_mid',g=-.05)
    hd.box(-5.5,-12.5,-6.8,11,2,3,'skin',g=-.1)                       # brow
    hd.box(-5.4,-7.2,-6.6,2,3,5,'skin',g=-.1).box(3.4,-7.2,-6.6,2,3,5,'skin',g=-.1) # cheekbones
    for x in (-4.2,1.2):
        hd.box(x-.4,-11,-6.3,4,4,1,'void',g=-.05)
        hd.box(x+(1.5 if x<0 else .7),-9.3,-6.5,1,1,1,'glint',g=-.14)
    hd.box(-.5,-9,-6.4,1,2,1,'skin',g=0)
    teeth(hd,[-4+i for i in range(8)],-3.2,-5.8,3,r)
    hd.box(-4,-3.4,-5,8,2,7,'throat',g=-.1)
    jw=hd.part('jaw',(0,-3,2),(24,0,0)); jw.box(-4.5,3,-8.4,9,2,9,'skin',grime=.25,face='chin').box(-4.5,-1,-5,1,4,5,'gore').box(3.5,-1,-5,1,4,5,'gore').box(-3.5,2,-7,7,1,7,'throat')
    teeth(jw,[-4+i for i in range(8)],3.2,-8.2,2,r,up=True)
    hl=hd.part('hair_l',(5,-13,-1),(0,0,-3)); hair(hl,[(-.3,-1,z,r.randint(15,27)) for z in (-4.2,-3,-1.6,-.4,1,2.3,3.6)],r)
    hr=hd.part('hair_r',(-5,-13,-1),(0,0,3)); hair(hr,[(-.7,-1,z,r.randint(12,24)) for z in (-4.0,-2.2,-1,.4,1.8,3.2)],r)
    hb=hd.part('hair_b',(0,-14,4.6),(6,0,0)); hair(hb,[(x,-1,r.uniform(-.2,.6),r.randint(16,30)) for x in (-5,-3.8,-2.6,-1.4,-.2,1,2.2,3.4,4.2)],r)
    hb.box(-5.4,-1.6,-10.8,11,1,11,'hair',g=.05)
    for s,k in (('l',1),('r',-1)):
        ua=ch.part(f'arm_{s}',(9*k,-19,0),(-24,0,-7*k)); ua.box(-1.5,-1,-1.5,3,25,3).box(-2,-1.6,-2,4,4,4,'skin',g=.1).box(-1.5,20,-2,3,5,4,'skin',g=.2)
        fa=ua.part(f'fore_{s}',(0,24,0),(-22,0,4*k)); fa.box(-1,0,-1.5,2,26,3,'skin',g=.2,grime=.5).box(-1.5,2,-1.5,3,9,3,'skin',g=.1)
        h=fa.part(f'hand_{s}',(0,25.5,0),(8,90*k if 0 else 0,0)); h.box(-2.5,0,-1,5,6,2,'skin',grime=.8)
        fingers(h,s,4,9,8,5.6,26)
        t=h.part(f'thumb_{s}',(-2.4*k,1.5,-.5),(-20,0,38*k)); t.box(-.5,0,-.5,1,7,1,'skin',grime=.9).box(-.5,6.4,-.5,1,2,1,'nail',g=-.2)
    return root

def bent():
    r=random.Random(11); root=P('root',(0,24,0))
    b=root.part('body',(0,-21,0))
    ch=b.part('chest',(0,0,0),(10,0,0)); ch.box(-5,-4,-18,10,8,19,'gore',hollow=.4)
    for i in range(6):
        w=[11,13,14,14,13,11][i]; h=[9,10,11,11,10,8][i]
        ch.box(-w/2,-h/2-.6,-17.5+i*3,w,h,2,'skin',g=-.25,rib=1)
    ch.box(-1,-6.6,-17,2,2,14,'bone')
    for i in range(5): ch.box(-1,4,-16+i*3.6,2,3,2,'bone',g=-.1)
    ch.box(-8,-3,-18.5,16,5,4,'skin')
    ab=b.part('abdomen',(0,0,1),(-16,0,0)); ab.box(-3.5,-2,-1,7,5,14,'skin',hollow=.7)
    for i in range(3): ab.box(-1,2.6,1+i*4,2,2,2,'bone',g=-.1)
    pl=ab.part('pelvis',(0,0,12),(-8,0,0)); pl.box(-5,-3,0,10,6,7,'skin').box(-6.5,-4,1,3,6,4,'skin').box(3.5,-4,1,3,6,4,'skin')
    n1=ch.part('neck1',(0,0,-17.5),(-2,0,0)); n1.box(-2,-2,-10,4,4,11,'skin').box(-.5,1.6,-9,1,1,8,'bone',g=.1)
    n2=n1.part('neck2',(0,0,-9.5),(30,0,0)); n2.box(-1.5,-1.5,-9,3,3,10,'skin',g=.1).box(-2.3,-1,-8,1,1,8,'skin').box(1.3,-1,-8,1,1,8,'skin')
    hd=n2.part('head',(0,0,-8.5),(-26,0,9))
    hd.box(-5,-3,-9,10,8,10,'skin',face='bent').box(-4.5,4.4,-8.5,9,2,9,'skin')
    hd.box(-5.4,2.6,-9.7,11,2,3,'skin',g=-.15)
    for x in (-4.3,1.3):
        hd.box(x-.5,-1.1,-9.3,4,4,1,'void',g=-.05); hd.box(x+(1.6 if x<0 else .4),.6,-9.45,1,1,1,'ember',g=-.12)
    hd.box(-4.5,-3.6,-8.6,9,1,8,'throat')
    teeth(hd,[-4.5+i for i in range(9)],-3,-9,3,r,up=True)
    jw=hd.part('jaw',(0,-3,0),(-24,0,0)); jw.box(-5,-5,-9.4,10,2,10,'skin',face='chin',grime=.3).box(-4,-3.2,-8.4,8,1,8,'throat').box(-5,-3.4,-5,1,4,5,'gore').box(4,-3.4,-5,1,4,5,'gore')
    teeth(jw,[-4.5+i for i in range(9)],-3.3,-9.2,3,r)
    tg=jw.part('tongue',(0,-3,-6),(10,0,0)); tg.box(-1,-.6,-9,2,1,10,'throat',g=.1)
    t2=tg.part('tongue2',(0,0,-8.6),(24,0,0)); t2.box(-1,-.6,-7,2,1,7,'throat',g=-.05)
    hh=hd.part('hair',(0,5.4,-4),(0,0,0)); hair(hh,[(x,0,z,r.randint(5,13)) for x in (-4.6,-3.2,-1.6,0,1.6,3.4) for z in (-3.6,-.8,2.2)],r)
    for nm,par,piv,z1,z2,yaw,fz in (('fl',ch,(6.5,-1,-16),-122,112,26,1),('fr',ch,(-6.5,-1,-16),122,-112,-26,1),('bl',pl,(5.5,-1,3),-126,118,-30,-1),('br',pl,(-5.5,-1,3),126,-118,30,-1)):
        k=1 if nm[1]=='l' else -1
        u=par.part(f'up_{nm}',piv,(0,yaw,z1)); u.box(-2,-1,-2,4,18,4,'skin',g=-.1).box(-2.5,14,-2.5,5,5,5,'skin',g=-.2)
        f=u.part(f'lo_{nm}',(0,17,0),(0,0,z2)); f.box(-1.5,-1,-1.5,3,29,3,'skin',grime=.6).box(-2,3,-1.5,4,9,3,'skin',g=-.1)
        h=f.part(f'hand_{nm}',(0,28,0),(0,0,10*k)); h.box(-2.5,-1,-3,5,2,6,'skin',grime=.9)
        for i in range(4):
            t=i/3-.5; g=h.part(f'fg{i}_{nm}',(t*4,0,-2.6*fz if fz>0 else -2.6),(14,-t*46,0)); g.box(-.5,-.6,-8,1,1,8,'skin',grime=1).box(-.5,-.5,-9.6,1,1,2,'nail',g=-.15)
    return root

def knocker():
    r=random.Random(23); root=P('root',(0,24,0))
    pl=root.part('pelvis',(0,-31,2),(0,0,0)); pl.box(-9,-5,-5,18,9,10,'skin')
    for s,k in (('l',1),('r',-1)):
        th=pl.part(f'thigh_{s}',(5.5*k,2,0),(-16,8*-k,-4*k)); th.box(-4,-1,-4,8,16,8,'skin')
        sh=th.part(f'shin_{s}',(0,14,0),(24,0,3*k)); sh.box(-3,0,-3,6,16,6,'skin',grime=.5).box(-3.5,-2,-4.5,7,5,5,'skin')
        ft=sh.part(f'foot_{s}',(0,14.6,0),(-8,0,0)); ft.box(-4,-1,-8,8,3,12,'skin',grime=.9)
        for i in range(4): ft.box(-4+i*2.1,0,-10+i*.4*k,2,2,3,'skin',g=-.1,grime=1)
    ch=pl.part('chest',(0,-4,0),(16,0,0))
    ch.box(-9,-6,-6,18,7,12,'skin',hollow=.3)
    ch.box(-12,-32,3,24,27,6,'skin',face='back').box(-13,-31,-6,3,26,11,'skin').box(10,-31,-6,3,26,11,'skin')
    ch.box(-15,-37,-7,30,7,16,'skin').box(-10,-31,2,20,26,1,'throat',g=-.05).box(-10,-7,-5,20,1,8,'throat').box(-10,-31,-5,20,1,8,'throat')
    for i in range(6): ch.box(-1.5,-35+i*5,8.4,3,3,3,'bone',g=-.1)
    for i in range(5): # inner teeth rings
        ch.box(-10,-28+i*5,-3,3,1,1,'teeth').box(7,-28+i*5,-3,3,1,1,'teeth').box(-10,-26+i*5,0,2,1,1,'teeth').box(8,-26+i*5,0,2,1,1,'teeth')
    for s,k in (('l',1),('r',-1)):
        d=ch.part(f'door_{s}',(12*k,-31,-6),(0,-7*k,0))
        x0=-12 if k>0 else 0
        d.box(x0,0,-.4,12,25,1,'gore',hollow=.2)
        for i in range(6):
            w=[11,12,12,12,11,9][i]; d.box((-w if k>0 else 0),1+i*4,-1.8,w,2,2,'skin',g=.1,rib=1)
            d.box((-w-1.5 if k>0 else w-1),1.4+i*4,-1.7,3,1,1,'teeth')
    inn=ch.part('inner',(0,-15,1),(0,0,0)); inn.box(-1.5,-2,0,3,14,3,'gore')
    ih=inn.part('inner_head',(0,-2,-.5),(-12,0,-8)); ih.box(-4,-9,-4,8,8,7,'pale',face='inner').box(-3,-1.8,-3.7,6,1,5,'throat',g=.05)
    for x in (-3.4,.4): ih.box(x-.2,-7,-4.35,3,4,1,'void',g=.15); ih.box(x+(1.3 if x<0 else .4),-5.1,-4.6,1,1,1,'glint',g=-.2)
    teeth(ih,[-3+i for i in range(6)],-1.4,-4.2,1,r,jit=0)
    ij=ih.part('inner_jaw',(0,-1,1),(18,0,0)); ij.box(-3.5,.6,-5,7,2,6,'pale',face='chin'); teeth(ij,[-3+i for i in range(6)],.8,-4.9,1,r,up=True,jit=0)
    for s,k in (('l',1),('r',-1)):
        a=inn.part(f'inner_arm_{s}',(3*k,4,0),(-70,-16*k,-24*k)); a.box(-.5,0,-.5,1,9,1,'pale').box(-1,8.6,-.5,2,2,1,'pale')
        for i in range(3): a.box(-1.2+i*.9,10.4,-.5,1,3,1,'pale',g=-.25)
    n=ch.part('neck',(0,-36,-3),(46,0,0)); n.box(-3.5,-8,-3,7,9,6,'skin')
    hd=n.part('head',(0,-7,0),(4,0,13)); hd.box(-5,-11,-5,10,11,10,'skin',face='sewn').box(-5.5,-9.5,-5.6,11,2,3,'skin',g=-.2).box(-4,-1,-4.5,8,3,8,'skin',face='chin')
    ar=ch.part('arm_r',(-15,-33,1),(-14,0,12)); ar.box(-7,-3,-4.5,8,20,9,'skin').box(-7.5,-4,-5,9,7,10,'skin',g=.1)
    fr=ar.part('fore_r',(-3,16,0),(-30,0,-8)); fr.box(-4.5,0,-4.5,9,19,9,'skin',grime=.45).box(-5,-3,-3.5,10,6,9,'skin',g=-.1)
    hr=fr.part('fist',(0,18,0),(-8,0,0)); hr.box(-6,0,-6,12,11,11,'skin',grime=.7,g=.05)
    for i in range(4): hr.box(-6+i*3,8.6,-7,3,4,5,'raw',g=-.1).box(-6+i*3,3,-7.6,3,6,3,'skin',g=-.12,grime=.8)
    hr.box(4.6,1,-5,3,7,4,'skin',grime=.8)
    al=ch.part('arm_l',(15,-33,1),(-6,0,-10)); al.box(-1,-2,-2,4,27,4,'skin').box(-1.5,-3,-3,6,6,6,'skin')
    fl=al.part('fore_l',(1,24,0),(-26,0,6)); fl.box(-1.5,0,-1.5,3,24,3,'skin',grime=.5).box(-2,-1.5,-2,4,4,4,'skin')
    hl=fl.part('hand_l',(0,23.5,0),(4,0,0)); hl.box(-3,0,-1,6,6,2,'skin',grime=.8); fingers(hl,'l',4,8,7,5.6,30,tag='kf',palmw=6)
    return root

def ripper():
    r=random.Random(37); root=P('root',(0,24,0))
    b=root.part('body',(0,-15,0))
    ch=b.part('chest',(0,0,0),(4,0,0)); ch.box(-6,-4,-15,12,8,16,'gore',hollow=.4)
    for i in range(5):
        w=[14,17,18,17,14][i]; h=[9,10,11,10,9][i]
        ch.box(-w/2,-h/2-.5,-14.5+i*3,w,h,2,'skin',g=-.2,rib=1)
    ch.box(-9,-5,-16,18,6,5,'skin')
    for i in range(5): ch.box(-1,-9+abs(i-1)*.6,-15+i*3.4,2,4,2,'bone',g=-.1)
    ab=b.part('abdomen',(0,0,1),(-10,0,0)); ab.box(-4,-3,-1,8,6,12,'skin',hollow=.6)
    for i in range(3): ab.box(-1,-5+i*.4,1+i*3.6,2,3,2,'bone',g=-.1)
    pl=ab.part('pelvis',(0,0,10),(-8,0,0)); pl.box(-5,-3,0,10,6,7,'skin').box(-1,-4,1,2,2,5,'bone')
    nk=ch.part('neck',(0,-1,-15),(10,0,0)); nk.box(-3,-3,-8,6,6,9,'skin').box(-1,-4,-7,2,2,6,'bone',g=-.1)
    hd=nk.part('head',(0,0,-7),(-8,0,6))
    # The skull is a wedge: no nose, no upper jaw, and the rest of the face opens sideways.
    hd.box(-5,-5,-9,10,5,10,'skin').box(-4,-6,-6,8,1,7,'skin').box(-3,-.5,-6,6,3,7,'throat')
    hd.box(-5.4,-3.6,-9.8,11,2,3,'skin',g=-.15)
    for x,y in ((-4.4,-2.4),(3.4,-2.4),(-2.9,-1.4),(1.9,-1.4),(-3.9,-.9),(2.9,-.9)):
        hd.box(x-.5,y-.5,-9.3,2,2,1,'void',g=-.05); hd.box(x,y,-9.6,1,1,1,'ember',g=-.12)
    for s,k in (('l',1),('r',-1)):
        j=hd.part(f'jaw_{s}',(3.5*k,1,-1),(0,-13*k,0)); x0=-3.5 if k>0 else -.5
        j.box(x0,-1.5,-10,4,6,11,'skin',grime=.4,face='chin').box(x0+(-.4 if k>0 else 3.4),-1,-9.5,1,5,9,'gore')
        for i in range(5):
            j.box(-4.6 if k>0 else 2.6,-1.2+(i%2)*2.4,-9.8+i*1.7,2,1,1,'teeth',g=-.05)
        j.box(-3 if k>0 else 2,.4,-13.5,1,2,4,'bone',g=.1)
    tg=hd.part('tongue',(0,1.6,-3),(6,0,0)); tg.box(-1,-.5,-9,2,1,9,'throat',g=.05)
    # Front pair: digging arms with bone blades. Two more pairs carry the body.
    for nm,par,piv,z1,z2,yaw,lu,ll in (('fl',ch,(7,-2,-13),-118,100,38,15,20),('fr',ch,(-7,-2,-13),118,-100,-38,15,20),
            ('ml',ch,(7,-1,-3),-118,102,0,14,21),('mr',ch,(-7,-1,-3),118,-102,0,14,21),('bl',pl,(4.5,-1,4),-116,98,-14,15,21),('br',pl,(-4.5,-1,4),116,-98,14,15,21)):
        k=1 if nm[1]=='l' else -1; front=nm[0]=='f'
        u=par.part(f'up_{nm}',piv,(0,yaw,z1)); u.box(-2,-1,-2,4,lu+1,4,'skin',g=.2 if front else -.1).box(-2.5,lu-3,-2.5,5,5,5,'skin',g=0 if front else -.3)
        f=u.part(f'lo_{nm}',(0,lu,0),(0,0,z2)); f.box(-1.5,-1,-1.5,3,ll,3,'raw' if front else 'skin',g=.25 if front else 0,grime=.6)
        h=f.part(f'hand_{nm}',(0,ll-1.5,0),(0,0,16*k)); h.box(-2.5,-1,-3,5,3,6,'skin',grime=.9)
        n=3 if front else 4
        for i in range(n):
            t=i/(n-1)-.5; g=h.part(f'cl{i}_{nm}',(t*4,.4,-2.4),(10,-t*50,0))
            if front: g.box(-1,-1,-7,2,2,7,'bone',g=-.1).box(-.5,-.4,-12,1,2,6,'nail',g=.05)
            else: g.box(-.5,-.6,-6,1,1,6,'skin',grime=1).box(-.5,-.5,-8,1,1,3,'nail',g=-.1)
    return root

def tufts(p,pts,mat='fur',**k):
    """Spikes of fur: (x, y, z, length, xrot, zrot). They point down before the rotation."""
    for i,(x,y,z,l,a,b) in enumerate(pts):
        t=p.part(f'{p.name}_tuft{i}',(x,y,z),(a,0,b)); t.box(-1.5,-1,-1,3,int(l*.6)+1,2,mat,**k).box(-.5,int(l*.6)-1,-.5,1,int(l*.5)+1,1,mat,**k)

def mauler():
    r=random.Random(53); root=P('root',(0,24,0))
    pel=root.part('pelvis',(0,-49,3)); pel.box(-9,-6,-6,18,11,11,'fur').box(-7,3,-5,14,4,9,'fur')
    for s,k in (('l',1),('r',-1)):
        th=pel.part(f'thigh_{s}',(6.5*k,2,0),(-28,0,-7*k)); th.box(-5,-3,-6,10,17,12,'fur').box(-4,13,-5,8,9,9,'fur',light=1.)
        tufts(th,[(4*k,9,2,8,24,-26*k),(3*k,15,3,7,30,-18*k)])
        sh=th.part(f'shin_{s}',(0,20,0),(50,0,3*k)); sh.box(-3.5,-2,-4,7,12,8,'fur',light=1.).box(-3,9,-3,6,10,6,'fur')
        tufts(sh,[(0,1,3,9,38,0),(2*k,6,3,7,30,-14*k)])
        hk=sh.part(f'hock_{s}',(0,17,0),(-30,0,2*k)); hk.box(-2.5,-1,-2.5,5,12,5,'fur')
        pw=hk.part(f'paw_{s}',(0,10,0),(8,0,2*k)); pw.box(-4.5,-1,-7,9,5,11,'fur')
        for i in range(4):
            t=(i-1.5)*2.4; pw.box(t-1,1,-10+abs(i-1.5)*.7,2,3,4,'fur',g=-.05).box(t-.5,2,-14+abs(i-1.5)*.7,1,2,5,'claw')
    ab=pel.part('abdomen',(0,-3,0),(10,0,0)); ab.box(-8,-15,-5,16,16,10,'fur',light=.5).box(-6,-13,-6,5,5,2,'fur').box(1,-13,-6,5,5,2,'fur').box(-6,-7,-6,5,5,2,'fur').box(1,-7,-6,5,5,2,'fur')
    ch=ab.part('chest',(0,-13,0),(18,0,0)); ch.box(-14,-22,-8,28,18,16,'fur').box(-11,-6,-7,22,7,13,'fur',light=.5)
    ch.box(-12.5,-19,-10,12,11,3,'fur',light=1.).box(.5,-19,-10,12,11,3,'fur',light=1.).box(-13,-26,-4,26,7,13,'fur')
    for s,k in ((1,1),(2,-1)): ch.box(12 if k>0 else -22,-26,-6,10,12,12,'fur',light=1.)
    tufts(ch,[(x,-24+abs(x)*.25,7,r.randint(9,13),r.randint(48,70),-x*2.2) for x in (-15,-10,-5,0,5,10,15)]+[(x,-15,7,r.randint(8,11),r.randint(38,55),-x*1.6) for x in (-10,-3.5,3.5,10)]+[(19*k,-20,0,9,10,-52*k) for k in (1,-1)])
    nk=ch.part('neck',(0,-22,-5),(24,0,0)); nk.box(-7,-8,-6,14,11,13,'fur')
    tufts(nk,[(x,-6,6,r.randint(9,12),r.randint(50,75),-x*4) for x in (-6,-2,2,6)]+[(8*k,-4,0,9,14,-34*k) for k in (1,-1)])
    hd=nk.part('head',(0,-7,-3),(-40,0,0)); hd.box(-6.5,-9,-9,13,11,13,'fur',light=.6).box(-7,-7.5,-10,14,3,4,'fur',light=1.)
    hd.box(-3.5,-3.5,-18,7,5,10,'fur',light=1.).box(-4,-4.5,-12,8,3,4,'fur').box(-2,-4,-18.6,4,2,2,'void')
    hd.box(-3,1,-17,6,1,12,'throat')
    for x in (-5.4,1.4):
        hd.box(x-.5,-5.4,-9.6,5,3,1,'void'); hd.box(x+.5,-5,-10,3,2,1,'redeye',g=.05)
    for x in (-3.4,2.4): hd.box(x,1,-17.4,1,4,1,'teeth',g=.1)
    teeth(hd,[-2.4,-1.2,.2,1.4],1,-17.6,2,r); teeth(hd,[],0,0,1,r)
    for k in (1,-1):
        for i in range(4): hd.box(2.6 if k>0 else -3.6,1,-15.4+i*2,1,1+(i%2),1,'teeth',g=-.05)
    jw=hd.part('jaw',(0,1.5,-3),(14,0,0)); jw.box(-3,1,-13,6,2,13,'fur',light=.6).box(-2.5,.4,-12.5,5,1,11,'throat').box(-5,-2,-4,10,5,5,'fur')
    for x in (-2.8,1.8): jw.box(x,-2,-13,1,3,1,'teeth',g=.05)
    teeth(jw,[-1.6,-.5,.6],1,-13,2,r,up=True)
    for k in (1,-1):
        for i in range(3): jw.box(2 if k>0 else -3,-.4,-11+i*2.4,1,2,1,'teeth',g=-.1)
    tufts(hd,[(6.4*k,-2,0,8,16,-24*k) for k in (1,-1)]+[(x,-8.5,2,7,95,-x*6) for x in (-4,0,4)])
    for s,k in (('l',1),('r',-1)):
        e=hd.part(f'ear_{s}',(5.4*k,-7,0),(-14,0,34*k)); e.box(-2.5,-7,-1,5,8,2,'fur').box(-1.5,-11,-1,3,5,2,'fur',g=-.1).box(-.5,-15,-.5,1,5,1,'fur').box(-1.5,-6,-1.4,3,6,1,'fur',red=.8)
        ua=ch.part(f'arm_{s}',(19*k,-19,0),(-22,0,-21*k)); ua.box(-5,-3,-5,10,16,10,'fur',light=1.).box(-4,12,-4,8,11,8,'fur')
        tufts(ua,[(4*k,6,2,9,22,-30*k),(3*k,14,3,8,26,-26*k)])
        fa=ua.part(f'fore_{s}',(0,21,0),(-28,0,14*k)); fa.box(-5,-1,-5,10,13,10,'fur',light=1.).box(-4,11,-4,8,12,8,'fur',light=1.).box(-4.6 if k>0 else 3.6,6,-3,1,14,6,'fur',red=.9)
        tufts(fa,[(5*k,1,2,11,20,-44*k),(5*k,7,2,10,20,-38*k),(4*k,13,2,9,18,-32*k),(0,2,5,10,44,0)])
        h=fa.part(f'hand_{s}',(0,22,0),(6,0,4*k)); h.box(-4.5,-1,-3.5,9,8,7,'fur',light=1.)
        for i in range(4):
            t=i/3-.5; a=h.part(f'fg{i}_{s}',(t*7,6,-1),(-16,0,-t*30)); a.box(-1.5,-1,-1.5,3,8,3,'fur',light=1.)
            b=a.part(f'cw{i}_{s}',(0,6.5,0),(26,0,0)); b.box(-1,-.5,-1,2,6,2,'claw')
            d=b.part(f'ct{i}_{s}',(0,5,0),(30,0,0)); d.box(-.5,-.4,-.5,1,6,1,'claw',g=.1)
        t=h.part(f'th_{s}',(-4*k,1,-2),(-26,0,42*k)); t.box(-1.5,-1,-1.5,3,6,3,'fur'); u=t.part(f'tc_{s}',(0,4.5,0),(18,0,-26*k)); u.box(-1,-.5,-1,2,5,2,'claw').box(-.5,4,-.5,1,3,1,'claw')
    return root
def gallows():
    """4 units per block, because it is 50 blocks tall. Legs and the grabbing tentacle (g0..) are placed by GallowsModel."""
    from math import sin,cos,radians as rad
    r=random.Random(77); root=P('root',(0,24,0))
    hd=root.part('head',(0,-132,0))
    hd.box(-17,-16,-15,34,30,32,'skin').box(-13,-21,-11,26,8,25,'skin').box(-20,-10,-9,40,20,22,'skin').box(-13,12,-11,26,7,23,'skin').box(-13,-11,14,26,22,7,'skin')
    for i in range(16):
        a=r.uniform(0,360); h=r.uniform(-13,11); w=r.randint(6,11); hd.box(sin(rad(a))*17-w/2,h-w/2,abs(cos(rad(a)))*15+1-w/2,w,w,w,'skin',g=-.2)
    hd.box(-10,-8,-17,20,18,3,'throat').box(-6,-5,-17.6,12,12,1,'void')
    for k in range(12): a=k*30; hd.box(sin(rad(a))*7.6-1,1-cos(rad(a))*7.6-1,-19,2,2,3,'teeth',g=-.2)
    for x,y,s in ((-13,-9,3),(-9,-13,2),(-4,-14,3),(2,-13,2),(6,-14,3),(11,-10,3),(14,-5,2),(-16,-4,2),(-12,-14,1),(10,-14,1)): hd.box(x-s/2,y-s/2,-16.6,s,s,3,'lamp')
    for i in range(6):
        a=i*60+30; p=hd.part(f'petal_{i}',(sin(rad(a))*10.5,1-cos(rad(a))*10.5,-16.5),(0,0,a))
        p.box(-5.5,-1,-2,11,6,3,'skin').box(-4,4.5,-1.6,8,4,2,'raw').box(-2,8,-1.2,4,3,1,'raw')
        for t in (-4,-1.5,1,3.4): p.box(t-.5,1.5,.6,1,1,4,'teeth',g=.1)
        for t in (-2.4,1.2): p.box(t-.5,5.5,.2,1,1,3,'teeth',g=.1)
    for i in range(22):
        ring=0 if i<7 else 1 if i<15 else 2; n=(7,8,7)[ring]; a=(i-(0,7,15)[ring])*360/n+ring*23; rad0=(6,13,16)[ring]; tilt=(14,38,68)[ring]
        if ring==2 and cos(rad(a))>.75: a+=60
        par=hd.part(f't{i}_0',(sin(rad(a+180))*rad0,(-18,-14,-5)[ring],cos(rad(a+180))*rad0*.8),(tilt,a,0))
        for j in range(5):
            w=(5,4,3,2,1)[j]; l=(10,10,10,9,9)[j]+(ring==0)*r.randint(0,2)
            if j: par=par.part(f't{i}_{j}',(0,-pl+.6,0),(r.uniform(-14,10),0,r.uniform(-12,12)))
            par.box(-w/2,-l,-w/2,w,l,w,'skin',grime=.0); pl=l
    for i in range(8):
        a=i*45+22; par=hd.part(f's{i}_0',(sin(rad(a))*10,16,cos(rad(a))*9),(0,0,0))
        for j in range(3):
            w=(3,2,1)[j]
            if j: par=par.part(f's{i}_{j}',(0,8.5,0),(r.uniform(-8,8),0,r.uniform(-8,8)))
            par.box(-w/2,0,-w/2,w,9,w,'raw' if i%3==0 else 'skin')
    for i,a in enumerate((38,90,142,-142,-90,-38)):
        th=root.part(f'thigh_{i}',(-sin(rad(a))*12,-124,-cos(rad(a))*12),(100,0,0))
        th.box(-5.5,-5,-5.5,11,14,11,'skin').box(-4.5,8,-4.5,9,36,9,'skin').box(-3.5,43,-3.5,7,30,7,'skin').box(-4.5,70,-4.5,9,9,9,'skin',g=.2)
        for k in range(5): th.box(-1,12+k*12,-6.5+k*.3,2,5,3,'bone',g=-.2)
        sh=th.part(f'shin_{i}',(0,76,0),(-60,0,0)); sh.box(-3,0,-3,6,40,6,'skin').box(-2.5,39,-2.5,5,42,5,'skin').box(-3.5,14,-3.5,7,9,7,'skin',g=-.2).box(-3,50,-3,6,6,6,'skin',g=.1)
        ft=sh.part(f'foot_{i}',(0,84,0)); ft.box(-3.5,-4,-3.5,7,7,7,'skin').box(-2.5,3,-2.5,5,5,5,'bone').box(-1.5,8,-1.5,3,5,3,'bone')
        for k in range(3): c=ft.part(f'toe_{i}_{k}',(0,1,0),(0,k*120,0)); c.box(-1.5,-1,2,3,3,6,'skin').box(-1,1,6.5,2,11,2,'bone')
    for i in range(22):
        w=6 if i<4 else 5 if i<9 else 4 if i<13 else 3 if i<17 else 2; g=root.part(f'g{i}',(0,-110+i*3,-14-i)); g.box(-w/2,-.4,-w/2,w,9,w,'raw' if i%4==3 else 'skin')
        if i<16: g.box(-.5,2,-w/2-1,1,2,2,'teeth').box(-.5,6,-w/2-1,1,2,2,'teeth')
    return root
def snatcher():
    """A crane fly the size of a man. Legs: leg_i turns outwards, up_i and lo_i bend in its plane. Wings point up and lie on the back when folded."""
    r=random.Random(87); root=P('root',(0,24,0))
    b=root.part('body',(0,-57,0),(14,0,0))
    b.box(-7,-8,-9,14,14,18,'fur').box(-8,-6,-5,16,10,11,'fur',light=1.).box(-5,-11,-6,10,5,13,'fur').box(-5,5,-6,10,3,11,'fur')
    tufts(b,[(x,-9+abs(x)*.5,z,r.randint(6,11),r.randint(8,40),-x*6) for x in (-5,-2.5,0,2.5,5) for z in (-5,-1,3,7)])
    tufts(b,[(7*k,y,z,r.randint(5,8),r.randint(15,35),-50*k) for k in (1,-1) for y in (-4,1) for z in (-3,4)])
    ab=b.part('abdomen',(0,-1,8),(-34,0,0)); ab.box(-6,-5,0,12,11,12,'fur').box(-5,-4,11,10,9,10,'fur',light=.6)
    a2=ab.part('abdomen2',(0,0,20),(-18,0,0)); a2.box(-4,-3,0,8,7,11,'fur',light=.5).box(-2.5,-2,10,5,5,7,'raw').box(-.5,0,16,1,1,6,'bone')
    tufts(ab,[(x,-4,z,r.randint(5,8),r.randint(40,65),-x*7) for x in (-4,0,4) for z in (3,10,17)])
    nk=b.part('neck',(0,1,-8),(20,0,0)); nk.box(-4,-4,-6,8,8,8,'fur')
    hd=nk.part('head',(0,1,-5),(-30,0,0))
    hd.box(-6,-7,-8,12,9,10,'fur',light=1.).box(-4.5,-2,-9.5,9,8,8,'skin').box(-3.5,5,-9,7,6,6,'skin').box(-3,10,-8.4,6,2,5,'throat')
    hd.box(-5,-4.5,-9,10,2,3,'skin',g=.1).box(-1,-1,-10,2,7,1,'skin').box(-1.9,7.2,-9.4,1,2,1,'void').box(.9,7.2,-9.4,1,2,1,'void')
    for k in (1,-1):
        x=5.2*k; hd.box(x-2.5,-3,-10.4,5,5,5,'skin',g=.15).box(x-2,-2.5,-11.2,4,4,4,'bugeye',g=.1)
    for x,y in ((-2.6,-6.6),(1.6,-6.8),(-.6,-5.4)): hd.box(x,y,-8.7,1,1,1,'bugeye',g=.2)
    teeth(hd,[-3+i for i in range(6)],10.5,-8.9,3,r)
    jw=hd.part('jaw',(0,9.5,-3),(10,0,0)); jw.box(-3,1.4,-5.6,6,2,6,'skin').box(-2.5,.8,-5.2,5,1,5,'throat'); teeth(jw,[-2.6+i for i in range(5)],1.6,-5.6,2,r,up=True)
    bd=hd.part('beard',(0,9,-4)); hair(bd,[(x,r.uniform(-4,1),z,r.randint(8,17)) for x in (-4.4,-3,3,3.8,-1,1) for z in (-1.5,1.5)],r)
    for k,s in ((1,'l'),(-1,'r')):
        an=hd.part(f'feeler_{s}',(2.5*k,-6,-6),(-50,-18*k,0)); an.box(-.5,-12,-.5,1,12,1,'limb'); a3=an.part(f'feeler2_{s}',(0,-11.6,0),(-34,0,0)); a3.box(-.5,-10,-.5,1,10,1,'limb',g=-.15)
    for i in range(6):
        k=1 if i<3 else -1; j=i%3; yaw=(38,90,140)[j]*-k
        lg=root.part(f'leg_{i}',(6.5*k,-55,(-6,0,6)[j]),(0,yaw,0)); lg.box(-2.5,-2.5,-2.5,5,5,5,'limb')
        up=lg.part(f'up_{i}',(0,0,0),(-38,0,0)); up.box(-1.5,0,-1.5,3,26,3,'limb').box(-2,2,-2,4,9,4,'limb').box(-2,23,-2,4,5,4,'limb',joint=1.)
        lo=up.part(f'lo_{i}',(0,26,0),(46,0,0)); lo.box(-1,0,-1,2,31,2,'limb').box(-1.5,1,-1.5,3,8,3,'limb',joint=.7).box(-1.5,27,-1.5,3,3,3,'limb')
        for t in range(3): c=lo.part(f'claw_{i}_{t}',(0,29.5,0),(-34,(t-1)*52,0)); c.box(-.5,0,-.5,1,6,1,'limb').box(-.5,5,-.5,1,3,1,'nail',g=-.1)
    for k,s in ((1,'l'),(-1,'r')):
        w=b.part(f'wing_{s}',(4.5*k,-8,0),(-78,0,9*k)); w.box(-1,-34,-3,2,35,2,'limb').box(-.5,-34,-1,1,34,15,'wing',g=0,at=0)
        o=w.part(f'tip_{s}',(0,-34,0),(0,0,0)); o.box(-.5,-34,-3,1,34,2,'limb').box(-.5,-34,-1,1,34,19,'wing',g=0,at=34)
    return root
def listener():
    """No eyes. Two funnels of skin instead of ears, and arms long enough to hold a hand behind each of them."""
    r=random.Random(61); root=P('root',(0,24,0))
    pel=root.part('pelvis',(0,-40,2),(8,0,0)); pel.box(-5,-4,-3,10,6,6,'skin').box(-6.5,-5,-2,3,5,4,'skin',g=.1).box(3.5,-5,-2,3,5,4,'skin',g=.1)
    for s,k in (('l',1),('r',-1)):
        th=pel.part(f'thigh_{s}',(3.8*k,0,0),(-30,0,-4*k)); th.box(-2,-1,-2,4,21,4).box(-2.5,3,-2,5,8,4,'skin',g=-.1).box(-2.5,18,-3,5,4,5,'skin',g=-.1)
        sh=th.part(f'shin_{s}',(0,20,0),(44,0,0)); sh.box(-1.5,0,-1.5,3,21,3,'skin',grime=.7).box(-1,2,.6,3,8,2,'skin',g=-.1)
        ft=sh.part(f'foot_{s}',(0,20,0),(-22,0,0)); ft.box(-2.5,-1,-7,5,2,9,'skin',grime=1)
        for i in range(4): ft.box(-2.5+i*1.3,0,-10+abs(i-1)*.7,1,1,4,'skin',g=-.05,grime=1)
    ab=pel.part('abdomen',(0,-3,0),(16,0,0)); ab.box(-3.5,-14,-2,7,14,4,'skin',hollow=.8)
    for i in range(4): ab.box(-1,-13+i*3.4,1.4,2,2,2,'bone',g=-.1)
    ch=ab.part('chest',(0,-13,0),(24,0,0)); ch.box(-5,-18,-3,10,18,6,'gore',hollow=.5)
    for i in range(6):
        w=[14,15,14,13,12,10][i]; d=[8,9,9,8,8,7][i]; ch.box(-w/2,-17+i*2.9,-d/2,w,2,d,'skin',g=-.2,rib=1)
    for i in range(5): ch.box(-1,-16+i*3.3,3.6,2,2,3,'bone',g=-.1)
    ch.box(-8.5,-20,-2.5,17,3,5,'skin').box(-7.5,-18,2.4,5,9,2,'skin',g=.05).box(2.5,-18,2.4,5,9,2,'skin',g=.05)
    nk=ch.part('neck',(0,-19,-.5),(30,0,0)); nk.box(-2,-13,-2,4,14,4,'skin').box(-3,-12,-2.4,1,12,2,'skin',g=-.05).box(2,-12,-2.4,1,12,2,'skin',g=-.05)
    for i in range(3): nk.box(-.5,-11+i*3.6,1.4,1,2,2,'bone',g=.05)
    hd=nk.part('head',(0,-12.5,0),(-78,0,0))
    hd.box(-4.5,-13,-7,9,10,12,'skin',face='blind').box(-4,-14.2,-5,8,2,9,'skin').box(-3.5,-3.4,-6,7,2,8,'throat',g=-.1)
    hd.box(-4.8,-10.8,-7.5,10,1,2,'skin',g=-.15).box(-.5,-8,-7.6,1,3,1,'skin',g=.1)
    for x in (-3.6,-1.2,1.1,2.9): hd.box(x,-14.6,-3+r.uniform(-1,1),1,1,7,'bone',g=-.3) # the skull shows through
    teeth(hd,[-3.5+i for i in range(7)],-3.6,-6.8,2,r)
    jw=hd.part('jaw',(0,-3.6,3),(12,0,0)); jw.box(-4,2,-9.6,8,2,10,'skin',grime=.25,face='chin').box(-4,-1.4,-5,1,4,5,'gore').box(3,-1.4,-5,1,4,5,'gore').box(-3,1.2,-8.4,6,1,8,'throat'); teeth(jw,[-3.5+i for i in range(7)],2.4,-9.4,2,r,up=True)
    for s,k in (('l',1),('r',-1)):
        # The funnel opens to the front. The outer part folds
        e=hd.part(f'ear_{s}',(4.4*k,-8.5,-1),(0,52*k,-6*k)); e.box(-.5,-7,-1,1,13,8,'skin',g=.05).box(-.5,-12,1,1,6,5,'skin',g=-.05).box(-.5+.7*k,-5,0,1,9,7,'raw',g=-.25)
        o=e.part(f'fold_{s}',(0,0,6.6),(0,-34*k,0)); o.box(-.5,-9,0,1,16,6,'skin').box(-.5,-13,.5,1,5,3,'skin',g=-.1).box(-.5+.6*k,-7,0,1,12,5,'raw',g=-.25)
        for i in range(3): o.box(-.5,[-7,-1,4][i],5.4,1,[3,2,3][i],2,'skin',g=-.12)
        lb=e.part(f'lobe_{s}',(0,5.6,1),(6,0,0)); lb.box(-.5,0,-1,1,7,3,'skin',g=-.05).box(-.5,6,-.5,1,3,2,'raw',g=-.2)
        ua=ch.part(f'arm_{s}',(8.5*k,-18,0),(-34,0,-9*k)); ua.box(-1.5,-1,-1.5,3,24,3).box(-2,-1.6,-2,4,4,4,'skin',g=.1).box(-1.5,19,-2,3,5,4,'skin',g=.2)
        fa=ua.part(f'fore_{s}',(0,23,0),(-20,0,5*k)); fa.box(-1,0,-1.5,2,25,3,'skin',g=.2,grime=.7).box(-1.5,2,-1.5,3,8,3,'skin',g=.1)
        h=fa.part(f'hand_{s}',(0,24.5,0),(8,0,0)); h.box(-3,0,-1,6,7,2,'skin',grime=.9); fingers(h,s,4,9,7,6.4,30)
        t=h.part(f'thumb_{s}',(-2.8*k,1.5,-.5),(-20,0,40*k)); t.box(-.5,0,-.5,1,7,1,'skin',grime=1).box(-.5,6.4,-.5,1,2,1,'nail',g=-.2)
    return root
MODELS=dict(listener=(listener,256),snatcher=(snatcher,256),tenant=(tenant,256),bent=(bent,256),knocker=(knocker,256),ripper=(ripper,256),mauler=(mauler,256),gallows=(gallows,512))
