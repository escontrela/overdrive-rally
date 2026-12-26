from PIL import Image,ImageChops,ImageEnhance
import numpy as np
from pathlib import Path
import json
import sys
source=Image.open(sys.argv[1]).convert('RGBA')
out=Path(sys.argv[2]);out.mkdir(parents=True,exist_ok=True)
ids=['lancia-delta-integrale','ford-escort-rs-cosworth','peugeot-205-t16','toyota-celica-gt-four']
w,h=source.size
all_results=[]
for k,id in enumerate(ids):
 i,j=k%2,k//2
 crop=source.crop((i*w//2,j*h//2,(i+1)*w//2,(j+1)*h//2))
 alpha=np.array(crop.getchannel('A')); crop.putalpha(Image.fromarray(np.where(alpha<16,0,alpha).astype('uint8'),'L'))
 box=crop.getchannel('A').getbbox();crop=crop.crop(box)
 # Normalize to the existing game pivot and visible length. Slightly downsample before growing
 # to the 724-cell layout for sprite readability and smaller atlases.
 crop=crop.resize((round(crop.width*310/crop.height),310),Image.Resampling.LANCZOS)
 crop=crop.resize((round(crop.width*621/310),621),Image.Resampling.BICUBIC)
 c=Image.new('RGBA',(724,724)); c.alpha_composite(crop,((724-crop.width)//2,48))
 arr=np.array(c); arr[:,:,3]=np.where(arr[:,:,3]<8,0,arr[:,:,3]); arr[arr[:,:,3]==0]=0
 c=Image.fromarray(arr,'RGBA')
 x0,y0,x1,y1=c.getchannel('A').getbbox()
 # Locate rear lamp boxes in the last fifth of each silhouette.
 # Measured directly on the normalized source cells: lens regions, not the surrounding body.
 lamps=[
   [(231,615,275,637),(445,615,490,637)],
   [(226,605,286,632),(438,605,498,632)],
   [(236,618,280,640),(444,618,490,640)],
   [(232,615,310,635),(414,615,492,635)],
 ][k]
 # Shift the visible front wheel strips by steering angle; rest of sprite remains canonical.
 poses=[c]
 for direction in [-1,1]:
  p=c.copy()
  for left in [True,False]:
   box=(x0-6,151,x0+34,279) if left else (x1-34,151,x1+6,279)
   patch=c.crop(box).rotate(direction*8,Image.Resampling.BICUBIC,expand=False)
   p.paste(patch,box)
  poses.append(p)
 bounds=[]
 for p in poses:
  a=np.array(p.getchannel('A')); ys,xs=np.where(a>=8)
  bounds.append([int(xs.min()),int(ys.min()),int(xs.max()),int(ys.max())])
 def lamps_variant(p,reverse):
  a=np.array(p)
  for bx0,by0,bx1,by1 in lamps:
   v=a[by0:by1+1,bx0:bx1+1,:]
   rgb=v[:,:,:3].astype(int)
   mask=(rgb[:,:,0]>rgb[:,:,1]*1.18)&(rgb[:,:,0]>rgb[:,:,2]*1.12)&(v[:,:,3]>=64)
   if reverse:
    v[:,:,:3][mask]=np.minimum(255, np.maximum(200,rgb[mask]+90))
   else:
    v[:,:,:3][mask]=np.stack([np.minimum(255,rgb[:,:,0]+95),np.minimum(100,rgb[:,:,1]+10),np.minimum(80,rgb[:,:,2]+6)],axis=2)[mask]
  return Image.fromarray(a,'RGBA')
 def sus(p,variant):
  if variant=='nose-dive':
   t=p.transform(p.size,Image.Transform.AFFINE,(1,0,0,0,1.012,-4.3),Image.Resampling.BICUBIC)
  else:
   skew=.013 if variant=='roll-left' else -.013
   t=p.transform(p.size,Image.Transform.AFFINE,(1,skew,-362*skew,0,1,0),Image.Resampling.BICUBIC)
  for bx0,by0,bx1,by1 in lamps:
   box=(bx0,by0,bx1+1,by1+1);t.paste(p.crop(box),box)
  return t
 for variant in ['normal','braking','reverse','roll-left','roll-right','nose-dive']:
  sheet=Image.new('RGBA',(2172,724))
  for k,p in enumerate(poses):
   f=p if variant=='normal' else lamps_variant(p,variant=='reverse') if variant in ('reverse','braking') else sus(p,variant)
   sheet.paste(f,(k*724,0))
  sheet.save(out/f'{id}-{variant}-v1.png',optimize=True)
 # Asset metadata measured from the exact cells, not guessed car dimensions.
 all_results.append({'id':id,'bounds':bounds,'lamps':lamps})
 print(all_results[-1])
(out/'race-art-layout.json').write_text(json.dumps(all_results,indent=2))
