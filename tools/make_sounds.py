"""Synthesizes every sound of the mod from scratch (numpy only, no samples) and encodes mono OGG."""
import numpy as np,subprocess,sys,os,json
from scipy.signal import butter,sosfilt,fftconvolve
SR=44100; OUT=sys.argv[1]; os.makedirs(OUT,exist_ok=True); R=np.random.default_rng(66)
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
    x=filt(np.asarray(x,float),lo=28); x/=np.abs(x).max()+1e-9; x*=peak; f=int(.004*SR); x[:f]*=np.linspace(0,1,f); x[-f*4:]*=np.linspace(1,0,f*4)
    p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',f'{OUT}/{name}.ogg'],input=x.astype('<f4').tobytes()); assert p.returncode==0
    print(f'{name:18s}{len(x)/SR:5.2f}s  rms {20*np.log10(np.sqrt((x**2).mean())):6.1f} dB')

def glass_tap(g=1.):
    f=R.uniform(.94,1.06); return g*(modes([1850*f,2930*f,4310*f,6120*f],[.03,.022,.014,.008],[1,.7,.4,.25],.25)+.9*modes([210*f,340*f],[.03,.02],[1,.5],.25)+np.r_[noise(90)*.6,np.zeros(int(.25*SR)-90)])
for v in range(3):
    x=np.zeros(int(1.3*SR)); at=.02
    for i in range([3,2,4][v]): add(x,glass_tap(R.uniform(.7,1)),at); at+=[.26,.42,.12][v]*R.uniform(.92,1.08)
    save(f'tap_glass{v+1}',room(x,.35,.25),.7)
def squeak():
    n=int(1.9*SR); f=smooth(n,7,1100,1900)+np.linspace(0,500,n); stick=(np.sin(2*np.pi*np.cumsum(smooth(n,5,35,80))/SR)>-.2)*1.; x=np.sin(2*np.pi*np.cumsum(f)/SR+2*np.sin(2*np.pi*np.cumsum(f*2.01)/SR))
    return filt(x*(.3+.7*filt(stick,hi=300))*smooth(n,8,.2,1),700,7000)*env(n,.15,.4)
save('glass_squeak',room(squeak(),.4,.3),.5)
def knock(f0,d,crack): return modes([f0,f0*1.62,f0*2.37,f0*3.9],[d,d*.7,d*.45,d*.2],[1,.8,.5,.3],.6)+crack*np.r_[filt(noise(int(.012*SR)),400,5000)*2,np.zeros(int(.6*SR)-int(.012*SR))]
for v in range(2):
    x=np.zeros(int(2.4*SR))
    for t,g in zip([.02,[.62,.48][v],[1.24,1.35][v]],[1,.9,1]): add(x,knock(R.uniform(118,132),.07,.4),t,g)
    save(f'knock_soft{v+1}',room(x,.7,.45,2200),.8)
    x=np.zeros(int(2.*SR))
    for t in ([.02,.36,.68],[.02,.3])[v]:
        k=dist(knock(R.uniform(62,72),.13,1.1),3); add(x,k,t); rattle=filt(noise(int(.3*SR)),900,4200)*np.exp(-T(.3)/.06)*(np.sin(2*np.pi*31*T(.3))>.2); add(x,rattle,t+.02,.16)
    save(f'knock_hard{v+1}',room(x,.8,.5,1800),.95)
def step(f,d): return modes([f,f*1.9,f*3.1],[d,d*.6,d*.3],[1,.5,.25],.5)+np.r_[filt(noise(int(.06*SR))*np.exp(-T(.06)/.015),hi=900)*1.2,np.zeros(int(.5*SR)-int(.06*SR))]
def creak(dur,a,b):
    n=int(dur*SR); r=np.linspace(a,b,n)*smooth(n,14,.8,1.25); p=np.diff(np.floor(np.cumsum(r)/SR),prepend=0); return filt(fftconvolve(p,modes([410,770,1290,2150],[.012,.009,.006,.004],[1,.8,.6,.4],.08))[:n],200,4000)*env(n,.05,.15)
for v in range(3):
    x=np.zeros(int(1.*SR)); add(x,step(R.uniform(58,74),.06),.01); c=creak(R.uniform(.3,.55),R.uniform(38,60),R.uniform(70,130)); add(x,c/np.abs(c).max(),.1,.3*(v!=1)); save(f'roof_steps{v+1}',room(filt(x,hi=1700),.5,.4,1200),.85)
    x=np.zeros(int(.5*SR)); add(x,step(R.uniform(88,110),.03),.005,.8); g=filt(noise(int(.16*SR)),900,6000)*np.exp(-T(.16)/.04)*smooth(int(.16*SR),80,.1,1); add(x,g,.02,.5); save(f'footstep{v+1}',room(x,.25,.15),.6)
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
