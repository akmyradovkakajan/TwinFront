# Original articulated miniatures for Lords Of Kings. No imported third-party assets.
import bpy, math, sys, os, time
from mathutils import Vector, Matrix
from math import sin, cos, pi
from collections import defaultdict

ROOT=os.environ.get("LOK_ART_ROOT",os.path.dirname(os.path.abspath(__file__)))
C=320;N=10
COLORS={
'skin':(.69,.38,.22),'skin2':(.53,.27,.15),'hair':(.075,.037,.022),'white':(.82,.77,.59),'linen':(.59,.46,.28),
'ottomanRed':(.47,.052,.026),'redHi':(.72,.12,.055),'ottomanDark':(.20,.025,.017),
'blue':(.045,.15,.34),'blueHi':(.11,.28,.48),'blueDark':(.028,.057,.13),'purple':(.20,.048,.20),
'gold':(.66,.40,.115),'goldHi':(.94,.68,.23),'bronze':(.36,.29,.14),'iron':(.25,.30,.34),
'steel':(.57,.62,.64),'steelDark':(.12,.15,.18),'black':(.055,.055,.045),'wood':(.26,.12,.045),
'woodHi':(.45,.23,.075),'leather':(.16,.072,.035),'boot':(.10,.066,.038),'rope':(.57,.43,.23),
'brown':(.29,.115,.05),'horseHi':(.43,.19,.08),'mane':(.079,.036,.018),'horn':(.72,.61,.40),
'green':(.20,.30,.12),'ash':(.15,.15,.13)}
def make_template(typ):
    # Fixed low-poly template geometry; all poses share identical topology.
    if typ=='sphere':bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=10,radius=1)
    elif typ=='box':bpy.ops.mesh.primitive_cube_add(size=2)
    elif typ=='roundbox':
        bpy.ops.mesh.primitive_cube_add(size=2)
        ob=bpy.context.object;mod=ob.modifiers.new('Bevel','BEVEL');mod.width=.14;mod.segments=2
        bpy.ops.object.modifier_apply(modifier=mod.name)
    elif typ=='cyl':bpy.ops.mesh.primitive_cylinder_add(vertices=16,radius=1,depth=2)
    elif typ=='cone':bpy.ops.mesh.primitive_cone_add(vertices=16,radius1=1,radius2=.10,depth=2)
    elif typ=='taper':bpy.ops.mesh.primitive_cone_add(vertices=16,radius1=1,radius2=.65,depth=2)
    elif typ=='torus':bpy.ops.mesh.primitive_torus_add(major_segments=24,minor_segments=8,major_radius=1,minor_radius=.12)
    else:raise ValueError(typ)
    o=bpy.context.object
    verts=[v.co.copy() for v in o.data.vertices];faces=[tuple(p.vertices) for p in o.data.polygons]
    sm=[typ in ('sphere','torus') or (typ in ('cyl','cone','taper') and len(p.vertices)==4) for p in o.data.polygons]
    bpy.data.objects.remove(o,do_unlink=True)
    return verts,faces,sm

bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
T={k:make_template(k) for k in ('sphere','box','roundbox','cyl','cone','taper','torus')}
M={}
for name,rgb in COLORS.items():
    mat=bpy.data.materials.new(name);mat.diffuse_color=(*rgb,1);M[name]=mat
class Batch:
    def __init__(self):self.data=defaultdict(lambda:[[],[],[]])
    def add(self,typ,mat,matrix):
        tv,tf,ts=T[typ];v,f,s=self.data[mat];off=len(v)
        v.extend(tuple(matrix@p) for p in tv);f.extend(tuple(off+i for i in face) for face in tf);s.extend(ts)
    def finish(self):
        objs=[]
        for mat,(v,f,s) in self.data.items():
            mesh=bpy.data.meshes.new('mesh_'+mat);mesh.from_pydata(v,[],f);mesh.update()
            for poly,smooth in zip(mesh.polygons,s):poly.use_smooth=smooth
            mesh.materials.append(M[mat]);ob=bpy.data.objects.new('pose_'+mat,mesh);bpy.context.collection.objects.link(ob);objs.append(ob)
        return objs
