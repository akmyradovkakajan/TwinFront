from pathlib import Path
from PIL import Image
import numpy as np,csv,math,hashlib
from scipy import ndimage
R=Path(__file__).resolve().parent;D=R/'package/client/docs';A=R/'package/client/src/main/resources/assets/units'
rows=list(csv.DictReader((D/'stage08b-atlas-qa.csv').open()))
for row in rows:
    f,t=row['faction'],row['unit'];d=int(row['camera_angle'])//90;ppu=320/(4.8 if t in ('horseArcher','artillery') else 4);px=float(row['output_px_per_world_unit'])
    src=Image.open(R/'raw'/f'idle_{f}_{t}.png').convert('RGBA')
    atlas=Image.new('RGBA',(1024,256));hashes=[]
    k=px/ppu;outy=180 if t=='artillery' else 224
    for j in range(4):
        im=src.crop((j*320,d*320,(j+1)*320,(d+1)*320))
        b=im.getbbox();assert b and min(b[0],b[1],320-b[2],320-b[3])>=1,(f,t,d,j,b)
        out=im.transform((256,256),Image.Transform.AFFINE,(1/k,0,160-128/k,0,1/k,250-outy/k),Image.Resampling.BICUBIC)
        a=np.array(out);a[a[:,:,3]==0]=0;out=Image.fromarray(a)
        b=out.getbbox();assert b and min(b[0],b[1],256-b[2],256-b[3])>=2,(f,t,d,j,b)
        hashes.append(hashlib.sha256(out.tobytes()).digest());atlas.paste(out,(j*256,0))
    assert len(set(hashes))==4,(f,t,d)
    atlas.save(A/f/f'{t}_idle_{d*90}.png',compress_level=6)
    row['unique_idle_frames']=str(len(set(hashes)))
with (D/'stage08b-atlas-qa.csv').open('w',newline='') as h:
    w=csv.DictWriter(h,fieldnames=list(rows[0]));w.writeheader();w.writerows(rows)
print('PASS 40 idle atlases, 160 rendered cells, 4 unique poses per view.')
