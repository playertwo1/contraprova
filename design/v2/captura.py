"""Gera as imagens das telas. Uso: python captura.py [--rapido] [ids...]   (precisa do Playwright e do Chrome)
Divide o trabalho em 4 navegadores ao mesmo tempo. --rapido: só o tema claro, em 1x, na pasta temporária indicada por SAIDA."""
import sys,os,pathlib,asyncio
from playwright.async_api import async_playwright
D=pathlib.Path(__file__).parent; R='--rapido' in sys.argv; ids=[a for a in sys.argv[1:] if a[0]!='-']
async def parte(p,k,n):
    b=await p.chromium.launch(channel='chrome'); g=await b.new_page(viewport={'width':412,'height':915},device_scale_factor=1 if R else 2)
    g.on('pageerror',lambda e:print('ERRO',e)); await g.goto((D/'captura.html').as_uri()); await g.evaluate('document.fonts.load("700 20px Archivo").then(()=>1)')
    for i,id in list(enumerate(await g.evaluate('ORDEM')))[k::n]:
        if ids and id not in ids: continue
        for t,pasta in ((('','claro'),) if R else (('','claro'),('escuro','escuro'))):
            est=await g.evaluate('''([a,b])=>{mostra(a,b);return [...document.querySelectorAll('.fone .m')].filter(e=>e.scrollHeight>e.clientHeight+3||e.scrollWidth>e.clientWidth+1).map(e=>(e.scrollHeight-e.clientHeight)+'/'+(e.scrollWidth-e.clientWidth))}''',[id,t])
            if est and not t: print(id,'corta',est)
            await g.screenshot(path=str((pathlib.Path(os.environ['SAIDA']) if R else D/'telas'/pasta)/f'{i+1:02}-{id}.png'))
    await b.close()
async def main():
    async with async_playwright() as p: await asyncio.gather(*(parte(p,k,4) for k in range(4)))
asyncio.run(main())