def trans(p):return Matrix.Translation(Vector(p))
def scale(x,y,z):return Matrix.Diagonal((x,y,z,1))
def rx(a):return Matrix.Rotation(a,4,'X')
def ry(a):return Matrix.Rotation(a,4,'Y')
def rz(a):return Matrix.Rotation(a,4,'Z')
class Figure:
    def __init__(self,batch,matrix):self.b=batch;self.m=matrix
    def sub(self,m):return Figure(self.b,self.m@m)
    def shape(self,kind,mat,p,s, rot=None):
        self.b.add(kind,mat,self.m@trans(p)@(rot or Matrix.Identity(4))@scale(*s))
    def ball(self,mat,p,s):self.shape('sphere',mat,p,s)
    def box(self,mat,p,s,rot=None):self.shape('roundbox',mat,p,s,rot)
    def cyl(self,mat,a,b,r,kind='cyl',rxy=None):
        a,b=Vector(a),Vector(b);d=b-a
        if d.length<.001:return
        q=d.to_track_quat('Z','Y').to_matrix().to_4x4()
        self.shape(kind,mat,(a+b)/2,(*(rxy or (r,r)),d.length/2),q)
    def ring(self,mat,p,rad,depth=.12,rot=None):
        self.shape('torus',mat,p,(rad,rad,rad*depth/.12),rot)
    def line(self,mat,pts,r):
        for a,b in zip(pts,pts[1:]):self.cyl(mat,a,b,r)
    def plate(self,mat,p,s,rot=None):self.box(mat,p,s,rot)

def sword(g,hand,vec,variant='curved'):
    h=Vector(hand);d=Vector(vec).normalized()
    p=h+d*.12
    # guard transverse to blade in hand plane
    q=d.cross(Vector((1,0,0)))
    if q.length<.1:q=d.cross(Vector((0,1,0)))
    q.normalize();g.cyl('gold',p-q*.13,p+q*.13,.038)
    g.cyl('leather',h-d*.10,p,.038);g.ball('gold',h-d*.11,(.052,.052,.052))
    if variant=='curved':
        tips=[p,p+d*.30,p+d*.61+Vector((.025,0,.015)),p+d*.95+Vector((.13,0,.085))]
        for a,b in zip(tips,tips[1:]):g.cyl('steel',a,b,.04,kind='taper',rxy=(.059,.025))
    else:
        g.cyl('steel',p,p+d*.89,.045,kind='taper',rxy=(.055,.023));g.cyl('steel',p+d*.89,p+d*1.0,.035,kind='cone',rxy=(.035,.020))

def bow(g,hand,draw,shoot=False):
    x,y,z=hand
    pts=[(x,y-.22,z+.43),(x,y+.02,z+.32),(x,y+.10,z),(x,y+.02,z-.32),(x,y-.22,z-.43)]
    g.line('woodHi',pts,.030);g.cyl('leather',(x,y+.10,z-.09),(x,y+.10,z+.09),.04)
    string=(x,y-.22-.37*draw,z)
    g.line('rope',[pts[0],string,pts[-1]],.009)
    if draw>.12 and not shoot:g.cyl('woodHi',string,(x,y+.46,z),.012);g.cyl('steel',(x,y+.46,z),(x,y+.54,z),.032,kind='cone')

def shield(g,hand,byz):
    x,y,z=hand
    g.shape('sphere','wood',(x,y+.07,z),(.32,.095,.42))
    g.shape('sphere','blue' if byz else 'redHi',(x,y+.13,z),(.29,.065,.39))
    g.ring('gold',(x,y+.155,z),.278,.15,rx(pi/2)@scale(1,1.34,1))
    g.ball('gold',(x,y+.195,z),(.062,.035,.062))
    if byz:
        g.box('goldHi',(x,y+.186,z),(.034,.016,.27))
        g.box('goldHi',(x,y+.186,z+.075),(.18,.016,.029))
    else:
        for a in range(8):g.ball('gold',(x+.22*cos(a*pi/4),y+.17,z+.30*sin(a*pi/4)),(.03,.02,.03))

