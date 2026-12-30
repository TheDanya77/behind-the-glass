"""Pictures, models, recipes, recipe unlocks and drops of the items. Usage: python tools/build_items.py ."""
import json,os,sys
import numpy as np
from PIL import Image
ROOT=sys.argv[1]; A=ROOT+'/src/main/resources/assets/behindtheglass/'; D=ROOT+'/src/main/resources/data/'; N=32
rng=np.random.default_rng(909)
def C(h): return np.array([int(h[i:i+2],16) for i in (0,2,4)],float)
def new(): return np.zeros((N,N,4))
Y,X=np.mgrid[0:N,0:N]+.5
# Along the sword: 0 at the handle (bottom left), 1 at the tip (top right). Across: pixels, positive = lower right.
ALONG=(X+(N-Y))/2/N; ACROSS=(X-(N-Y))/2**.5
def put(im,mask,col,a=255):
    im[mask,:3]=(col[mask] if isinstance(col,np.ndarray) and col.ndim==3 else col); im[mask,3]=a[mask] if isinstance(a,np.ndarray) else a
def outline(im,col='0a080c'):
    s=im[...,3]>0; e=np.zeros_like(s); e[1:]|=s[:-1]; e[:-1]|=s[1:]; e[:,1:]|=s[:,:-1]; e[:,:-1]|=s[:,1:]; put(im,e&~s,C(col))
def noisy(col,k=14): return np.clip(C(col)+rng.normal(0,k,(N,N,1)),0,255)
def save(im,n):
    os.makedirs(A+'textures/item',exist_ok=True); Image.fromarray(np.clip(im,0,255).astype('uint8'),'RGBA').save(A+f'textures/item/{n}.png')
def grip(im,lo,hi,a,b,w=1.5):
    m=(ALONG>lo)&(ALONG<hi)&(abs(ACROSS)<w); put(im,m,np.where(((ALONG*N*1.4).astype(int)%2==0)[...,None],C(a),C(b)))

def windowpane():
    im=new(); w=np.interp(ALONG,[.3,.86,.97],[3.3,3.1,0]); m=(ALONG>.3)&(ALONG<.97)&(abs(ACROSS)<w); k=(ACROSS/3.3)[...,None]
    put(im,m,C('24405e')+(k<-.1)*C('1c2c34')+(abs((ALONG*N*1.4+ACROSS*2)%11-5)<1)[...,None]*C('4c6a70'),205)
    put(im,m&(abs(ACROSS)>w-1),C('b8dce8'),240)
    put(im,m&(abs(ACROSS)<.55),C('2a2c34')); put(im,m&(abs((ALONG-.3)%.22-.11)<.018),C('34363e'))
    crack=m&(abs(ACROSS-2.2*np.sin(ALONG*40)-.6)<.45)&(ALONG>.62); put(im,crack,C('eef8ff'))
    grip(im,.07,.29,'4a3020','2c1c14'); put(im,(abs(ALONG-.3)<.03)&(abs(ACROSS)<6),C('4a4c56')); put(im,(ALONG<.075)&(abs(ACROSS)<2.2)&(ALONG>.02),C('8ab4c4')); outline(im); return im
def ropecutter():
    im=new(); mid=3.2*np.sin((ALONG-.28)*4.6); w=np.interp(ALONG,[.28,.7,.98],[2.2,3.4,0]); v=ACROSS-mid+1.2; m=(ALONG>.28)&(ALONG<.98)&(abs(v)<w)
    put(im,m,noisy('6a7078',8)+((v>0)[...,None]*34)); put(im,m&(v>w-1.1),C('e6ecee')); put(im,m&(v<-w+1),C('30343a'))
    for a in (.45,.55,.65): put(im,m&(abs(ALONG-a)<.014)&(v>w-2.6),C('30343a'))
    grip(im,.05,.29,'b0925a','7c6236',2); put(im,(abs(ALONG-.29)<.028)&(abs(ACROSS)<4),C('5a4526')); put(im,(abs(X-5.5)<.6)&(Y>27)&(Y<31.5),C('b0925a')); outline(im); return im
