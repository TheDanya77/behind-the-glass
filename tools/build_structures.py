"""Places of the story: buildings (NBT templates), where they generate, their chests, and the altar block.
Usage: python tools/build_structures.py ."""
import gzip,json,os,random,struct,sys
import numpy as np
from PIL import Image
ROOT=sys.argv[1]; A=ROOT+'/src/main/resources/assets/behindtheglass/'; D=ROOT+'/src/main/resources/data/behindtheglass/'; M='behindtheglass:'; m='minecraft:'
DATA_VERSION=3955 # 1.21.1

# ---------------------------------------------------------------- NBT
def name(s): b=s.encode(); return struct.pack('>H',len(b))+b
def tag(v):
    """(type id, bytes). int = Int, str = String, dict = Compound, list = List."""
    if isinstance(v,int): return 3,struct.pack('>i',v)
    if isinstance(v,str): return 8,name(v)
    if isinstance(v,dict): return 10,b''.join(bytes([tag(x)[0]])+name(k)+tag(x)[1] for k,x in v.items())+b'\0'
    parts=[tag(x) for x in v]; return 9,bytes([parts[0][0] if parts else 0])+struct.pack('>i',len(parts))+b''.join(p[1] for p in parts)

class Build:
    def __init__(s,seed): s.b={}; s.r=random.Random(seed)
    def set(s,x,y,z,block,nbt=None,**props): s.b[x,y,z]=(block if ':' in block else m+block,{k:str(v).lower() for k,v in props.items()},nbt)
    def fill(s,x0,y0,z0,x1,y1,z1,block,**props):
        for x in range(x0,x1+1):
            for y in range(y0,y1+1):
                for z in range(z0,z1+1): s.set(x,y,z,s.r.choice(block) if isinstance(block,(list,tuple)) else block,**props)
    def chest(s,x,y,z,table,facing='north'): s.set(x,y,z,'chest',{'id':m+'chest','LootTable':M+'chests/'+table},facing=facing,type='single',waterlogged=False)
    def bed(s,x,y,z,color,facing='south'):
        dx,dz=dict(south=(0,1),north=(0,-1),east=(1,0),west=(-1,0))[facing]
        for part,k in (('foot',0),('head',1)): s.set(x+dx*k,y,z+dz*k,color+'_bed',{'id':m+'bed'},facing=facing,part=part,occupied=False)
    def save(s,n,half=None):
        """half: the middle of the template is x 0, z 0, and it reaches this far. The game takes the height of the ground from the middle."""
        lo=[min(p[i] for p in s.b) for i in range(3)]; size=[max(p[i] for p in s.b)-lo[i]+1 for i in range(3)]; palette=[]; blocks=[]
        if half:
            assert all(abs(p[i])<=half for p in s.b for i in (0,2)); lo[0]=lo[2]=-half; size[0]=size[2]=2*half+1
        for (x,y,z),(block,props,nbt) in sorted(s.b.items(),key=lambda e:(e[0][1],e[0][2],e[0][0])):
            state={'Name':block,**({'Properties':props} if props else {})}
            if state not in palette: palette.append(state)
            blocks.append({'pos':[x-lo[0],y-lo[1],z-lo[2]],'state':palette.index(state),**({'nbt':nbt} if nbt else {})})
        root={'DataVersion':DATA_VERSION,'size':size,'palette':palette,'blocks':blocks,'entities':[]}
        path=D+f'structure/{n}.nbt'; os.makedirs(os.path.dirname(path),exist_ok=True)
        with open(path,'wb') as f: f.write(gzip.compress(b'\x0a\0\0'+tag(root)[1],mtime=0))

# ---------------------------------------------------------------- buildings. y 0 replaces the ground, the front is z 0
def hut(s,floor,base,wall,corner,roof):
    """One room, 5 x 5 inside, under a gable roof. The door is the caller's business."""
    s.fill(1,0,1,7,0,7,base); s.fill(2,0,2,6,0,6,floor)
    s.fill(1,1,1,7,3,7,wall); s.fill(1,1,1,7,1,7,base); s.fill(2,1,2,6,8,6,'air')
    for x in (1,7):
        for z in (1,7): s.fill(x,1,z,x,3,z,corner,axis='y')
    for i in range(4):
        y=4+i
        for x in range(9):
            s.set(x,y,i,roof+'_stairs',facing='south',half='bottom',shape='straight',waterlogged=False); s.set(x,y,8-i,roof+'_stairs',facing='north',half='bottom',shape='straight',waterlogged=False)
            for z in range(i+1,8-i): s.set(x,y,z,'air') if x in (0,8) or 1<x<7 else s.set(x,y,z,s.r.choice(wall))
    for x in range(9): s.set(x,8,4,roof+'_slab',type='bottom',waterlogged=False)

