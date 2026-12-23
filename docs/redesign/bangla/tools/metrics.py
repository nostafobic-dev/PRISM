from fontTools.ttLib import TTFont
from fontTools.pens.boundsPen import BoundsPen
import glob
h=TTFont('/home/user/QEFTO/app/src/main/res/font/theme_host_grotesk_400.ttf'); U=h['head'].unitsPerEm
A,D,G=h['hhea'].ascent/U,h['hhea'].descent/U,h['hhea'].lineGap/U
print('host',U,A,D,G,'xh',h['OS/2'].sxHeight/U,'cap',h['OS/2'].sCapHeight/U)
for f in sorted(glob.glob('cut/*.ttf')):
    t=TTFont(f); u=t['head'].unitsPerEm; cm=t.getBestCmap(); gs=t.getGlyphSet()
    def b(c):
        p=BoundsPen(gs); gs[cm[ord(c)]].draw(p); return p.bounds
    ka=b('ক')
    t['hhea'].ascent=t['OS/2'].sTypoAscender=round(A*u); t['hhea'].descent=t['OS/2'].sTypoDescender=round(D*u); t['hhea'].lineGap=t['OS/2'].sTypoLineGap=round(G*u)
    t['OS/2'].usWinAscent=round(A*u); t['OS/2'].usWinDescent=round(-D*u)
    t.save(f.replace('cut/','cut2/'))
    if '_400' in f: print(f,'ka height',round(ka[3]/u,3),'low',round(ka[1]/u,3))
