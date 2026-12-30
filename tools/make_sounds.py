"""Synthesizes every sound of the mod from scratch (numpy only, no samples) and encodes mono OGG.

python make_sounds.py OUT [prefix ...]   With prefixes, only the matching sounds are written.
"""
import numpy as np,subprocess,sys,os,json
from scipy.signal import butter,sosfilt,fftconvolve
SR=44100; OUT=sys.argv[1]; ONLY=tuple(sys.argv[2:]);
# Recorded sounds from import_sounds.py. Written here only when they are named on the command line.
IMPORTED=('footstep','tenant_step','ripper_step','mauler_step','wing','knock_','tap_glass','scare_tenant','scare_knocker'); os.makedirs(OUT,exist_ok=True); R=np.random.default_rng(66)
T=lambda s:np.arange(int(SR*s))/SR
noise=lambda n:R.standard_normal(n)
def filt(x,lo=None,hi=None,o=2):
    if lo and hi: s=butter(o,[lo,hi],'band',fs=SR,output='sos')
    elif lo: s=butter(o,lo,'high',fs=SR,output='sos')
    else: s=butter(o,hi,'low',fs=SR,output='sos')
    return sosfilt(s,x)
def smooth(n,rate,lo,hi):
    k=max(2,int(n/SR*rate)+3); return np.interp(np.arange(n)/SR*rate,np.arange(k),R.uniform(lo,hi,k))
def env(n,a,r,curve=1.):
    e=np.ones(n); A=int(a*SR); L=int(r*SR); e[:A]*=np.linspace(0,1,A)**curve; e[n-L:]*=np.linspace(1,0,L)**1.5; return e
def add(dst,src,at,g=1.):
    i=int(at*SR); m=min(len(src),len(dst)-i)
    if m>0: dst[i:i+m]+=src[:m]*g
def modes(freqs,decays,amps,dur):
    t=T(dur); return sum(a*np.exp(-t/d)*np.sin(2*np.pi*f*t+R.uniform(0,6)) for f,d,a in zip(freqs,decays,amps))
def room(x,size=.5,wet=.3,dark=3500):
    n=int(SR*size); ir=filt(noise(n)*np.exp(-np.arange(n)/SR/(size/5)),hi=dark); ir/=np.sqrt((ir**2).sum()); w=fftconvolve(x,ir)
    y=np.zeros(len(w)); y[:len(x)]+=x; return y+wet*w
def glottal(f,n,rough=.0,sub=0.):
    ph=np.cumsum(f*(1+rough*smooth(n,90,-1,1)))/SR; p=ph%1; g=np.where(p<.6,np.sin(np.pi*p/.6)**2,0)-.3
    if sub: g*=1-sub*((ph%2)>1)          # every second pulse weaker: a broken voice
    return np.diff(g,prepend=0)*6
def formants(x,F,Q=9):
    """time varying formants, block based"""
    n=len(x); B=1024; y=np.zeros(n+B*2); w=np.hanning(B*2)
    for s in range(0,n,B):
        seg=np.zeros(B*2); c=x[s:s+B*2]; seg[:len(c)]=c; out=np.zeros(B*2); k=s/n
        S=np.fft.rfft(seg*w); fr=np.fft.rfftfreq(B*2,1/SR); H=np.zeros(len(fr))
        for (a,b,g) in F: f0=a+(b-a)*k; bw=f0/Q; H+=g/(1+((fr-f0)/bw)**2)
        y[s:s+B*2]+=np.fft.irfft(S*H)
    return y[:n]
dist=lambda x,g:np.tanh(x/np.abs(x).max()*g)
def save(name,x,peak=.8):
    if not name.startswith(ONLY) if ONLY else name.startswith(IMPORTED): return
    x=filt(np.asarray(x,float),lo=28); x/=np.abs(x).max()+1e-9; x*=peak; f=int(.004*SR); x[:f]*=np.linspace(0,1,f); x[-f*4:]*=np.linspace(1,0,f*4)
    p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',f'{OUT}/{name}.ogg'],input=x.astype('<f4').tobytes()); assert p.returncode==0
    print(f'{name:18s}{len(x)/SR:5.2f}s  rms {20*np.log10(np.sqrt((x**2).mean())):6.1f} dB')

def squeak():
    n=int(1.9*SR); f=smooth(n,7,1100,1900)+np.linspace(0,500,n); stick=(np.sin(2*np.pi*np.cumsum(smooth(n,5,35,80))/SR)>-.2)*1.; x=np.sin(2*np.pi*np.cumsum(f)/SR+2*np.sin(2*np.pi*np.cumsum(f*2.01)/SR))
    return filt(x*(.3+.7*filt(stick,hi=300))*smooth(n,8,.2,1),700,7000)*env(n,.15,.4)