def pane(s,x,y,z): s.set(x,y,z,'glass_pane',north=True,south=True,east=False,west=False,waterlogged=False)

def brothers_house():
    s=Build(1); hut(s,'spruce_planks',['cobblestone','cobblestone','mossy_cobblestone'],['oak_planks']*7+['spruce_planks'],'stripped_oak_log','dark_oak')
    for half,y in (('lower',1),('upper',2)): s.set(4,y,1,'oak_door',facing='south',half=half,hinge='left',open=False,powered=False)
    s.set(4,0,0,'coarse_dirt'); s.fill(3,1,0,5,3,0,'air')
    # "My brother says the windows are too big." One of them is still whole.
    for y in (2,3):
        for z in (3,4): pane(s,1,y,z)
        for z in (3,4): s.set(7,y,z,'air')
    pane(s,7,2,4)
    s.bed(2,1,5,'red'); s.bed(6,1,5,'blue'); s.chest(4,1,6,'brothers_house')
    s.set(6,1,2,'oak_fence',north=False,south=False,east=False,west=False,waterlogged=False); s.set(6,2,2,'oak_pressure_plate',powered=False)
    s.set(2,1,2,'crafting_table'); s.set(3,1,6,'potted_dead_bush'); s.set(5,1,6,'bookshelf')
    for p in ((2,3,2),(6,4,6),(3,5,5)): s.set(*p,'cobweb')
    s.set(5,1,4,'black_carpet'); s.set(5,1,3,'black_carpet')
    s.save('brothers_house')

def neighbour_house():
    s=Build(2); hut(s,'oak_planks',['cobblestone','andesite','mossy_cobblestone'],['spruce_planks']*6+['stripped_spruce_wood'],'spruce_log','spruce')
    # The door did not hold. It lies outside, so whatever it was came from inside.
    s.fill(4,1,1,4,2,1,'air'); s.fill(2,1,-4,6,3,0,'air'); s.fill(2,0,-4,6,0,0,['grass_block','coarse_dirt','coarse_dirt','gravel'])
    s.set(4,0,0,'coarse_dirt')
    s.set(4,1,-1,'spruce_trapdoor',facing='north',half='bottom',open=False,powered=False,waterlogged=False); s.set(5,1,-3,'spruce_trapdoor',facing='east',half='bottom',open=False,powered=False,waterlogged=False)
    s.set(3,1,-2,'spruce_slab',type='bottom',waterlogged=False); s.set(2,1,0,'oak_button',face='floor',facing='east',powered=False)
    # He had pushed everything against it.
    s.set(3,1,2,'barrel',{'id':m+'barrel'},facing='east',open=True); s.set(5,1,2,'spruce_stairs',facing='west',half='top',shape='straight',waterlogged=False); s.set(5,1,3,'barrel',{'id':m+'barrel'},facing='south',open=True)
    for y in (2,3): pane(s,1,y,4); pane(s,7,y,4)
    s.bed(6,1,5,'yellow'); s.chest(2,1,6,'neighbour_house',facing='east'); s.set(2,1,5,'cauldron'); s.set(4,1,6,'furnace',{'id':m+'furnace'},facing='north',lit=False)
    # Scratches next to the door frame, on the inside.
    for x,y in ((3,2),(3,3),(5,3)): s.set(x,y,1,'stripped_spruce_wood',axis='y')
    for p in ((6,3,2),(2,4,3)): s.set(*p,'cobweb')
    s.save('neighbour_house')

def forest_camp():
    s=Build(3); s.fill(0,1,0,12,4,12,'air')
    for x in range(13):
        for z in range(13):
            d=((x-6)**2+(z-6)**2)**.5
            if d<6.3-s.r.random()*1.6: s.set(x,0,z,s.r.choice(['podzol','coarse_dirt','coarse_dirt','grass_block'] if d>2.2 else ['coarse_dirt','gravel']),**{})
    s.set(6,1,6,'campfire',{'id':m+'campfire'},facing='north',lit=False,signal_fire=False,waterlogged=False)
    for x,z,a in ((4,6,'z'),(8,6,'z'),(6,8,'x')): s.set(x,1,z,'oak_log',axis=a)
    for tx,tz in ((1,1),(7,8)):
        for z in range(tz,tz+4):
            for x,y in ((0,1),(1,2),(2,3),(3,2),(4,1)): s.set(tx+x,y,z,s.r.choice(['gray_wool','gray_wool','light_gray_wool']))
        s.bed(tx+1,1,tz+1,'white'); s.bed(tx+3,1,tz+1,'brown'); s.set(tx+2,0,tz+2,'coarse_dirt')
    s.chest(3,1,1,'forest_camp',facing='south'); s.set(9,1,11,'barrel',{'id':m+'barrel'},facing='up',open=False)
    # Something stood here every night and held on to the trees.
    for x,z,h in ((11,2,6),(1,10,5),(12,6,7),(5,12,5),(8,0,6)):
        for y in range(1,h+1): s.set(x,y,z,'stripped_spruce_log' if 2<=y<=4 else 'spruce_log',axis='y')
    s.save('forest_camp')