def person(g,faction,typ,mode,i,mounted=False,crew=False):
    byz=faction=='byzantine';royal=typ in ('sultan','emperor')
    armor=typ not in ('worker','crew')
    robe=('purple' if royal else 'blue') if byz else ('ottomanDark' if royal else 'ottomanRed')
    accent='blueHi' if byz else 'redHi'
    if typ in ('worker','crew'):robe='linen' if byz else 'white'
    legmat='blueDark' if byz else 'ottomanDark'
    if mode=='death':
        t=i/7;fall=min(1,t*1.22);g=g.sub(trans((0,-.92*fall,.07+sin(fall*pi/2)*.19))@rx(-fall*pi*.5)@ry(fall*.19))
    phase=2*pi*i/8
    gait=mode=='walk'
    step=sin(phase)*.30 if gait else 0
    lift=(1-cos(phase*2))*.035 if gait else 0
    body=g.sub(trans((0,0,lift)))
    # lower silhouette: articulated thighs, shins, boots; mounted legs are bent around horse.
    for side in (-1,1):
        x=side*(.15 if not mounted else .31)
        if mounted:
            hip=(side*.19,0,.94);knee=(side*.37,.14,.54);ankle=(side*.40,-.08,.27)
        else:
            footy=side*step;hip=(x,0,.96);knee=(x,footy*.52+.075,.53)
            ankle=(x,footy,.15+(.12*max(0,side*cos(phase)) if gait else 0))
        body.cyl(legmat,hip,knee,.115,'taper')
        body.ball(legmat,knee,(.115,.105,.105))
        body.cyl('boot',knee,ankle,.084,'taper')
        body.ball('boot',(ankle[0],ankle[1]+.068,ankle[2]-.065),(.108,.166,.098))
        if armor:body.plate('steelDark',(knee[0],knee[1]+.072,knee[2]),(.087,.034,.09))
    # torso, tunic hem and shoulder silhouette
    torso=body.sub(trans((0,0,.96+(.025*(1-cos(phase)) if mode=="idle" else 0)))@rz(.12*sin(phase) if gait else .065*sin(phase) if mode=="idle" else 0)@rx(.025*sin(phase) if mode=="idle" else 0))
    torso.shape('taper',robe,(0,0,.14),(.315,.222,.36))
    torso.ball(robe,(0,0,.59),(.32,.205,.39))
    torso.box('leather',(0,0,.15),(.324,.224,.065));torso.box('gold',(0,.24,.15),(.077,.025,.063))
    torso.box(accent,(0,.228,.36),(.06,.028,.19))
    # Abdominal cloth folds and hemming
    for j in range(5):
        x=(j-2)*.105
        torso.cyl(accent if royal else robe,(x,.185,-.15),(x*.89,.215,.11),.020)
    if armor:
        metal='gold' if royal else ('iron' if byz else 'bronze')
        # Individually modeled lamellar rows wrapping across front and side/back
        for z in (.25,.38,.51,.64):
            for k in range(7):
                angle=(k-3)*pi/5.7
                x=.278*sin(angle);y=.205*cos(angle)
                torso.box(metal,(x,y,z),(.051,.031,.058),rz(-angle))
                if k%2==0:torso.ball('gold' if royal else 'steel',(x,y+.028*cos(angle),z+.025),(.012,.012,.012))
        for z in (.33,.52,.69):
            for k in range(5):
                angle=(k-2)*pi/5.0
                torso.box(metal,(.27*sin(angle),-.185*cos(angle),z),(.063,.024,.071),rz(angle))
        torso.ball(metal,(0,.15,.77),(.22,.081,.11))
    else:
        torso.cyl(accent,(-.25,.21,.10),(.22,.21,.28),.055)
        torso.cyl('leather',(-.23,.16,.72),(.20,.21,.17),.033)
    # Royal cape with panel folds; shoulder brooch; armored soldiers' short cloak
    if royal or (byz and typ=='swordsman'):
        cape='purple' if royal and byz else 'blueDark' if byz else 'ottomanRed'
        for j in range(7):
            x=(j-3)*.075
            torso.cyl(cape,(x,-.18,.77),(x*1.33,-.30-.045*cos(j),-.22 if royal else .06),.058)
        torso.ball('gold',(0,.205,.72),(.083,.035,.083))
    # Neck, face and real visible rear of head
    torso.cyl('skin2',(0,0,.84),(0,0,1.0),.09)
    torso.ball('skin',(0,.008,1.13),(.161,.143,.197))
    torso.ball('skin2',(0,.131,1.085),(.125,.056,.087))
    torso.ball('skin',(0,.153,1.14),(.045,.060,.043))
    for x in (-.065,.065):
        torso.ball('hair',(x,.133,1.174),(.024,.025,.018))
    torso.cyl('hair',(-.046,.16,1.056),(.045,.16,1.056),.014)
    if royal or typ=='swordsman':
        torso.ball('hair',(0,.091,1.002),(.12,.067,.066))
    # Helmet/turban, front cheek guards and back protection
    if byz and armor:
        metal='gold' if royal else 'steel'
        torso.ball(metal,(0,-.004,1.25),(.181,.164,.157))
        torso.ring('gold' if royal else 'steelDark',(0,0,1.23),.16,.13)
        torso.cyl(metal,(0,0,1.31),(0,0,1.48),.09,'cone')
        for s in (-1,1):
            torso.box('iron',(s*.142,.012,1.119),(.031,.068,.095))
        torso.cyl('steel',(0,.151,1.23),(0,.171,1.12),.024)
        if royal:
            for a in range(6):
                angle=2*pi*a/6
                torso.cyl('goldHi',(.165*cos(angle),.165*sin(angle),1.27),(.17*cos(angle),.17*sin(angle),1.41),.04,'cone')
            torso.ball(accent,(0,.178,1.30),(.04,.022,.045))
    elif not byz:
        if typ=='swordsman':
            torso.shape('taper','white',(0,-.018,1.36),(.167,.148,.25))
            torso.box('white',(0,-.105,1.18),(.13,.055,.21))
            torso.box('gold',(0,.139,1.32),(.052,.021,.09))
            torso.cyl('redHi',(0,-.02,1.56),(0,-.05,1.69),.036,'cone')
        else:
            torso.ball('white',(0,0,1.26),(.20,.186,.16))
            for k in range(4):torso.ring('linen' if k%2 else 'white',(0,0,1.198+k*.035),.175-.013*k,.17,rx(.09*k))
            torso.ball('goldHi' if royal else accent,(0,.018,1.367),(.075,.073,.08))
            if royal:torso.ball('redHi',(0,.173,1.294),(.044,.028,.044))
    else:
        torso.ball('white',(0,0,1.23),(.172,.16,.115))
        torso.ring('blue',(0,0,1.223),.155,.22)
    # Articulated arms. The model faces local +Y.
    isbow=typ in ('archer','horseArcher')
    attacking=mode=='action'
    if isbow:
        if attacking:
            draw=[.12,.25,.60,1,.92,.2,0,.1][i]
            left=(-.36,.50,.54);right=(.12,.40-.42*draw,.61)
        else:
            draw=.12;left=(-.38,.26,.32);right=(.31,.10,.20)
    elif typ=='worker' or crew:
        if attacking:
            a=[-.72,-.38,.08,.62,1.1,.80,.36,-.25][i]
            left=(-.30,.26+.12*cos(a),.42+.29*sin(a));right=(.25,.30+.19*cos(a),.38+.37*sin(a))
        else:left=(-.31,-step*.72,.22);right=(.31,step*.72,.26)
    else:
        if attacking:
            a=[-.8,-.5,0,.7,1.3,.72,.10,-.45][i]
            right=(.34,.27+.27*cos(a),.40+.46*sin(a));left=(-.40,.21,.37)
        else:right=(.34,.10+step*.75,.25);left=(-.37,.22-step*.55,.31)
    for side,hand in [(-1,left),(1,right)]:
        shoulder=(side*.29,0,.70);elbow=(side*.43,hand[1]*.40,.48+max(0,hand[2]-.42)*.35)
        torso.ball(robe,shoulder,(.13,.145,.145))
        torso.cyl(robe,shoulder,elbow,.105,'taper')
        torso.ball(robe,elbow,(.093,.093,.093))
        torso.cyl('steel' if byz and armor else robe,elbow,hand,.077,'taper')
        if armor:torso.box('gold' if royal else 'steelDark',(elbow[0],elbow[1],elbow[2]),(.082,.083,.055))
        torso.ball('skin' if not armor else 'leather',hand,(.075,.075,.085))
    if isbow:
        bow(torso,left,draw,attacking and i>=5)
        # Quiver on back with visible arrows.
        torso.cyl('leather',( .18,-.22,.12),(-.12,-.28,.81),.084,'taper')
        for j in range(4):torso.cyl('woodHi',(-.11+.035*j,-.30,.70),(-.18+.035*j,-.33,.92),.014)
    elif crew:
        # Ramrod for a working gunner, not an extra selectable unit.
        if attacking:
            a=Vector(right);torso.cyl('woodHi',a-Vector((0,.37,.1)),a+Vector((0,.70,.16)),.025);torso.ball('leather',a+Vector((0,.70,.16)),(.07,.07,.07))
    elif typ=='worker':
        h=Vector(right);end=h+Vector((.08,.14,.62 if attacking and i<4 else -.30))
        torso.cyl('woodHi',h-Vector((.025,.04,.20)),end,.032)
        if attacking:
            torso.cyl('steel',end-Vector((.18,0,.02)),end+Vector((.17,0,.02)),.043,'taper')
        else:
            torso.cyl('steelDark',end-Vector((.13,0,.02)),end+Vector((.13,0,.05)),.038,'taper')
    else:
        vec=(.37, .52,.9) if not attacking else ((.8,.12,.85) if i<3 else (-.3,.9,.52) if i<6 else (.35,.42,.85))
        sword(torso,right,vec,'straight' if byz else 'curved')
        if typ=='swordsman':shield(torso,left,byz)