save('glass_squeak',room(squeak(),.4,.3),.5)
def step(f,d): return modes([f,f*1.9,f*3.1],[d,d*.6,d*.3],[1,.5,.25],.5)+np.r_[filt(noise(int(.06*SR))*np.exp(-T(.06)/.015),hi=900)*1.2,np.zeros(int(.5*SR)-int(.06*SR))]
def creak(dur,a,b):
    n=int(dur*SR); r=np.linspace(a,b,n)*smooth(n,14,.8,1.25); p=np.diff(np.floor(np.cumsum(r)/SR),prepend=0); return filt(fftconvolve(p,modes([410,770,1290,2150],[.012,.009,.006,.004],[1,.8,.6,.4],.08))[:n],200,4000)*env(n,.05,.15)
for v in range(2):
    x=np.zeros(int(2.7*SR)); at=.05
    for i in range([3,4][v]):
        d=R.uniform(.35,.6); n=int(d*SR); s=sum(filt(noise(n),f,f*1.5)*smooth(n,60,.0,1)**2 for f in (900,1700,3100)); grit=np.diff(np.floor(np.cumsum(smooth(n,20,90,240))/SR),prepend=0); s=s+3*filt(grit,600,5000); add(x,s*env(n,.04,.12)*np.linspace(.6,1,n),at); at+=d+R.uniform(.06,.25)
    save(f'scratch{v+1}',room(x,.45,.35,2600),.75)
def breath(d,inh,wet):
    n=int(d*SR); s=formants(noise(n),[(500,700,.5),(1300,1700,1),(2500,2900,.8),(3900,3700,.4)] if inh else [(750,480,1),(1200,900,.8),(2300,2000,.4)],5); s*=np.sin(np.pi*np.linspace(0,1,n)**(.8 if inh else .5))**1.5
    r=np.diff(np.floor(np.cumsum(smooth(n,12,24,46))/SR),prepend=0); r=formants(r*8,[(420,360,1),(1000,900,.7),(2300,2200,.3)],6)*np.sin(np.pi*np.linspace(0,1,n)); return s/np.abs(s).max()+wet*r/(np.abs(r).max()+1e-9)
for v in range(2):
    x=np.zeros(int(3.8*SR)); add(x,breath(1.3,True,.35),.05,.8); add(x,breath(1.9,False,.6+.3*v),1.55,1); save(f'breath{v+1}',room(x,.12,.1),.75)
def whisper(syl):
    x=np.zeros(int((len(syl)*.24+.6)*SR)); at=.05; V={'a':[(800,760,1),(1250,1200,.9),(2600,2600,.4)],'i':[(330,300,.6),(2200,2300,1),(3000,3000,.7)],'u':[(350,320,1),(850,750,.7),(2300,2300,.2)],'e':[(520,480,.9),(1800,1850,1),(2600,2600,.5)]}
    for s in syl:
        c=filt(noise(int(.07*SR)),4200,9000)*env(int(.07*SR),.02,.03); add(x,c,at,.25 if s!='_' else 0)
        if s!='_': n=int(R.uniform(.16,.26)*SR); w=formants(noise(n),V[s],8); add(x,w/np.abs(w).max()*np.hanning(n)**.6,at+.05,R.uniform(.7,1))
        at+=R.uniform(.19,.27)
    return x
for v,s in enumerate(['ae_iua','iea_uu']):   # nonsense syllables; one copy forwards, one backwards
    a=whisper(s); y=np.zeros(len(a)+4000); add(y,a,0); add(y,a[::-1],.05,.5); save(f'whisper{v+1}',room(y,.6,.5),.6)
def crack(n_):
    x=np.zeros(int(.7*SR))
    at=.01
    for i in range(n_): add(x,modes([R.uniform(700,1500),R.uniform(1900,3200),R.uniform(3500,5200)],[.008,.005,.003],[1,.8,.5],.06)+np.r_[noise(50),np.zeros(int(.06*SR)-50)]*.8,at,R.uniform(.4,1)); at+=R.exponential(.035)+.006
    wet=filt(noise(int(.25*SR)),250,900)*np.exp(-T(.25)/.05); add(x,wet,.02,.35); return x
for v in range(3): save(f'bone_crack{v+1}',room(crack([7,4,11][v]),.2,.15),.75)
for v in range(2):
    x=np.zeros(int(.8*SR)); at=.01
    while at<.7: add(x,modes([R.uniform(900,1700),R.uniform(2400,3600)],[.006,.004],[1,.7],.05)+np.r_[noise(60)*.7,np.zeros(int(.05*SR)-60)],at,R.uniform(.4,1)); add(x,step(R.uniform(95,130),.02),at,.35); at+=R.uniform(.045,.085)
    save(f'skitter{v+1}',room(x,.2,.15),.7)
def scream(d,f0,f1,f2,rough,sub,F,br=.5,dst=4):
    n=int(d*SR); k=np.linspace(0,1,n); f=np.interp(k,[0,.12,.55,1],[f0,f1,f1*1.08,f2])*(1+.05*smooth(n,17,-1,1)); x=glottal(f,n,rough,sub)+.6*glottal(f*1.413,n,rough*1.5,sub)+br*noise(n)*(.4+.6*np.abs(np.sin(np.pi*np.cumsum(f/4)/SR)))
    y=formants(x,F,6); return dist(y,dst)