def eye_altar():
    """A bare hill with six holes: the feet of something that is no longer here. It is a hill so that the holes stay dry."""
    s=Build(4); G=3; c=15; around=[(x,z,((x-c)**2+(z-c)**2)**.5) for x in range(31) for z in range(31)]
    for x,z,d in around:
        for y,r in enumerate((15.2,13.7,12.3,10.8)):
            edge=r-s.r.random()*.9
            if d<edge: s.set(x,y,z,'dirt')
            if y and d<15.2 and d>=edge: s.set(x,y,z,'air')
        if d<13: s.fill(x,G+1,z,x,G+8,z,'air')
    for x,z,d in around: # The top of every column
        y=max((y for y in range(4) if s.b.get((x,y,z),('',))[0]==m+'dirt'),default=None)
        if y is None: continue
        if d<4.6: s.set(x,y,z,s.r.choice(['cobbled_deepslate','deepslate_tiles','cracked_deepslate_tiles','gravel']))
        elif d<11-s.r.random()*3: s.set(x,y,z,s.r.choice(['coarse_dirt','coarse_dirt','gravel','podzol']))
        else: s.set(x,y,z,s.r.choice(['grass_block','grass_block','grass_block','coarse_dirt']))
    for a in (38,90,142,-142,-90,-38):
        hx,hz=c-np.sin(np.radians(a))*8.2,c+np.cos(np.radians(a))*8.2
        for x,z,_ in around:
            d=((x-hx)**2+(z-hz)**2)**.5
            if d<1.7: s.set(x,0,z,'coarse_dirt'); s.fill(x,1,z,x,G,z,'air')
            elif d<2.6 and s.r.random()<.45: s.set(x,G+1,z,'coarse_dirt')
    for i in range(6):
        a=np.radians(i*60); x,z=round(c+np.sin(a)*5.4),round(c+np.cos(a)*5.4); h=(4,2,5,3,1,4)[i]
        s.set(x,G,z,'cobbled_deepslate')
        for y in range(h): s.set(x,G+1+y,z,'polished_basalt' if y<h-1 else 'chiseled_deepslate',**({'axis':'y'} if y<h-1 else {}))
    s.fill(c-1,G+1,c-1,c+1,G+1,c+1,['deepslate_tiles','cracked_deepslate_tiles','polished_deepslate'])
    for d,f in (((0,-2),'south'),((0,2),'north'),((2,0),'west'),((-2,0),'east')): s.set(c+d[0],G+1,c+d[1],'deepslate_tile_stairs',facing=f,half='bottom',shape='straight',waterlogged=False)
    s.set(c,G+2,c,M+'eye_altar',eye=False)
    for x,z,n in ((c-1,c-1,3),(c+1,c+1,2),(c+1,c-1,1)): s.set(x,G+2,z,'black_candle',candles=n,lit=False,waterlogged=False)
    s.chest(c-3,G+1,c+2,'eye_altar',facing='east')
    s.save('eye_altar')