def red_claw():
    im=new(); mid=4.2*np.sin((ALONG-.26)*3.4)-1.6; w=np.interp(ALONG,[.26,.45,.8,1.],[3.6,4.4,2.4,0]); v=ACROSS-mid; m=(ALONG>.26)&(ALONG<1)&(abs(v)<w); t=np.clip((ALONG-.26)/.7,0,1)[...,None]
    put(im,m,(C('22080a')*(1-t)+C('c01c1c')*t)+rng.normal(0,9,(N,N,1))); put(im,m&(abs(v+w*.35)<.6),C('f06a50')*(.45+.55*t)); put(im,m&(v>w-1.1),C('5a0c10')); put(im,(ALONG>.93)&m,C('ffb09a'))
    fur=(ALONG>.22)&(ALONG<.36+rng.uniform(-.03,.04,(N,N)))&(abs(ACROSS)<4.6); put(im,fur,noisy('1c1c20',9)); grip(im,.05,.23,'d8ccb0','a89a7c',1.7); outline(im); return im
def night_glass():
    im=new(); m=(X*1.0+Y*.55>17)&(X*.9-Y*.5<16.5)&(Y>3)&(X*-.35+Y<25.5)&(X>7); k=((X*.8+Y)%13)/13
    put(im,m,C('141c34')+k[...,None]*C('2c4664'),225); put(im,m&(abs(X-Y*.55-6.5)<.8),C('90b8d0'),235); e=m&~(np.roll(m,1,0)&np.roll(m,-1,0)&np.roll(m,1,1)&np.roll(m,-1,1)); put(im,e,C('a8d0e0'))
    for x in (13,18): put(im,(abs(X-x-.5)<1)&(abs(Y-14)<1)&m,C('fff6d8'))
    outline(im); return im
def torn_page():
    im=new(); edge=rng.integers(-2,2,N)[:,None]; m=(X>7+edge*.8)&(X<25)&(Y>4)&(Y<28+rng.integers(-2,1,N)[None,:]); put(im,m,noisy('cdbd96',9))
    for y in range(8,25,3): put(im,m&(abs(Y-y-.5)<.6)&(X>10)&(X<13+rng.integers(6,11)),C('4a3a30'))
    put(im,m&((X-19)**2+(Y-21)**2<9),C('6a1414')); outline(im); return im
def mauler_claw():
    im=new(); r=((X-26)**2+(Y-27)**2)**.5; a=np.arctan2(27-Y,26-X)/(np.pi/2); w=np.interp(a,[-.04,.25,.8,1.1],[0,3.4,8,8.5]); m=(r<21)&(r>21-w)&(a>-.04)&(a<1.05); t=np.clip(a,0,1)[...,None]
    put(im,m,C('d82a22')*(1-t)+C('240809')*t); put(im,m&(r>19.5),C('f07058')*(1-t*.5)); put(im,((X-24)**2+(Y-10)**2<30),noisy('1e1e22',10)); outline(im); return im
def diary(n):
    cover=('5a3a24','3e4a3a','2c3a4c','5c1c1c','18161c')[n-1]; im=new(); m=(X>6)&(X<26)&(Y>3)&(Y<29); put(im,m,noisy(cover,7)); put(im,(X>24)&(X<27)&(Y>5)&(Y<28),C('cabb94')); put(im,(X>7)&(X<25)&(Y>27)&(Y<29.6),C('a89a76')); put(im,m&(X<9),C(cover)*.6)
    for x,y in ((10,4),(23,4),(10,26),(23,26)): put(im,(abs(X-x-.5)<1.1)&(abs(Y-y-.5)<1.1),C('a08a50'))
    g=C('d8c078'); u,v=X-17,Y-16
    s=[(np.maximum(abs(u),abs(v))<6)&((np.maximum(abs(u),abs(v))>4.6)|(abs(u)<.8)|(abs(v)<.8)),
       (abs(u)<4.2)&(abs(v)<7)&((abs(u)>3)|(abs(v)>5.8)|((u-1.6)**2+v**2<1.2)),
       ((abs(u)<1.1)&(v>-1)&(v<8))|((abs(u)<(v+9)*.55)&(v>-9)&(v<1)),
       (abs((u+v*.35)%4-2)<.8)&(abs(v)<7)&(abs(u)<6.5),
       ((abs(v)<4.6*(1-(u/7.5)**2))&~(abs(v)<3.2*(1-(u/6)**2)))|(u*u+v*v<3.4)][n-1]
    put(im,s,C('e04030') if n in (4,5) else g); outline(im); return im

def glass_eye():
    im=new(); r=((X-16)**2+(Y-16)**2)**.5; a=np.arctan2(Y-16,X-16); m=r<11.5; put(im,m,C('1c2c44')+(np.clip(1-r/12,0,1)[...,None])*C('8a9098'),235); put(im,m&(r>10),C('90b8d0'))
    iris=r<6.2; put(im,iris,C('e0a030')*(.6+.4*(np.sin(a*13)*.5+.5))[...,None]); put(im,(abs(X-16)<1.7-abs(Y-16)*.24)&iris,C('0a0808')); put(im,(X-12)**2+(Y-10)**2<3.5,C('f4faff'))
    put(im,m&(abs(X-Y*.4-15-np.sin(Y*.9))<.5)&(r>6.2),C('0e1422')); outline(im); return im