def horse(g,faction,mode,i):
    phase=i*pi/4;walk=mode=='walk'
    if mode=='death':g=g.sub(trans((0,0,.20))@ry(min(1,i/7)*pi*.49))
    bob=.055*sin(phase*2) if walk else 0
    base=g.sub(trans((0,0,bob)))
    base.ball('brown',(0,0,1.0),(.34,.78,.43));base.ball('horseHi',(0,.48,1.12),(.37,.35,.43))
    base.ball('brown',(0,-.50,1.07),(.37,.38,.40))
    base.cyl('brown',(0,.48,1.12),(0,.82,1.83),.23,'taper')
    base.ball('horseHi',(0,.86,1.78),(.19,.30,.23))
    base.ball('brown',(0,1.11,1.62),(.16,.23,.15))
    base.ball('mane',(0,1.25,1.61),(.15,.09,.113))
    for d in (-1,1):
        base.cyl('brown',(d*.115,.78,1.91),(d*.15,.77,2.17),.062,'cone')
        base.ball('black',(d*.157,1.00,1.82),(.026,.026,.027))
        base.cyl('leather',(d*.17,.88,1.67),(d*.14,1.19,1.60),.022)
    for j in range(8):
        base.ball('mane',(0,.44+j*.045,1.53+j*.055),(.10,.072,.14))
    base.line('mane',[(0,-.75,1.25),(0,-1.01,.95),(.08*sin(phase),-1.14,.61),(.12*sin(phase),-1.18,.27)],.073)
    for s in (-1,1):
        for front in (-1,1):
            p=phase+(0 if s==front else pi);dy=.36*sin(p) if walk else 0
            hip=(s*.21,front*.49,.98);knee=(s*.20,front*.49+dy*.48+.09,.49)
            foot=(s*.20,front*.49+dy,.13+(.18*max(0,cos(p)) if walk else 0))
            base.cyl('brown',hip,knee,.105,'taper');base.ball('horseHi',knee,(.083,.08,.085))
            base.cyl('brown',knee,foot,.058,'taper');base.ball('black',(foot[0],foot[1]+.035,foot[2]-.045),(.085,.10,.072))
    # saddle cloth and straps
    base.box('ottomanRed',(0,-.03,1.30),(.39,.39,.12))
    for s in (-1,1):
        base.box('gold',(s*.36,-.01,1.15),(.035,.37,.15))
        base.cyl('leather',(s*.31,-.11,1.28),(s*.35,-.11,.62),.035)
        base.ring('gold',(s*.36,-.10,.62),.075,.12,ry(pi/2))
    base.box('leather',(0,-.08,1.43),(.27,.31,.12))
    # Mounted rider uses the same real articulated arm poses, quiver and turban.
    person(base.sub(trans((0,-.03,1.0))@scale(.77,.77,.77)),faction,'horseArcher',mode,i,mounted=True)