MINE_DEPTH=26 # Layers below the grass
def closed_mine():
    """A shed over a stair, a level with a loop to get away in, and a second one below it. The Listener has to get everywhere on foot."""
    s=Build(5); r=s.r; air=set(); ramps={}
    def dig(x0,y0,z0,x1,y1,z1):
        for x in range(min(x0,x1),max(x0,x1)+1):
            for y in range(y0,y1+1):
                for z in range(min(z0,z1),max(z0,z1)+1): air.add((x,y,z))
    def stair(xs,y,z,up): # up: the side where it goes up
        for x in xs: ramps[x,y,z]=up
        dig(xs[0],y+1,z,xs[-1],y+4,z)
    A,B=-13,-24 # Floors of the two levels
    for i in range(6): stair((-1,0),-i,2+i,'north')
    dig(-1,-5,8,3,-2,10)
    for i in range(6): stair((2,3),-7-i,7-i,'south')
    dig(-20,A+1,-1,20,A+3,1)                                                   # Main tunnel of the upper level
    dig(-12,A+1,-18,-10,A+3,-2); dig(-12,A+1,-18,10,A+3,-16); dig(8,A+1,-18,10,A+3,-2)   # The loop behind it
    dig(-20,A+1,2,-18,A+3,15); dig(-22,A+1,16,-16,A+4,22)                      # Store
    for i in range(10): stair((18,19,20),A-1-i,3+i,'north')
    dig(18,A+1,2,20,A+3,2); dig(-10,B+1,13,20,B+3,15)                          # Main tunnel of the lower level
    dig(14,B+1,16,16,B+3,25); dig(-9,B+1,23,16,B+3,25); dig(-9,B+1,16,-7,B+3,22)
    dig(-24,B+1,8,-11,B+6,21)                                                  # The heart
    # A shell around everything, so that no cave, water or lava comes in. Whatever is further away stays as it was
    rock=lambda y: r.choice(['stone']*6+['andesite','cobblestone'] if y>B+5 else ['stone']*3+['tuff','cobbled_deepslate','andesite'])
    for x,y,z in air:
        for dx in (-1,0,1):
            for dy in (-1,0,1):
                for dz in (-1,0,1):
                    p=(x+dx,y+dy,z+dz)
                    if p not in air and p not in s.b and p[1]<0: s.set(*p,rock(p[1]) if p[1]<-3 else 'dirt')
    # The yard
    for x in range(-7,7):
        for z in range(-6,12):
            d=((x+.5)**2+((z-3)*.9)**2)**.5
            if d>6.8-r.random(): continue
            for y in range(-4,1):
                if (x,y,z) not in air: s.set(x,y,z,'dirt' if y<0 else r.choice(['grass_block','coarse_dirt','coarse_dirt','cobblestone']))
            for y in range(1,7): s.set(x,y,z,'air')
    for p in air: s.set(*p,'air')
    for (x,y,z),up in ramps.items(): s.set(x,y,z,r.choice(['cobblestone_stairs','cobblestone_stairs','mossy_cobblestone_stairs']) if y>A else 'cobbled_deepslate_stairs',facing=up,half='bottom',shape='straight',waterlogged=False)
    # The shed
    for x in range(-3,3):
        for z in range(0,9):
            edge=x in (-3,2) or z in (0,8)
            if edge:
                for y in (1,2,3): s.set(x,y,z,r.choice(['spruce_planks']*5+['dark_oak_planks']))
            if (x,0,z) not in air and (x,0,z) not in ramps: s.set(x,0,z,'coarse_dirt' if not edge else 'cobblestone')
            s.set(x,4,z,'dark_oak_slab',type='bottom',waterlogged=False)
    for x,z in ((-3,0),(2,0),(-3,8),(2,8)): s.fill(x,1,z,x,3,z,'spruce_log',axis='y')
    for x in range(-4,4): s.set(x,4,-1,'dark_oak_slab',type='bottom',waterlogged=False)
    # Nailed shut, from the outside
    s.fill(-1,1,0,0,2,0,'air')
    for x,y,b in ((-1,1,'oak'),(0,1,'spruce'),(-1,2,'spruce'),(0,2,'oak')): s.set(x,y,-1,b+'_trapdoor',facing='north',half='bottom',open=True,powered=False,waterlogged=False)
    s.fill(-1,1,0,0,1,0,'oak_planks'); s.set(-1,2,0,'cobweb')
    text=[json.dumps({'translate':f'sign.behindtheglass.mine.{i}'}) for i in range(1,5)]
    s.set(2,1,-2,'oak_sign',{'id':m+'sign','front_text':{'messages':text}},rotation=8,waterlogged=False)
    s.set(-3,1,-2,'barrel',{'id':m+'barrel'},facing='up',open=False); s.set(-4,1,-1,'cobweb')
    # Timber, narrow enough to be uneasy
    def frame(x,y,z,along):
        for k in (-1,1):
            q=(x,z+k) if along=='x' else (x+k,z)
            for h in (1,2): s.set(q[0],y+h,q[1],'oak_fence',north=False,south=False,east=False,west=False,waterlogged=False)
        for k in (-1,0,1):
            q=(x,z+k) if along=='x' else (x+k,z); s.set(q[0],y+3,q[1],'oak_log' if k else 'oak_planks',**({'axis':'z' if along=='x' else 'x'} if k else {}))
    frames=[(x,A,0,'x') for x in (-17,-7,-2,6,13)]+[(x,A,-17,'x') for x in (-6,0,5)]+[(-11,A,z,'z') for z in (-6,-12)]+[(9,A,z,'z') for z in (-5,-13)]+[(-19,A,z,'z') for z in (5,11)]
    frames+=[(x,B,14,'x') for x in (12,5,-1,-6)]+[(x,B,24,'x') for x in (9,3,-4)]+[(15,B,19,'z'),(-8,B,19,'z')]
    for f in frames: frame(*f)
    taken={(f[0]+(k if f[3]=='z' else 0),f[1]+1,f[2]+(k if f[3]=='x' else 0)) for f in frames for k in (-1,0,1)}
    # Old boards that give way, each next to a bell. Everybody steps on them, the Listener too
    for x,y,z,bx,bz,f in ((-14,A,0,-14,1,'east'),(9,A,-9,10,-9,'north'),(1,A,-17,1,-18,'east'),(15,A,0,15,-1,'east'),(9,B,14,9,15,'east'),(-8,B,17,-7,17,'north'),(-9,B,14,-9,13,'east')):
        s.set(x,y+1,z,'oak_pressure_plate',powered=False); s.set(bx,y+1,bz,'bell',{'id':m+'bell'},attachment='floor',facing=f,powered=False); taken|={(x,y+1,z),(bx,y+1,bz)}
    # Rails with gaps. Somebody laid carpets over the worst places
    def line(xs,y,zs,shape):
        for x in xs:
            for z in zs:
                if (x,y+1,z) in taken or r.random()<.38: continue
                if r.random()<.16: s.set(x,y+1,z,r.choice(['gray_carpet','brown_carpet']))
                else: s.set(x,y+1,z,'rail',shape=shape,waterlogged=False)
    line(range(-20,18),A,[0],'east_west'); line([-11],A,range(-15,-1),'north_south'); line([9],A,range(-15,-1),'north_south')
    line(range(-6,18),B,[14],'east_west'); line(range(-6,14),B,[24],'east_west')
    for x,y,z in air:
        if y in (A+3,B+3) and (x,y,z) in s.b and s.b[x,y,z][0]==m+'air' and (x,y+1,z) not in air and r.random()<.035: s.set(x,y,z,'cobweb')
    # Store: what they left behind when they ran
    s.chest(-21,A+1,21,'closed_mine_store',facing='east'); s.set(-17,A+1,21,'barrel',{'id':m+'barrel'},facing='up',open=False); s.set(-16,A+1,21,'barrel',{'id':m+'barrel'},facing='up',open=False)
    s.set(-16,A+2,21,'barrel',{'id':m+'barrel'},facing='west',open=True); s.set(-22,A+1,17,'crafting_table'); s.set(-20,A+1,18,'gray_carpet'); s.set(-19,A+1,18,'gray_carpet'); s.set(-16,A+1,17,'coal_block')
    # The heart: pillars and rubble to walk around, and at the far end a bed of blankets
    for x,z in ((-15,11),(-20,11),(-15,18),(-20,18)): s.fill(x,B+1,z,x,B+6,z,'stripped_oak_log',axis='y')
    for x,z,h in ((-17,14,2),(-18,15,1),(-17,15,1),(-13,20,2),(-14,20,1),(-23,9,2),(-22,9,1),(-13,9,1),(-21,15,1)):
        s.fill(x,B+1,z,x,B+h,z,['cobbled_deepslate','cobblestone','tuff'])
    for x,z,c in ((-23,14,'red'),(-23,15,'red'),(-22,14,'blue'),(-22,13,'blue'),(-23,13,'gray'),(-22,16,'gray')): s.set(x,B+1,z,c+'_carpet')
    s.chest(-24,B+1,14,'closed_mine',facing='east'); s.set(-24,B+1,13,'black_candle',candles=3,lit=False,waterlogged=False); s.set(-24,B+1,16,'bone_block',axis='x')
    # The map marks the place of this block, so it has to be the entrance and not a corner of the tunnels
    s.set(0,0,0,'jigsaw',{'id':m+'jigsaw','name':M+'middle','target':m+'empty','pool':m+'empty','joint':'rollable','final_state':m+'cobblestone'},orientation='up_north')
    low=min(p[1] for p in s.b); assert low>=-MINE_DEPTH,low
    s.set(-24,-MINE_DEPTH,14,'stone') # Fixes the depth of the lowest layer
    s.save('closed_mine',27)
