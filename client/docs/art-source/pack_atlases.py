from pathlib import Path
from PIL import Image, ImageDraw
import numpy as np
from scipy import ndimage
import hashlib,csv,math
ROOT=Path(__file__).resolve().parent
DEST=ROOT/'package/client/src/main/resources/assets/units'
DOC=ROOT/'package/client/docs'
pairs=[('ottoman','worker'),('ottoman','swordsman'),('ottoman','horseArcher'),('ottoman','artillery'),('ottoman','sultan'),('byzantine','worker'),('byzantine','swordsman'),('byzantine','archer'),('byzantine','artillery'),('byzantine','emperor')]
C=320
def extract(sheet,x,y):
    a=np.array(sheet.crop((x*C,y*C,(x+1)*C,(y+1)*C)))
    mask=a[:,:,3]>0
    labels,n=ndimage.label(mask,structure=np.ones((3,3)))
    counts=np.bincount(labels.ravel()); counts[0]=0
    largest=counts.argmax()
    edges=set(np.concatenate((labels[0,:],labels[-1,:],labels[:,0],labels[:,-1])))-{0}
    if largest in edges: raise ValueError(f'main component clipped at {x},{y} {counts[largest]}')
    for l in edges:
        if counts[l]>.35*counts[largest]: raise ValueError(f'large edge component {x},{y} {counts[l]}/{counts[largest]}')
        a[labels==l]=0
    a[a[:,:,3]==0]=0
    im=Image.fromarray(a)
    bbox=im.getbbox()
    assert bbox
    return im,bbox,len(edges)
def transformed(im,ppuraw,rawy,ppuo,outy):
    k=ppuo/ppuraw
    out=im.transform((256,256),Image.Transform.AFFINE,(1/k,0,160-128/k,0,1/k,rawy-outy/k),Image.Resampling.BICUBIC)
    a=np.array(out); a[a[:,:,3]==0]=0
    out=Image.fromarray(a)
    b=out.getbbox()
    assert b and min(b[0],b[1],256-b[2],256-b[3])>=2,b
    return out
DOC.mkdir(parents=True,exist_ok=True)
review=Image.new('RGB',(4*220,10*180),(36,48,43))
draw=ImageDraw.Draw(review)
rows=[]
for f,t in pairs:
    print('PACK',f,t,flush=True)
    live=Image.open(ROOT/'raw'/f'{f}_{t}.png').convert('RGBA')
    death=Image.open(ROOT/'raw'/f'death_{f}_{t}.png').convert('RGBA')
    ppu=320/(4.8 if t in ('artillery','horseArcher') else 4)
    ppud=320/(5.2 if t=='horseArcher' else 4.8 if t=='artillery' else 4)
    frames={}
    bounds=[]
    clean=0
    for d in range(4):
        for i in list(range(16))+[24]+list(range(16,24)):
            if 16<=i<24:
                j=i-16; x=j;y=d; rawy=272-112*j/7;starty=180 if t=="artillery" else 224;outy=starty-math.floor((starty-128)*j/7+.5); p=ppud; sheet=death
            else:
                n=d*25+i;x=n%10;y=n//10;rawy=250;outy=180 if t=="artillery" else 224;p=ppu;sheet=live
            try: im,b,e=extract(sheet,x,y)
            except ValueError as e: raise ValueError((f,t,d,i,str(e)))
            clean+=e
            frames[d,i]=(im,p,rawy,outy)
            l,top,r,bot=b
            for dist,space in [(160-l,123),(r-160,123),(rawy-top,outy-5),(bot-rawy,256-outy-5)]:
                if dist>0: bounds.append(space*p/dist)
    # Target artwork fits the same 200-pixel reference used by the game.
    idle_height=max((frames[d,24][0].getbbox()[3]-frames[d,24][0].getbbox()[1])/ppu for d in range(4))
    idle_width=max((frames[d,24][0].getbbox()[2]-frames[d,24][0].getbbox()[0])/ppu for d in range(4))
    px=min(min(bounds),200/(idle_width if t=='artillery' else idle_height))
    out=DEST/f;out.mkdir(parents=True,exist_ok=True)
    for d in range(4):
        sprites={i:transformed(im,p,rawy,px,outy) for (direction,i),(im,p,rawy,outy) in frames.items() if d==direction}
        angle=d*90
        sprites[24].save(out/f'{t}_{angle}.png',compress_level=7)
        atlas=Image.new('RGBA',(1024,1024)); dead=Image.new('RGBA',(1024,512))
        for i in range(16): atlas.paste(sprites[i],((i%4)*256,(i//4)*256))
        for j in range(8): dead.paste(sprites[j+16],((j%4)*256,(j//4)*256))
        atlas.save(out/f'{t}_anim_{angle}.png',compress_level=6)
        dead.save(out/f'{t}_death_{angle}.png',compress_level=6)
        unique=lambda indices:len({hashlib.sha256(sprites[i].tobytes()).digest() for i in indices})
        rows.append([f,t,angle,unique(range(8)),unique(range(8,16)),unique(range(16,24)),str(sprites[24].getbbox()),round(px,2)])
        # Presentation preview: show idle, preserving true alpha on muted field.
        s=sprites[24].copy();s.thumbnail((160,160))
        X=d*220+(220-s.width)//2;Y=pairs.index((f,t))*180
        review.paste(s,(X,Y+5),s);draw.text((d*220+10,Y+165),f'{f} {t} {angle}°',fill=(235,221,184))
    print(' scale',round(px,2),'edge debris removed',clean,flush=True)
with open(DOC/'stage08b-atlas-qa.csv','w',newline='') as fp:
    w=csv.writer(fp);w.writerow(['faction','unit','camera_angle','unique_walk_frames','unique_action_frames','unique_death_renders','idle_bbox','output_px_per_world_unit']);w.writerows(rows)
review.save(DOC/'stage08b-four-direction-preview.jpg',quality=92)
print('PASS: 40 idle PNG, 40 live atlases, 40 death atlases, 1000 sprite cells')