HI=[(900,1250,1),(1900,2300,1),(3300,3500,.9),(4800,5000,.4)]
for v in range(2):
    x=scream(1.25,340,[880,760][v],420,.10,.7,HI,.7); save(f'screech{v+1}',room(x*env(len(x),.03,.4),.9,.35),.85)
for v in range(2):
    d=[1.9,1.5][v]; n=int(d*SR); x=glottal(np.interp(np.linspace(0,1,n),[0,.4,1],[42,58,36])*(1+.06*smooth(n,9,-1,1)),n,.12,.6); y=formants(x+.12*noise(n),[(260,330,1),(620,540,.8),(1500,1300,.35),(2500,2500,.15)],5); save(f'growl{v+1}',room(dist(y,3)*env(n,.12,.5),.5,.25,2500),.85)
x=np.zeros(int(1.5*SR)); c=creak(.9,30,140); add(x,c/np.abs(c).max(),.02,.7)
for t in (.05,.16,.3,.38,.52,.6,.75,.88): add(x,crack(3),t,.6)
n=int(.9*SR); w=filt(noise(n),150,1100)*smooth(n,26,0,1)**2; add(x,w/np.abs(w).max()*env(n,.1,.3),.25,.6); save('ribs_open',room(x,.3,.2),.85)
# Jumpscares: a slam on the first millisecond, then the voice. Loud by contrast; peak is limited like all other sounds.
def slam():
    t=T(1.6); return dist(np.sin(2*np.pi*(38*t+34*(1-np.exp(-t*16))/16*4))*np.exp(-t/.35)+.8*filt(noise(len(t)),hi=1500)*np.exp(-t/.05),2.5)
def cluster(d,base): t=T(d); return sum(np.sin(2*np.pi*base*r*t*(1+.004*np.sin(2*np.pi*R.uniform(4,8)*t))+R.uniform(0,6))+.5*np.sin(2*np.pi*base*r*2*t) for r in (1,1.06,1.122,1.414,1.498,2.12))/6
def scare(voice,cl,g=.45):
    x=np.zeros(int(1.9*SR)); add(x,slam(),0,.9); add(x,voice*env(len(voice),.012,.45),.0,.85); c=cluster(1.5,cl); add(x,dist(c,2)*env(len(c),.005,.9),0,g); return room(dist(x,1.6),.8,.25)
save('scare_tenant',scare(scream(1.45,520,1020,300,.16,.8,[(1000,1300,1),(1700,2100,1),(3000,3300,1),(4300,4300,.5)],1.0,5),620),.95)
save('scare_bent',scare(scream(1.35,300,1380,700,.2,.75,[(1300,1700,1),(2600,3100,1),(4100,4200,.8)],.9,5),830,.35),.95)
v1=scream(1.5,90,150,70,.18,.8,[(520,640,1),(1100,1250,1),(2500,2400,.6)],.5,5); v2=scream(1.5,500,940,620,.08,.4,HI,.4,3); save('scare_knocker',scare(v1+.55*v2,440,.35),.95)
t=T(3.4); s=cluster(3.4,311)*np.exp(-t/1.2); s+=.6*np.sin(2*np.pi*52*t)*np.exp(-t/1.6); n=len(t); bow=filt(noise(n),1800,5200)*np.exp(-t/.5)*.12; save('stinger',room((s+bow)*env(n,.05,1.8),1.6,.6),.6)
t=T(.75); w=filt(noise(len(t)),200,3000)*np.sin(np.pi*(t/.75))**2; ph=np.sin(2*np.pi*np.cumsum(220*np.exp(-t*2.5))/SR)*np.exp(-t*3); save('vanish',room(w/np.abs(w).max()*.8+ph*.6,.6,.4),.6)
x=np.zeros(int(.7*SR))
for at,g,f in ((.01,1,52),(.23,.7,46)): tt=T(.22); add(x,np.sin(2*np.pi*(f*tt+1.1*(1-np.exp(-tt*50))/1))*np.exp(-tt/.055),at,g)
save('heartbeat',filt(x,hi=220),.8)

# ---- Things that hit wood, glass and gravel. Own seed, so changing them does not change the voices above.
R=np.random.default_rng(1207)
def burst(d,lo,hi,decay): n=int(d*SR); return filt(noise(n),lo,hi)*np.exp(-T(d)[:n]/decay)
def loud(x,g): return np.tanh(x/np.abs(x).max()*g)/np.tanh(g)
def knuckle(modes_,click,skin,dur=.4):
    """Bone on a panel: the panel rings for a few hundredths, the knuckle only clicks."""
    x=np.zeros(int(dur*SR)); f,d,a=zip(*modes_); j=R.uniform(.985,1.015,len(f)); x+=modes(np.array(f)*j,d,np.array(a)*R.uniform(.7,1.25,len(f)),dur)*np.minimum(1,T(dur)/.0008)
    add(x,burst(.012,1200,5200,.0025),0,click); add(x,burst(.05,180,900,.010),0,skin); return x