for f in (windowpane,ropecutter,red_claw,night_glass,torn_page,mauler_claw): save(f(),f.__name__)
for n in range(1,6): save(diary(n),f'diary_{n}')
save(glass_eye(),'glass_eye')

def write(p,o):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w',encoding='utf-8',newline='\n').write(json.dumps(o,indent=2)+'\n')
M='behindtheglass:'; SWORDS=('windowpane','ropecutter','red_claw'); ITEMS=SWORDS+('night_glass','torn_page','mauler_claw')+tuple(f'diary_{n}' for n in range(1,6))+('glass_eye',)
for i in ITEMS: write(A+f'models/item/{i}.json',{'parent':'minecraft:item/'+('handheld' if i in SWORDS else 'generated'),'textures':{'layer0':M+'item/'+i}})
def unlock(name,item): write(D+f'behindtheglass/advancement/recipes/{name}.json',{'parent':'minecraft:recipes/root','criteria':{'has_item':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':item}]}},'has_recipe':{'trigger':'minecraft:recipe_unlocked','conditions':{'recipe':M+name}}},'requirements':[['has_item','has_recipe']],'rewards':{'recipes':[M+name]}})
def shaped(name,rows,keys,by):
    write(D+f'behindtheglass/recipe/{name}.json',{'type':'minecraft:crafting_shaped','category':'equipment','pattern':rows,'key':{k:{'item':v} for k,v in keys.items()},'result':{'id':M+name,'count':1}}); unlock(name,by)
def shapeless(name,items,by):
    write(D+f'behindtheglass/recipe/{name}.json',{'type':'minecraft:crafting_shapeless','category':'misc','ingredients':[{'item':i} for i in items],'result':{'id':M+name,'count':1}}); unlock(name,by)
m='minecraft:'; G=M+'night_glass'; P=M+'torn_page'
shaped('windowpane',[' G ','AGA',' D '],{'G':G,'A':m+'amethyst_shard','D':m+'diamond_sword'},G)
shaped('ropecutter',['GG ','GDS',' L '],{'G':G,'D':m+'diamond_sword','S':m+'shears','L':m+'lead'},G)
shaped('red_claw',['CGC',' N ',' D '],{'C':M+'mauler_claw','G':G,'N':m+'netherite_scrap','D':m+'diamond_sword'},M+'mauler_claw')
shaped('glass_eye',[' G ','GEG',' G '],{'G':G,'E':m+'ender_pearl'},G)
shapeless('diary_1',[m+'book',m+'ink_sac',m+'feather',m+'glass_pane'],m+'book')
shapeless('diary_2',[m+'book',P,m+'iron_ingot',m+'oak_door'],P)
shapeless('diary_3',[m+'book',P,P,m+'spruce_sapling',m+'bone'],P)
shapeless('diary_4',[m+'book',P,P,m+'phantom_membrane',m+'redstone'],P)
shapeless('diary_5',[m+'book',P,P,P,G,m+'ender_pearl'],P)
def pool(item,lo,hi,chance=1):
    c=[{'condition':'minecraft:killed_by_player'}]+([{'condition':'minecraft:random_chance','chance':chance}] if chance<1 else [])
    return {'rolls':1,'entries':[{'type':'minecraft:item','name':item,'functions':[{'function':'minecraft:set_count','count':{'type':'minecraft:uniform','min':lo,'max':hi}},{'function':'minecraft:enchanted_count_increase','enchantment':'minecraft:looting','count':{'type':'minecraft:uniform','min':0,'max':1}}]}],'conditions':c}
for who,lo,hi in (('tenant',1,2),('bent',1,2),('knocker',1,2),('ripper',1,2),('snatcher',2,3),('listener',2,3),('mauler',2,3),('gallows',6,9)):
    pools=[pool(G,lo,hi),pool(P,1,1,.5) if who!='gallows' else pool(P,3,3)]
    if who=='mauler': pools.append(pool(M+'mauler_claw',1,2))
    write(D+f'behindtheglass/loot_table/entities/{who}.json',{'type':'minecraft:entity','pools':pools,'random_sequence':M+'entities/'+who})
write(D+'minecraft/tags/item/swords.json',{'values':[M+s for s in SWORDS]})
