#!/bin/bash
# pics.sh: the ten pictures in Bangla (after run.sh bn '*Shots?Test*' '*HubThemesTest*' and the sides page)
S=/tmp/claude-0/s/878759448097/scratchpad; cd $S/proto; export LANG_PIC=bn HUB_BN=$S/hub_bn.json HUB_THEMES=$S/proto/app/build/hub-themes
python3 - > $S/hub.css <<'P'
import base64
f='/tmp/claude-0/s/878759448097/scratchpad/fonts/cut2/anek_%d.ttf'
print(''.join('@font-face{font-family:BnHub;font-weight:%s;src:url(data:font/ttf;base64,%s)}'%(w,base64.b64encode(open(f%n,'rb').read()).decode()) for w,n in (('300 450',400),('451 550',500),('551 700',600),('701 900',800)))+':root,body,button,input{font-family:var(--font-text),"Host Grotesk",BnHub,sans-serif!important}h1,h2,.intro h1{font-family:var(--font-display),var(--font-text),"Host Grotesk",BnHub,sans-serif!important;letter-spacing:0!important}')
P
export HUB_CSS=$S/hub.css
node tools/readme/hub-page.mjs store || exit 1
node tools/readme/pages-bn.mjs hero,tile-media,tile-cloud,tile-files,tile-hub,themes,sides & node tools/readme/store-bn.mjs 1,3,6 & wait