# Window: a dull thud of the whole pane in its frame, with a little loose glass on top.
PANE=[(52,.030,.9),(104,.026,.9),(218,.022,1.),(262,.018,.7),(457,.016,.9),(690,.012,.5),(1480,.012,.07),(2350,.009,.05)]
def pane(g):
    x=knuckle(PANE,.10,.8); at=.014
    for i in range(4): add(x,modes([R.uniform(1500,1900),R.uniform(2700,3400)],[.010,.007],[1,.6],.06),at,.07*.6**i); at+=R.uniform(.012,.022)
    return g*x
for v,times in enumerate([(0,.21,.44,.67),(0,.22,.43),(0,.24,.46,.66,.87)]):
    x=np.zeros(int(1.5*SR))
    for i,t in enumerate(times): add(x,pane([.85,.95,.8,1,.9][i]*R.uniform(.92,1.05)),.02+t*R.uniform(.98,1.02))
    save(f'tap_glass{v+1}',room(loud(x,3.),.25,.16,2400),.95)
# Wooden door: hollow panel, knuckles.
DOOR=[(96,.045,.7),(172,.034,1.),(248,.028,.9),(371,.022,.95),(522,.017,.8),(760,.011,.55),(1130,.007,.28),(1720,.005,.16)]
for v,times in enumerate([(0,.21,.42),(0,.20,.39,.60)]):
    x=np.zeros(int(1.5*SR))
    for i,t in enumerate(times): add(x,knuckle(DOOR,.55,.7)*[.9,.8,1,.95][i],.02+t*R.uniform(.98,1.02))
    save(f'knock_soft{v+1}',room(loud(x,1.8),.4,.22,2600),.92)
def latch(d=.35):
    x=np.zeros(int(d*SR)); at=.0; g=1
    while at<d-.08: add(x,modes([R.uniform(1700,2300),R.uniform(3000,3900),R.uniform(4600,5600)],[.012,.008,.005],[1,.7,.4],.07),at,g); at+=R.uniform(.018,.05); g*=.72
    return x
def fist(heavy):
    x=np.zeros(int(.8*SR)); t=T(.5); add(x,np.sin(2*np.pi*(58*t+1.6*(1-np.exp(-t*45))))*np.exp(-t/.085),0,.6*heavy)
    add(x,knuckle([(f*.82,d*1.7,a) for f,d,a in DOOR],1.2,2.6,.6),0,1.5); add(x,burst(.12,90,700,.03),0,1.2*heavy); add(x,latch(),.018,.16); return x
for v,times in enumerate([(0,.27,.53),(0,.25,.52,.76)]):
    x=np.zeros(int(1.9*SR))
    for t in times: add(x,fist(.8)*R.uniform(.88,1.05),.02+t*R.uniform(.98,1.02))
    save(f'knock_hard{v+1}',room(loud(x,3.6),.5,.28,2800),.97)
def splinter(d):
    x=np.zeros(int(d*SR)); at=0
    while at<d-.05: f=R.uniform(500,2600); add(x,modes([f,f*1.7,f*2.9],[.006,.004,.002],[1,.7,.4],.04)+np.r_[noise(70)*.8,np.zeros(int(.04*SR)-70)],at,R.uniform(.2,1)*np.exp(-at/.12)); at+=R.exponential(.012)+.002
    return x
for v in range(3):
    x=np.zeros(int(1.3*SR)); add(x,fist(.8),.004); add(x,knuckle([(f*1.1,d*1.6,a) for f,d,a in DOOR],1.6,2.4,.5),.004,1.1); add(x,splinter(.35),.010,[1.1,1.5,2.][v]); save(f'door_slam{v+1}',room(loud(x,3.2),.6,.3,2600),.97)
# Heavy feet on gravel: a thump you feel, then hundreds of stones that move under it.
def gravel(d,rate,peakat,fall):
    n=int(d*SR); x=np.zeros(n+4000); at=0
    while at<d:
        k=(at/peakat)**.7 if at<peakat else np.exp(-(at-peakat)/fall); at+=R.exponential(1/(rate*max(k,.06)))
        f=np.exp(R.uniform(np.log(700),np.log(6500))); m=int(R.uniform(.002,.011)*SR); g=R.pareto(2.6)*.35+.12; s=noise(m)*np.hanning(m); s=s*np.sin(2*np.pi*f*np.arange(m)/SR)+.5*s; add(x,s,at,min(g,1.6)*k*(1500/f)**.35)
    return x[:n]
def stomp(f,g):
    t=T(.35); b=np.sin(2*np.pi*(f*t+1.1*(1-np.exp(-t*60))))*np.exp(-t/.06); return g*(b+.8*burst(.35,110,420,.035)/3)
for v in range(5):
    x=np.zeros(int(.85*SR)); roll=R.uniform(.13,.18)
    add(x,stomp(R.uniform(66,78),.6),.004); a=gravel(.30,900,.018,.055); add(x,loud(a,5),.0,1.15); add(x,burst(.16,300,1500,.04),.0,.3)
    add(x,stomp(R.uniform(80,94),.28),roll); b=gravel(.42,750,.05,.09); add(x,loud(b,5),roll-.03,.85)
    save(f'footstep{v+1}',room(loud(filt(x,hi=9000),2.2),.18,.1,3000),.97)
