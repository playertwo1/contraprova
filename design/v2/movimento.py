"""Gera um vídeo por animação em movimento/. Uso: python movimento.py [ids...]. Precisa de Playwright, Chrome e ffmpeg.
--prova: em vez de vídeo, uma tira com 8 quadros por animação na pasta da variável SAIDA."""
import sys,os,pathlib,asyncio,subprocess,io
from playwright.async_api import async_playwright
D=pathlib.Path(__file__).parent; PROVA='--prova' in sys.argv; ids=[a for a in sys.argv[1:] if a[0]!='-']; FPS=30; N=5
async def parte(p,fila):
    b=await p.chromium.launch(channel='chrome'); g=await b.new_page(viewport={'width':412,'height':916}); atual=['']
    g.on('pageerror',lambda e:print('ERRO',atual[0],e)); await g.goto((D/'movimento.html').as_uri()); await g.evaluate('document.fonts.load("700 20px Archivo").then(()=>1)')
    while fila:
        id,d=fila.pop(0); atual[0]=id; await g.evaluate('id=>abre(id,"")',id)
        if PROVA:
            from PIL import Image
            I=Image.new('RGB',(8*230,510),'#888')
            for i in range(8):
                await g.evaluate('t=>vai(t)',d*(i+.5)/8 if i<7 else d); I.paste(Image.open(io.BytesIO(await g.screenshot())).convert('RGB').resize((224,498)),(i*230+3,6))
            I.save(pathlib.Path(os.environ['SAIDA'])/f'{id}.png'); continue
        x=subprocess.Popen(['ffmpeg','-y','-loglevel','error','-f','image2pipe','-framerate',str(FPS),'-c:v','mjpeg','-i','-','-c:v','libx264','-crf','20','-pix_fmt','yuv420p','-movflags','+faststart',str(D/'movimento'/f'{id}.mp4')],stdin=subprocess.PIPE)
        for i in range(int((d+700)/1000*FPS)):
            await g.evaluate('t=>vai(t)',min(d,i*1000/FPS)); x.stdin.write(await g.screenshot(type='jpeg',quality=95))
        x.stdin.close(); x.wait(); print(id,'ok')
    await b.close()
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(channel='chrome'); g=await b.new_page(); await g.goto((D/'movimento.html').as_uri())
        fila=[tuple(x) for x in await g.evaluate('MOV.map(m=>[m.id,m.d])') if not ids or x[0] in ids]; await b.close()
        await asyncio.gather(*(parte(p,fila) for _ in range(N)))
asyncio.run(main())