def cannon(g,faction,mode,i):
    byz=faction=='byzantine';p=i*pi/4;walk=mode=='walk';attack=mode=='action'
    # Keep cannon, attached gunners and wheels one visual entity.
    if mode=='death':
        g=g.sub(trans((0,0,.06))@ry(min(1,i/7)*.42))
    # Chassis and axle
    wmat='wood' if byz else 'woodHi';iron='steelDark'
    for s in (-1,1):
        g.box(wmat,(s*.28,-.15,.42),(.14,.78,.14),rx(-.16))
        g.box(iron,(s*.28,-.60,.42),(.16,.12,.16))
        for y in (-.46,.02,.43):g.ball('iron',(s*.28,y,.57),(.047,.047,.035))
    g.cyl('iron',(-.60,.12,.44),(.60,.12,.44),.08)
    for s in (-1,1):
        wheel=g.sub(trans((s*.55,.12,.45))@ry(pi/2)@rz(-p if walk else 0))
        wheel.ring('woodHi',(0,0,0),.39,.25)
        wheel.ring('iron',(0,0,0),.43,.13)
        wheel.cyl('wood',(0,0,-.09),(0,0,.09),.115)
        wheel.cyl('bronze',(0,0,-.12),(0,0,.12),.063)
        for k in range(8):
            a=k*pi/4;wheel.cyl(wmat,(.09*cos(a),.09*sin(a),0),(.39*cos(a),.39*sin(a),0),.037)
        for k in range(8):
            a=k*pi/4;wheel.ball('iron',(.40*cos(a),.40*sin(a),.027),(.034,.034,.026))
    g.box(wmat,(0,-.48,.30),(.32,.20,.12));g.box('iron',(0,-.86,.23),(.31,.18,.063))
    recoil=[0,0,0,0,.14,.10,.04,0][i] if attack else 0
    # Barrel pointing forward; concentric metal rings and open dark bore.
    barrel=g.sub(trans((0,-.18-recoil,.72))@rx(.12))
    metal='iron' if byz else 'bronze'
    barrel.cyl(metal,(0,-.62,0),(0,.90,0),.19,'taper')
    barrel.ball(metal,(0,-.66,0),(.19,.20,.19))
    barrel.cyl(metal,(0,.59,0),(0,1.02,0),.23)
    for y,r in [(-.48,.20),(-.10,.19),(.30,.18),(.72,.23),(.98,.235)]:
        barrel.ring('gold' if not byz else 'steel',(0,y,0),r,.18,rx(pi/2))
    barrel.cyl('black',(0,1.025,0),(0,1.045,0),.157)
    barrel.ring(metal,(0,1.05,0),.183,.15,rx(pi/2))
    barrel.cyl('iron',(-.36,.02,0),(.36,.02,0),.09)
    # historically styled crew: visible beside carriage, physically posed with its walk/fire cycle.
    # primary loader stands alongside the breech; secondary push operator at rear.
    pos=(-.82,-.43,.0) if (i<4 or not attack) else (-.86,-.57,.0)
    crew=g.sub(trans(pos)@rz(-pi/7 if attack else 0)@scale(.61,.61,.61))
    person(crew,faction,'crew','action' if attack else ('walk' if walk else 'idle'),i,crew=True)
    pos2=(.56,-1.02,0)
    crew2=g.sub(trans(pos2)@rz(pi/12)@scale(.59,.59,.59))
    person(crew2,faction,'crew','walk' if walk else ('action' if attack else 'idle'),(i+4)%8,crew=True)
    # A short pushing/handling bar and ammunition box are part of the carriage.
    g.cyl('wood',(0,-.65,.42),(.4,-1.05,.63),.04)
    g.box('wood',(0,-.57,.60),(.15,.20,.10))
    for x in (-.08,.07):g.ball('iron',(x,-.58,.73),(.065,.065,.065))