# Roof: the same weight on boards, heard from below.
BOARD=[(92,.06,.7),(163,.05,.9),(248,.04,1.),(372,.03,.9),(590,.018,.6),(940,.010,.35)]
for v in range(3):
    x=np.zeros(int(1.1*SR)); add(x,stomp(R.uniform(60,72),.7),.004); add(x,knuckle(BOARD,.3,2.2,.6),.0,1.3); add(x,knuckle(BOARD,.08,.8,.6),R.uniform(.12,.16),.35)
    if v!=1: c=creak(R.uniform(.35,.55),R.uniform(38,60),R.uniform(70,130)); add(x,c/np.abs(c).max(),.16,.28)
    save(f'roof_steps{v+1}',room(loud(filt(x,hi=4000),3.4),.45,.3,2200),.97)

# ---- The Bent's hands and the Ripper. Own seed again.
R=np.random.default_rng(3107)
def slap(f,g):
    """A wet palm: a body thump, skin that smacks flat, and a little that sticks and lets go."""
    x=np.zeros(int(.3*SR)); t=T(.2); add(x,np.sin(2*np.pi*(f*t+1.2*(1-np.exp(-t*50))))*np.exp(-t/.035),0,.8); add(x,loud(burst(.09,350,2600,.014),2),0,.9); add(x,burst(.05,2200,6500,.006),.001,.5)
    n=int(.09*SR); w=filt(noise(n),500,2400)*(np.sin(2*np.pi*np.cumsum(smooth(n,30,40,130))/SR)>.2)*np.hanning(n); add(x,w,.055,.45); return g*x
def nails(d,rate): # four nails that drag over the floor
    n=int(d*SR); p=np.diff(np.floor(np.cumsum(smooth(n,25,rate*.6,rate*1.5))/SR),prepend=0); return filt(fftconvolve(p,modes([1850,2900,4300,6100],[.004,.003,.002,.0015],[1,.9,.7,.4],.03))[:n]+.05*noise(n),900,8000)*env(n,.008,d*.6)
for v in range(4):
    x=np.zeros(int(.62*SR)); at=.004
    for i in range(4): add(x,slap(R.uniform(78,120),[1,.62,.9,.55][i]*R.uniform(.85,1.1)),at); c=nails(R.uniform(.05,.09),R.uniform(120,260)); add(x,c/np.abs(c).max(),at+.02,.3); at+=[.062,.11,.06,0][i]*R.uniform(.85,1.2)
    c=crack(2); add(x,c,R.uniform(.1,.2),.55)      # a joint that bends the wrong way
    save(f'bent_step{v+1}',room(loud(x,2.6),.25,.18,3600),.95)
for v in range(4):
    x=np.zeros(int(.5*SR)); at=.004
    for i in range(3): add(x,stomp(R.uniform(70,95),.5),at); add(x,knuckle([(640,.012,1.),(1130,.010,.9),(1890,.007,.8),(3150,.005,.5)],1.4,1.2,.12),at,.8); c=nails(R.uniform(.07,.12),R.uniform(70,150)); add(x,c/np.abs(c).max(),at+.012,.6); at+=R.uniform(.05,.085)
    save(f'ripper_step{v+1}',room(loud(x,2.8),.25,.18,4200),.95)
for v in range(2): # jaws of bone that click faster and faster, over a throat without a voice
    d=1.7; n=int(d*SR); x=np.zeros(int(2.*SR)); at=.02; gap=.15
    while at<d-.15: add(x,knuckle([(780,.010,1.),(1420,.008,.9),(2300,.006,.7)],1.2,.6,.09),at,.5+.5*at/d); at+=gap*R.uniform(.8,1.2); gap*=[.88,.91][v]; gap=max(gap,.022)
    y=formants(glottal(np.interp(np.linspace(0,1,n),[0,.6,1],[60,88,48])*(1+.08*smooth(n,13,-1,1)),n,.2,.7)+.5*noise(n),[(420,620,1),(1100,1500,.9),(2700,3000,.6)],6); add(x,loud(y,3)*np.linspace(.15,1,n)*env(n,.2,.3),0,.45); save(f'ripper_call{v+1}',room(loud(x,1.8),.8,.4,3200),.9)
v1=scream(1.5,210,430,150,.22,.85,[(850,1100,1),(1800,2100,1),(3200,3400,.9)],1.1,6); v2=scream(1.5,900,1640,800,.16,.5,HI,.8,4)
x=scare(v1+.7*v2,740,.4); add(x,loud(nails(.7,45),3),.0,.35); save('scare_ripper',x,.9)

# ---- The Mauler. Own seed again.
R=np.random.default_rng(4111)
for v in range(4): # four paws of something very heavy: ground, claws, loose earth
    x=np.zeros(int(.8*SR)); at=.004
    for i in range(2): add(x,stomp(R.uniform(48,60),1.),at,[1,.75][i]); add(x,burst(.2,160,900,.035),at,1.3); g=gravel(.2,700,.015,.05); add(x,loud(g,4),at,.55); c=nails(R.uniform(.05,.08),R.uniform(60,110)); add(x,c/np.abs(c).max(),at+.01,.45); at+=R.uniform(.085,.12)
    save(f'mauler_step{v+1}',room(loud(filt(x,lo=60),3.6),.4,.2,2600),.97)
