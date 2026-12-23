import sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset
U=list(range(0x980,0xA00))+[0x964,0x965,0x200C,0x200D,0x25CC]
def cut(src,axes,out):
    f=TTFont(src)
    if axes: f=instantiateVariableFont(f,axes)
    o=subset.Options(); o.layout_features=['*']; o.name_IDs=['*']; o.notdef_outline=True; o.hinting=False
    s=subset.Subsetter(o); s.populate(unicodes=U); s.subset(f); f.save(out)
    import os; print(out,os.path.getsize(out),f['head'].unitsPerEm,f['hhea'].ascent,f['hhea'].descent)
k=sys.argv[1]
W=[400,500,600,800]
if k=='anek':
    for w in W: cut('AnekBangla%5Bwdth,wght%5D.ttf',{'wght':w,'wdth':100},f'cut/anek_{w}.ttf')
if k=='noto':
    for w in W: cut('NotoSansBengali%5Bwdth,wght%5D.ttf',{'wght':w,'wdth':100},f'cut/noto_{w}.ttf')
if k=='google':
    for w in W: cut('GoogleSans%5BGRAD,opsz,wght%5D.ttf',{'wght':min(w,700),'opsz':18,'GRAD':0},f'cut/google_{w}.ttf')
if k=='hind':
    for w,n in zip(W,['Regular','Medium','SemiBold','Bold']): cut(f'HindSiliguri-{n}.ttf',None,f'cut/hind_{w}.ttf')