scene=bpy.context.scene
bpy.ops.object.camera_add(location=(8,-8,8))
cam=bpy.context.object;cam.rotation_euler=(-cam.location).to_track_quat('-Z','Y').to_euler();cam.data.type='ORTHO';scene.camera=cam
scene.render.engine='BLENDER_WORKBENCH';scene.render.resolution_x=N*C;scene.render.resolution_y=N*C;scene.render.resolution_percentage=100
scene.render.film_transparent=True;scene.render.image_settings.file_format='PNG';scene.render.image_settings.color_mode='RGBA';scene.render.image_settings.color_depth='8';scene.render.image_settings.compression=25
scene.view_settings.view_transform='Standard'
sh=scene.display.shading;sh.color_type='MATERIAL';sh.light='STUDIO';sh.studio_light='paint.sl';sh.studiolight_rotate_z=.35
sh.show_shadows=False;sh.show_cavity=True;sh.cavity_type='BOTH';sh.curvature_ridge_factor=1.25;sh.curvature_valley_factor=1.2;sh.cavity_ridge_factor=1.1;sh.cavity_valley_factor=1.05
sh.show_specular_highlight=True;sh.background_type='WORLD';scene.display.render_aa='8'
bpy.context.view_layer.update()
right=cam.matrix_world.to_3x3()@Vector((1,0,0));up=cam.matrix_world.to_3x3()@Vector((0,1,0))
cam.location=cam.location.normalized()*40;cam.data.clip_end=250
def render(faction,typ):
    start=time.time()
    # unit scale tuned for all 4 rotations; camera plane is a precisely aligned sprite sheet.
    # A consistent foot anchor placed at center/bottom of every 256x256 cell.
    # Each direction has 25 frames: 8 walk, 8 work/attack, 8 death and 1 idle.
    # Live game uses 16+idle; death sheet is optional.
    extent=4.8 if typ=='horseArcher' else 4.8 if typ=='artillery' else 4.0
    cam.data.ortho_scale=extent*N
    batch=Batch()
    for direction in range(4):
        for idx in range(25):
            number=direction*25+idx; col=number%N;row=number//N
            px=(col+.5)*C;py=row*C+(C/2 if 16<=idx<24 else C-70)
            anchor=right*((px-N*C/2)/C*extent)+up*((N*C/2-py)/C*extent)
            angle=-direction*pi/2
            mode=('walk' if idx<8 else 'action' if idx<16 else 'death' if idx<24 else 'idle')
            i=idx%8 if idx<24 else 0
            # Death portraits share a stable foot anchor. Model rotation is real, not a mirrored frame.
            g=Figure(batch,trans(anchor)@rz(angle))
            if typ=='horseArcher':horse(g,faction,mode,i)
            elif typ=='artillery':cannon(g,faction,mode,i)
            else:person(g,faction,typ,mode,i)
    objs=batch.finish()
    path=f'{ROOT}/raw/{faction}_{typ}.png'
    scene.render.filepath=path
    bpy.ops.render.render(write_still=True)
    for o in objs:
        mesh=o.data;bpy.data.objects.remove(o,do_unlink=True);bpy.data.meshes.remove(mesh)
    print(f'RENDERED {faction}/{typ} {time.time()-start:.1f}s',flush=True)