for f in (brothers_house,neighbour_house,forest_camp,eye_altar,closed_mine): f()

# ---------------------------------------------------------------- where they generate
def write(p,o):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w',encoding='utf-8',newline='\n').write(json.dumps(o,indent=2)+'\n')
WOODS=['#minecraft:is_forest','#minecraft:is_taiga']; OPEN=WOODS+[m+b for b in ('plains','sunflower_plains','meadow','snowy_plains','savanna')]
# name, biomes, spacing, separation (in chunks), salt, terrain
for n,biomes,spacing,separation,salt,terrain in (('brothers_house',OPEN,28,12,781204331,'beard_thin'),('neighbour_house',OPEN,32,14,781204332,'beard_thin'),
        ('forest_camp',WOODS,26,10,781204333,'beard_thin'),('eye_altar',OPEN,40,18,781204334,'beard_thin'),('closed_mine',OPEN,38,16,781204335,'none')):
    mine=n=='closed_mine'
    write(D+f'tags/worldgen/biome/has_structure/{n}.json',{'values':biomes})
    write(D+f'tags/worldgen/structure/{n}.json',{'values':[M+n]})
    write(D+f'worldgen/template_pool/{n}.json',{'fallback':m+'empty','elements':[{'weight':1,'element':{'element_type':m+'single_pool_element','location':M+n,'processors':m+'empty','projection':'rigid'}}]})
    write(D+f'worldgen/structure/{n}.json',{'type':m+'jigsaw','biomes':f'#{M}has_structure/{n}','step':'underground_structures' if mine else 'surface_structures',
        # Nothing else lives in the mine, so every sound in it means something
        'spawn_overrides':{'monster':{'bounding_box':'full','spawns':[]}} if mine else {},'terrain_adaptation':terrain,'start_pool':M+n,'size':1,
        'start_height':{'absolute':-MINE_DEPTH if mine else 0},'project_start_to_heightmap':'WORLD_SURFACE_WG','max_distance_from_center':80,'use_expansion_hack':False,
        **({'start_jigsaw_name':M+'middle','liquid_settings':'ignore_waterlogging'} if mine else {})})
    write(D+f'worldgen/structure_set/{n}.json',{'structures':[{'structure':M+n,'weight':1}],'placement':{'type':m+'random_spread','spacing':spacing,'separation':separation,'salt':salt}})

