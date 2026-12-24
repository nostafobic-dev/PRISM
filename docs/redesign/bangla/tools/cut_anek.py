import sys,os
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset
S=sys.argv[1]
U=list(range(0x980,0xA00))+[0x964,0x965,0x200C,0x200D,0x25CC]
for w in [400,500,600,800]:
    f=TTFont(S+'/fonts/pkg/package/files/anek-bangla-bengali-wght-normal.woff2'); f.flavor=None
    print({a.axisTag:(a.minValue,a.maxValue) for a in f['fvar'].axes},len(f.getBestCmap())) if w==400 else None
    f=instantiateVariableFont(f,{'wght':w})
    o=subset.Options(); o.layout_features=['*']; o.name_IDs=['*']; o.notdef_outline=True; o.hinting=False
    s=subset.Subsetter(o); s.populate(unicodes=U); s.subset(f); out=f'{S}/fonts/cut/anek_{w}.ttf'; f.save(out); print(out,os.path.getsize(out),f['head'].unitsPerEm)