LOW=[(230,300,1),(520,640,1),(1250,1100,.6),(2600,2500,.3)]
for v in range(2):
    d=[1.5,1.9][v]; n=int(d*SR); k=np.linspace(0,1,n); f=np.interp(k,[0,.35,1],[48,74,44])*(1+.09*smooth(n,11,-1,1)); x=glottal(f,n,.2,.75)+.5*glottal(f*1.503,n,.2,.6)+.35*noise(n)*(.3+.7*np.abs(np.sin(np.pi*np.cumsum(f/2)/SR))); save(f'mauler_growl{v+1}',loud(room(loud(formants(x,LOW,5),6)*env(n,.08,.5),.6,.3,2800),2.5),.97)
# The howl: starts as a voice, climbs, breaks, falls. Long and far away.
d=3.6; n=int(d*SR); k=np.linspace(0,1,n); f=np.interp(k,[0,.16,.3,.62,.82,1],[150,310,418,402,330,190])*(1+.012*np.sin(2*np.pi*5.1*T(d)[:n])*np.clip(k*3-.6,0,1)+.02*smooth(n,6,-1,1))
x=glottal(f,n,.05,.25)+.45*glottal(f*.5,n,.12,.5)+.22*noise(n); y=formants(x,[(420,700,1),(900,1050,.9),(2500,2600,.35)],6); save('mauler_howl',loud(room(loud(y,3.5)*env(n,.25,1.1),2.2,.75,2400),2.5),.97)
v1=scream(1.6,95,190,60,.24,.85,[(420,600,1),(1000,1200,1),(2400,2600,.7)],.9,6); v2=scream(1.6,240,520,160,.2,.7,[(700,950,1),(1600,1900,1),(3100,3300,.7)],.9,5); x=scare(v1+.8*v2,392,.3); add(x,stomp(46,1.2),0,.6); save('scare_mauler',loud(x,2.2),.97)
# ---- The Gallows. Own seed, so that the sounds above stay the same.
R=np.random.default_rng(91)
for v in range(4):
    n=int(2.4*SR); t=T(2.4); x=np.zeros(n); f0=R.uniform(30,36)
    x+=np.sin(2*np.pi*np.cumsum(f0+55*np.exp(-t/.05))/SR)*np.exp(-t/.42)*1.5+np.sin(2*np.pi*np.cumsum(70+90*np.exp(-t/.03))/SR)*np.exp(-t/.16)
    x+=filt(noise(n),60,420)*np.exp(-t/.2)*1.3+filt(noise(n),300,1800)*np.exp(-t/.06)*.5
    for _ in range(26): d=R.uniform(.02,.07); m=int(d*SR); add(x,filt(noise(m),R.uniform(250,900),R.uniform(1200,3600))*np.exp(-np.arange(m)/SR/(d/4)),.06+R.exponential(.32) if R.random()<.95 else .5,R.uniform(.12,.5))   # falling earth and branches
    save(f'gallows_step{v+1}',room(loud(x,3.2),.9,.35,1600),.97)
for v in range(2):
    d=[4.6,5.2][v]; n=int(d*SR); k=np.linspace(0,1,n); f=np.interp(k,[0,.2,.55,1],[[41,55,52,33],[58,46,62,36]][v])*(1+.03*smooth(n,5,-1,1))
    x=glottal(f,n,.05,.5)+.7*glottal(f*1.498,n,.05,.3)+.5*glottal(f*2.01,n,.08,.2)+.12*noise(n); y=formants(x,[(170,240,1),(420,330,.8),(950,700,.35)],5)
    save(f'gallows_call{v+1}',room(loud(y,2.6)*env(n,.7,1.8),2.6,.8,1700),.95)
n=int(1.5*SR); t=T(1.5); w=filt(noise(n),180,1500)*np.interp(t,[0,.9,1.2,1.5],[.1,1,.5,0])**2*(.6+.4*np.sin(2*np.pi*np.cumsum(6+18*t)/SR)); sl=np.zeros(n)
for i in range(22): m=int(.05*SR); add(sl,filt(noise(m),500,2600)*np.exp(-np.arange(m)/SR/.012),R.uniform(.05,1.3),R.uniform(.2,.8))
save('gallows_reach',room(loud(w*2+sl,2),.6,.35,3000),.9)
n=int(1.2*SR); t=T(1.2); x=filt(noise(n),90,1100)*np.exp(-t/.09)*2+np.sin(2*np.pi*np.cumsum(60+130*np.exp(-t/.05))/SR)*np.exp(-t/.14)*1.6
for i in range(16): m=int(.06*SR); add(x,filt(noise(m),350,1900)*np.exp(-np.arange(m)/SR/.014),.1+i*.055+R.uniform(0,.03),R.uniform(.3,.8))        # it tightens
add(x,creak(.7,30,90),.25,1.5); save('gallows_grab',room(loud(x,3),.35,.25,3200),.95)
n=int(2.6*SR); x=np.zeros(n)
for i,at in enumerate((0,.42,.8,1.2,1.62)):
    m=int(.3*SR); q=T(.3); add(x,np.sin(2*np.pi*np.cumsum(55+100*np.exp(-q/.03))/SR)*np.exp(-q/.07)*1.5+filt(noise(m),80,900)*np.exp(-q/.05)*1.4,at,1-.12*i)
    for _ in range(14): g=int(.02*SR); add(x,filt(noise(g),1100,5200)*np.exp(-np.arange(g)/SR/.004),at+R.uniform(0,.13),R.uniform(.5,1.4)*(1-.1*i))   # bones