# ---------------------------------------------------------------- chests. Every place leads to the next one
def item(i,lo=1,hi=1,weight=1,functions=()):
    f=list(functions)+([{'function':m+'set_count','count':{'type':m+'uniform','min':lo,'max':hi}}] if hi>1 else []); return {'type':m+'item','name':i,'weight':weight,**({'functions':f} if f else {})}
def one(e): return {'rolls':1,'entries':[e]}
def map_to(n): return one(item(m+'map',functions=[{'function':m+'exploration_map','destination':M+n,'decoration':m+'red_x','zoom':2,'search_radius':50,'skip_existing_chunks':False},{'function':m+'set_name','name':{'translate':f'filled_map.behindtheglass.{n}'},'target':'item_name'}]))
def some(lo,hi,*e): return {'rolls':{'type':m+'uniform','min':lo,'max':hi},'entries':list(e)}
FOOD=[item(m+'bread',1,3,6),item(m+'coal',2,6,6),item(m+'torch',3,9,6),item(m+'iron_ingot',1,3,4),item(m+'string',1,4,4)]; P=M+'torn_page'; G=M+'night_glass'
for n,pools in dict(brothers_house=[one(item(M+'diary_1')),map_to('neighbour_house'),one(item(P)),some(3,6,*FOOD,item(m+'glass_pane',1,4,4),item(m+'feather',1,2,3))],
        neighbour_house=[one(item(M+'diary_2')),map_to('forest_camp'),one(item(P)),some(3,6,*FOOD,item(m+'iron_axe',weight=2),item(m+'oak_door',weight=3))],
        forest_camp=[one(item(M+'diary_3')),map_to('eye_altar'),one(item(G,1,2)),some(3,6,*FOOD,item(m+'arrow',3,9,5),item(m+'amethyst_shard',1,3,3))],
        eye_altar=[one(item(M+'diary_4')),map_to('closed_mine'),one(item(M+'glass_eye')),one(item(G,1,3)),some(2,4,item(m+'bone',2,5,5),item(m+'ender_pearl',1,2,3),item(m+'gold_ingot',1,3,3),item(P,weight=3))],
        # Wool to walk on and snowballs to throw: both help against something that only hears
        closed_mine_store=[one(item(m+'snowball',4,8)),one(item(m+'gray_wool',6,12)),some(3,5,*FOOD,item(m+'iron_pickaxe',weight=2),item(m+'gunpowder',1,3,2))],
        closed_mine=[one(item(M+'diary_5')),one(item(G,2,4)),one(item(P,1,2)),some(2,4,item(m+'diamond',1,3,3),item(m+'gold_ingot',2,5,4),item(m+'amethyst_shard',2,5,3),item(m+'totem_of_undying',weight=1))]).items():
    write(D+f'loot_table/chests/{n}.json',{'type':m+'chest','pools':pools,'random_sequence':M+'chests/'+n})

