"""Gera mapa.png, mapa-escuro.png e uma prancha por grupo em pranchas/. Rode depois de captura.py. Precisa de Playwright, Chrome e Pillow."""
import asyncio,pathlib
from PIL import Image
from playwright.async_api import async_playwright
D=pathlib.Path(__file__).parent;(D/'pranchas').mkdir(exist_ok=True)
async def mapa(p,esc):
    b=await p.chromium.launch(channel='chrome');g=await b.new_page(viewport={'width':3000,'height':1200},color_scheme='dark' if esc else 'light')
    g.on('pageerror',lambda e:print('ERRO',e));await g.goto((D/'index.html').as_uri());await g.wait_for_timeout(500)
    if esc: await g.click('#tema')
    await g.evaluate("document.body.classList.add('tudo');document.querySelector('.cab').style.display='none'")
    await g.add_style_tag(content='.tudo .trilho{padding-left:40px!important}.tudo #m-mapa .miolo{margin:0;padding-left:40px}');await g.wait_for_timeout(300)
    await g.locator('#m-mapa').screenshot(path=str(D/('mapa-escuro.png' if esc else 'mapa.png')))
    r=await g.evaluate('ORDEM.map(i=>[i,T[i].g])');await b.close();return r
async def main():
    async with async_playwright() as p: return (await asyncio.gather(mapa(p,0),mapa(p,1)))[0]
ordem=asyncio.run(main());W,H,E=412,915,28
for g in dict.fromkeys(x[1] for x in ordem):
    f=[f'{i+1:02}-{id}.png' for i,(id,gr) in enumerate(ordem) if gr==g];c=min(6,len(f)) if len(f)!=9 else 5;r=-(-len(f)//c)
    I=Image.new('RGB',(c*(W+E)+E,r*(H+E)+E),'#B9B7B1')
    for i,n in enumerate(f): I.paste(Image.open(D/'telas/claro'/n).convert('RGB').resize((W,H),Image.LANCZOS),(E+i%c*(W+E),E+i//c*(H+E)))
    I.save(D/'pranchas'/f'{g}.png',optimize=True)
# escuro: as oito telas que mais mudam
k=['inicio','clientes','dossie','decidir','contraprova','conversa','voz','resultado'];nomes={id:f'{i+1:02}-{id}.png' for i,(id,_) in enumerate(ordem)}
I=Image.new('RGB',(4*(W+E)+E,2*(H+E)+E),'#3A3841')
for i,id in enumerate(k): I.paste(Image.open(D/'telas/escuro'/nomes[id]).convert('RGB').resize((W,H),Image.LANCZOS),(E+i%4*(W+E),E+i//4*(H+E)))
I.save(D/'pranchas'/'escuro.png',optimize=True)