save('gallows_eat',room(loud(x,3),.5,.35,2600),.97)
v1=scream(1.9,62,120,45,.2,.9,[(300,420,1),(800,900,1),(1900,2100,.6)],.9,6); v2=scream(1.9,150,330,110,.22,.7,[(600,800,1),(1500,1700,1),(2900,3000,.6)],.9,5); save('scare_gallows',scare(v1+.7*v2,330,.3),.9)
# Its death. 5 seconds, because it hits the ground 4.6 seconds after the start: a scream that breaks and sinks into a groan.
R=np.random.default_rng(140); n=int(5.4*SR); k=T(5.4)
f=np.interp(k,[0,.35,1.6,2.5,3.6,5.4],[70,210,185,120,62,26])*(1+.05*smooth(n,9,-1,1)); g=np.interp(k,[0,.15,2.2,3.4,4.6,5.4],[0,1,1,.75,.6,0])
x=glottal(f,n,.09,.5)+.8*glottal(f*1.503,n,.09,.3)+.6*glottal(f*.5,n,.06,.4)+.3*noise(n)*np.interp(k,[0,.4,3,5.4],[.4,1,.5,.2])
x=formants(x,[(300,200,1),(820,860,.9),(1900,1000,.5)],5)*g
for at in (2.5,2.72,3.1,3.5,3.62,4.0,4.3): m=int(.25*SR); q=T(.25); add(x,filt(noise(m),200,2600)*np.exp(-q/.03)*np.abs(x).max()*.7,at)   # the legs break
save('gallows_death',room(loud(x,2.8),2.2,.6,2200),.97)

# ---- The Snatcher: a dry insect rattle under a thin scream.
R=np.random.default_rng(211)
def rattle(d,lo,hi):
    n=int(d*SR); rate=np.interp(np.linspace(0,1,n),[0,.4,1],[lo,hi,lo]); ph=np.cumsum(rate)/SR; return filt(noise(n),900,5200)*np.exp(-(ph%1)*5)
for v in range(2):
    d=[1.3,1.6][v]; n=int(d*SR); k=np.linspace(0,1,n); f=np.interp(k,[0,.2,.6,1],[[320,760,690,300],[280,620,840,260]][v])*(1+.05*smooth(n,28,-1,1))
    x=formants(glottal(f,n,.12,.5)+.35*noise(n),[(900,1300,1),(2300,2700,.9),(3900,4100,.5)],5); x=x/np.abs(x).max()+rattle(d,26,58)*.5; save(f'snatcher_call{v+1}',room(loud(x,2.2)*env(n,.03,.5),.9,.4,4200),.9)
v1=scream(1.6,430,980,240,.2,.8,[(1000,1400,1),(2500,2900,.9),(3800,4100,.5)],.9,5); v2=scream(1.6,90,170,60,.24,.8,[(400,560,1),(1000,1200,.8)],.9,6); x=scare(v1+.8*v2,466,.3); add(x,rattle(1.5,40,75),0,.35*np.abs(x).max()); save('scare_snatcher',x,.88)
# The end of the steps: pulled in, cut off, one deep blow, and a breath that is left over.
n=int(.62*SR); u=np.linspace(0,1,n); pull=filt(noise(n),180,3600)*u**3.2; pull/=np.abs(pull).max(); moan=np.sin(2*np.pi*np.cumsum(70+230*u**2.5)/SR)*u**2.6
x=np.zeros(int(2.1*SR)); add(x,(pull+.55*moan)*env(n,.02,.006),0,.85)
t=T(1.1); add(x,np.sin(2*np.pi*np.cumsum(38+55*np.exp(-t*16))/SR)*np.exp(-t/.28)+.35*modes([97,143,211],[.16,.11,.07],[1,.7,.5],1.1),.66,1.1)
m=int(1.1*SR); out=filt(noise(m),300,1500)*np.sin(np.pi*np.linspace(0,1,m)**.45)**2; add(x,out/np.abs(out).max(),.86,.16)
save('steps_end',room(loud(x,1.8),.9,.3,2400),.95)
# Claws inside the rock: four of them, dragged at the same time, heard through stone.
R=np.random.default_rng(130)
for v in range(3):
    d=[.55,.8,.42][v]; n=int(d*SR); x=np.zeros(n+int(.2*SR)); k=np.linspace(0,1,n)
    for c in range(4):
        grit=np.diff(np.floor(np.cumsum(smooth(n,26,70,210)*(1.25-.5*k))/SR),prepend=0); s=2.6*filt(grit,420,2600)+filt(noise(n),500+c*160,1500+c*260)*smooth(n,45,0,1)**2*.5
        add(x,s*np.sin(np.pi*k**.7)**.6,.012*c+R.uniform(0,.02),R.uniform(.7,1))
    m=int(.09*SR); add(x,filt(noise(m),70,330)*np.exp(-np.arange(m)/SR/.02),0,.5*np.abs(x).max()); save(f'wall_scratch{v+1}',room(filt(x,hi=2300),.6,.5,1500),.85)