os.makedirs(ROOT+'/raw',exist_ok=True)
pairs=[('ottoman','worker'),('ottoman','swordsman'),('ottoman','horseArcher'),('ottoman','artillery'),('ottoman','sultan'),('byzantine','worker'),('byzantine','swordsman'),('byzantine','archer'),('byzantine','artillery'),('byzantine','emperor')]
args=sys.argv[sys.argv.index('--')+1:] if '--' in sys.argv else []
death_only='--death-only' in args
idle_only='--idle-only' in args
args=[a for a in args if a not in ('--death-only','--idle-only')]
def render_death(faction,typ):
    start=time.time()
    # Death-only contact sheet prevents the first upright pose from clipping
    # or bleeding into an adjacent live sprite. Use exact per-frame anchor metadata.
    cols,rows=8,4
    extent=5.2 if typ=='horseArcher' else 4.8 if typ=='artillery' else 4.0
    scene.render.resolution_x=cols*C;scene.render.resolution_y=rows*C;cam.data.ortho_scale=extent*cols
    batch=Batch()
    for d in range(4):
        for i in range(8):
            py=C*(d)+(C-48-(C-48-C/2)*i/7)
            px=(i+.5)*C
            anchor=right*((px-cols*C/2)/C*extent)+up*((rows*C/2-py)/C*extent)
            g=Figure(batch,trans(anchor)@rz(-d*pi/2))
            if typ=='horseArcher':horse(g,faction,'death',i)
            elif typ=='artillery':cannon(g,faction,'death',i)
            else:person(g,faction,typ,'death',i)
    objs=batch.finish();scene.render.filepath=f'{ROOT}/raw/death_{faction}_{typ}.png'
    bpy.ops.render.render(write_still=True)
    for o in objs:
        mesh=o.data;bpy.data.objects.remove(o,do_unlink=True);bpy.data.meshes.remove(mesh)
    print(f'RENDERED DEATH {faction}/{typ} {time.time()-start:.1f}s',flush=True)