# ---------------------------------------------------------------- the altar block
N=32; rng=np.random.default_rng(417)
def C(h): return np.array([int(h[i:i+2],16) for i in (0,2,4)],float)
def stone(dark=1.):
    im=np.zeros((N,N,4)); big=np.kron(rng.normal(0,7,(8,8)),np.ones((4,4))); im[...,:3]=(C('3a3a42')+big[...,None]+rng.normal(0,5,(N,N,1)))*dark; im[...,3]=255; return im
def texture(n,im): p=A+f'textures/block/{n}.png'; os.makedirs(os.path.dirname(p),exist_ok=True); Image.fromarray(np.clip(im,0,255).astype('uint8'),'RGBA').save(p)
Y,X=np.mgrid[0:N,0:N]+.5
side=stone(); side[(Y%10<1)|((X+(Y//10%2)*8)%16<1),:3]*=.55
for x in (6,13,20,27): # Dried trails that ran down from the edge
    l=rng.integers(8,26); w=(abs(X-x-np.sin(Y*.4))<.9)&(Y<l); side[w,:3]=C('4a0e10')
top=stone(.95); r=((X-16)**2+(Y-16)**2)**.5; a=np.arctan2(Y-16,X-16)
ring=(abs(r-13)<.8)|(abs(r-10)<.6); top[ring,:3]=C('18181c'); ray=(r>10)&(r<13)&(abs((a*6/np.pi)%1-.5)<.12); top[ray,:3]=C('6a1414'); top[r<6,:3]*=.35
eye=np.zeros((N,N,4)); eye[...,3]=255; eye[...,:3]=C('d8d2c0')+rng.normal(0,6,(N,N,1))
for k in range(14): t=k/14*2*np.pi; eye[(abs(np.sin(a-t))*r<.6)&(np.cos(a-t)>0)&(r>9),:3]=C('a83028')
eye[r<9,:3]=C('e0a030')*(.65+.35*(np.sin(a[r<9]*17)*.5+.5))[:,None]; eye[(abs(X-16)<2.2-abs(Y-16)*.24)&(r<9),:3]=C('0a0808'); eye[((X-12)**2+(Y-11)**2)<3,:3]=C('ffffff')
texture('eye_altar_side',side); texture('eye_altar_top',top); texture('eye_altar_eye',eye)
def box(f,t,tex,**faces): return {'from':f,'to':t,'faces':{d:{'texture':faces.get(d,tex),'uv':[0,0,16,16] if tex=='#eye' else ([f[0],f[2],t[0],t[2]] if d in ('up','down') else [f[0],16-t[1],t[0],16-f[1]])} for d in ('north','south','east','west','up','down')}}
def claw(x,z): # Four stone fingers around the bowl
    return [box([x,11,z],[x+2,17,z+2],'#side'),box([x+(1 if x<8 else -1),16,z+(1 if z<8 else -1)],[x+(3 if x<8 else 1),19,z+(3 if z<8 else 1)],'#side')]
base=[box([1,0,1],[15,3,15],'#side',up='#top'),box([4,3,4],[12,9,12],'#side'),box([2,9,2],[14,12,14],'#side',up='#top')]+[b for x in (1,13) for z in (1,13) for b in claw(x,z)]
T={'side':M+'block/eye_altar_side','top':M+'block/eye_altar_top','eye':M+'block/eye_altar_eye','particle':M+'block/eye_altar_side'}
write(A+'models/block/eye_altar.json',{'parent':m+'block/block','textures':T,'elements':base})
write(A+'models/block/eye_altar_eye.json',{'parent':m+'block/block','textures':T,'elements':base+[box([4.5,12.5,4.5],[11.5,19.5,11.5],'#eye')]})
write(A+'models/item/eye_altar.json',{'parent':M+'block/eye_altar'})
write(A+'blockstates/eye_altar.json',{'variants':{'eye=false':{'model':M+'block/eye_altar'},'eye=true':{'model':M+'block/eye_altar_eye'}}})
write(D+'loot_table/blocks/eye_altar.json',{'type':m+'block','pools':[{'rolls':1,'entries':[{'type':m+'item','name':M+'eye_altar'}],'conditions':[{'condition':m+'survives_explosion'}]}]})

# ---------------------------------------------------------------- the Glass Ward: three panes of Night Glass around a light
metal=np.zeros((N,N,4)); metal[...,3]=255; metal[...,:3]=C('2b2a30')+rng.normal(0,5,(N,N,1))+np.kron(rng.normal(0,4,(8,8)),np.ones((4,4)))[...,None]
metal[(X%16<1.2)|(Y%16<1.2),:3]*=1.55; metal[((X%16-8)**2+(Y%16-8)**2)<3,:3]=C('8a6a3a')
glass=np.zeros((N,N,4)); shine=np.clip(1-abs((X+Y)-26)/7,0,1)+.6*np.clip(1-abs((X+Y)-44)/4,0,1)
glass[...,:3]=C('1c2f6e')+shine[...,None]*C('6f8fe0')*.8+rng.normal(0,5,(N,N,1)); glass[...,3]=255
edge=(X<2)|(X>N-2)|(Y<2)|(Y>N-2); glass[edge,:3]=C('93aef2')
light=np.zeros((N,N,4)); light[...,3]=255; light[...,:3]=C('fff0b8')*(1-.35*np.clip(r/20,0,1))[...,None]; light[(abs(X-16)<2)&(abs(Y-16)<11),:3]=C('201408')
unlit=light.copy(); unlit[...,:3]=unlit[...,:3]*.22
for k,im in (('metal',metal),('glass',glass),('light',light),('unlit',unlit)): texture('glass_ward_'+k,im)
def full(b): # The whole texture on every face, however small that is
    for f in b['faces'].values(): f['uv']=[0,0,16,16]
    return b
frame=[box([2,0,2],[14,2,14],'#metal'),box([4,2,4],[12,3,12],'#metal'),box([5,14,5],[11,16,11],'#metal'),box([7,3,7],[9,5,9],'#metal'),box([7,12,7],[9,14,9],'#metal')]+[box([x,2,z],[x+1,15,z+1],'#metal') for x in (3,12) for z in (3,12)]+[box([3,14,3],[13,15,13],'#metal')]
panes=[[4,3.5,12.2],[12,13.5,12.7]],[[3.3,3.5,4],[3.8,13.5,12]],[[12.2,3.5,4],[12.7,13.5,12]]
def stump(f,t): return full(box(f,[t[0],f[1]+1.5,t[2]],'#glass')) # What is left of a broken pane
for c in range(4):
    e=frame+[full(box([6,5,6],[10,12,10],'#light'))]+[full(box(f,t,'#glass')) if i<c else stump(f,t) for i,(f,t) in enumerate(panes)]
    write(A+f'models/block/glass_ward_{c}.json',{'parent':m+'block/block','textures':{'metal':M+'block/glass_ward_metal','glass':M+'block/glass_ward_glass','light':M+'block/glass_ward_'+('light' if c else 'unlit'),'particle':M+'block/glass_ward_metal'},'elements':e})
write(A+'models/item/glass_ward.json',{'parent':M+'block/glass_ward_3'})
write(A+'blockstates/glass_ward.json',{'variants':{f'charges={c}':{'model':M+f'block/glass_ward_{c}'} for c in range(4)}})
# A cracked one stays cracked when it is moved.
write(D+'loot_table/blocks/glass_ward.json',{'type':m+'block','pools':[{'rolls':1,'entries':[{'type':m+'item','name':M+'glass_ward','functions':[{'function':m+'copy_state','block':M+'glass_ward','properties':['charges']}]}],'conditions':[{'condition':m+'survives_explosion'}]}]})
write(D+'recipe/glass_ward.json',{'type':m+'crafting_shaped','category':'misc','pattern':[' G ','GLG','III'],'key':{'G':{'item':G},'L':{'item':m+'lantern'},'I':{'item':m+'iron_ingot'}},'result':{'id':M+'glass_ward','count':1}})
write(D+'advancement/recipes/glass_ward.json',{'parent':m+'recipes/root','criteria':{'has_item':{'trigger':m+'inventory_changed','conditions':{'items':[{'items':G}]}},'has_recipe':{'trigger':m+'recipe_unlocked','conditions':{'recipe':M+'glass_ward'}}},'requirements':[['has_item','has_recipe']],'rewards':{'recipes':[M+'glass_ward']}})
write(D+'../minecraft/tags/block/mineable/pickaxe.json',{'values':[M+'eye_altar',M+'glass_ward']})