# The False Friend, 3.1 seconds. The times belong to MimicEntity: four jerks of the neck, growing from 1.4, the skin breaks at 2.2.
R=np.random.default_rng(131); n=int(3.3*SR); k=T(3.3); x=np.zeros(n)
def crunch(at,g):
    m=int(.22*SR); q=T(.22); add(x,filt(noise(m),160,2400)*np.exp(-q/.022)*1.3+np.sin(2*np.pi*np.cumsum(70+120*np.exp(-q/.02))/SR)*np.exp(-q/.05),at,g)
    for _ in range(9): c=int(.018*SR); add(x,filt(noise(c),1300,5600)*np.exp(-np.arange(c)/SR/.0035),at+R.uniform(0,.09),g*R.uniform(.5,1.3))
for at in (.1,.4,.65,.85): crunch(at,1.1)
for i in range(9): crunch(1.4+i*.1+R.uniform(-.02,.02),.45+.05*i)
add(x,creak(1.0,24,120),1.35,2.2)
g=np.interp(k,[0,1.2,1.6,2.2,2.35,2.9,3.3],[0,0,.25,.45,1,.8,0]); f=np.interp(k,[0,1.3,2.15,2.4,3.3],[60,64,120,300,150])*(1+.06*smooth(n,17,-1,1))
v=formants(glottal(f,n,.12,.55)+.7*glottal(f*.5,n,.08,.4)+.35*noise(n),[(420,900,1),(1100,2300,.9),(2700,3300,.5)],5); x+=v/np.abs(v).max()*g*1.7
m=int(.5*SR); q=T(.5); add(x,filt(noise(m),90,1500)*np.exp(-q/.09)*1.6+np.sin(2*np.pi*np.cumsum(48+90*np.exp(-q/.04))/SR)*np.exp(-q/.16)*1.8,2.2,1.2)
save('transform',room(loud(x,2.2),.7,.3,3600),.95)

# ---- The Listener. Own seed again.
R=np.random.default_rng(2020)
def tock(f,g=1.):
    """A tongue against a dry palate: one click, and the hollow of the mouth behind it."""
    x=modes([f,f*1.62,f*2.7],[.012,.006,.003],[1,.6,.35],.09); x[:40]+=noise(40)*.5; return g*x
for v in range(3):
    x=np.zeros(int([1.5,1.3,1.9][v]*SR)); at=.02; gap=[.15,.11,.2][v]; f=[1150,1320,980][v]
    for i in range([9,11,12][v]): add(x,tock(f*R.uniform(.93,1.07),R.uniform(.65,1)*(1 if i%4 else 1.15)),at); at+=gap*R.uniform(.85,1.12); gap=max(.026,gap*[.78,.82,.8][v])
    save(f'listener_click{v+1}',room(x,.7,.38,3400),.8)
for v in range(4):
    x=np.zeros(int(.6*SR)); add(x,slap(R.uniform(66,84),.55),.004); add(x,burst(.2,240,1300,.06),.07,.35); d=filt(noise(int(.26*SR)),500,2600)*env(int(.26*SR),.08,.14); add(x,d/np.abs(d).max(),.12,.16)
    save(f'listener_step{v+1}',room(loud(x,1.8),.22,.16,2400),.85)
for v in range(2): # It has heard something: the air goes in, then the throat locks
    x=np.zeros(int(1.5*SR)); b=breath(.5,True,.3); add(x,b/np.abs(b).max(),.0,.9); n=int(.75*SR); k=np.linspace(0,1,n)
    g=glottal(np.interp(k,[0,.3,1],[70,[96,82][v],38])*(1+.12*smooth(n,22,-1,1)),n,.2,.75); c=formants(g+.12*noise(n),[(640,460,1),(1250,1000,.9),(2500,2300,.5)],7); add(x,c/np.abs(c).max()*env(n,.01,.4),.48,1)
    for i in range(3): add(x,tock(R.uniform(1000,1300)),.44+i*.035,.6)
    save(f'listener_hear{v+1}',room(loud(x,1.7),.6,.32,3400),.9)
x=scream(1.5,210,760,170,.22,.85,[(780,1050,1),(1500,1900,1),(2800,3200,1),(4300,4600,.5)],.9,5)
for i in range(16): add(x,tock(R.uniform(900,1500)),i*.06+R.uniform(0,.02),1.1*np.abs(x).max()*(1-i/18))
save('scare_listener',loud(scare(loud(x,3.2)*5,520,.4),1.9),.95)