def render_idle(faction,typ):
    start=time.time()
    cols,rows=4,4
    extent=4.8 if typ in ('horseArcher','artillery') else 4.0
    scene.render.resolution_x=cols*C;scene.render.resolution_y=rows*C;cam.data.ortho_scale=extent*cols
    batch=Batch()
    for d in range(4):
        for j in range(4):
            py=d*C+250;px=(j+.5)*C;i=j*2
            anchor=right*((px-cols*C/2)/C*extent)+up*((rows*C/2-py)/C*extent)
            g=Figure(batch,trans(anchor)@rz(-d*pi/2))
            if typ=='horseArcher':horse(g,faction,'idle',i)
            elif typ=='artillery':cannon(g,faction,'idle',i)
            else:person(g,faction,typ,'idle',i)
    objs=batch.finish();scene.render.filepath=f'{ROOT}/raw/idle_{faction}_{typ}.png'
    bpy.ops.render.render(write_still=True)
    for o in objs:
        mesh=o.data;bpy.data.objects.remove(o,do_unlink=True);bpy.data.meshes.remove(mesh)
    print(f'RENDERED IDLE {faction}/{typ} {time.time()-start:.1f}s',flush=True)
for f,t in pairs:
    if not args or f'{f}/{t}' in args:
        (render_death if death_only else render_idle if idle_only else render)(f,t)
