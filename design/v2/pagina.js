{
const $=i=>document.getElementById(i), CALMO=matchMedia('(prefers-reduced-motion:reduce)').matches;
const G={abrir:['Abrir o app','Só na primeira vez. Depois a abertura vai direto para o Início.'],destinos:['Quatro destinos','A barra de baixo leva a qualquer um. Ajustes abre pelo Início.'],criar:['Começar um treino','Vem do Início e de Casos.'],analise:['Analisar um caso','Vem de Casos, Casos prontos e Caso pronto.'],conversa:['Conversar com clientes','Vem de Clientes ou de um caso.'],memoria:['Lembrar e registrar','Vem do Início, de Progresso e dos resultados.'],sistema:['Ajustes e erros','Ajustes vem do Início. Os erros aparecem onde a falha aconteceu.']};
const FASE={abertura:'C23',lance:'C23',virada:'C23',clientes:'C24',ficha:'C24',preparar:'C24',mesa:'C27',criar:'C27',minhanota:'C18',comite:'C11',devolutiva:'C10'};
const st=t=>t.st==='muda'?'Existe hoje, muda o desenho':t.st==='nova'?'Tela nova, fase '+FASE[t.id]:'Prevista na fase '+FASE[t.id];
const st1=t=>t.st==='muda'?'<small>Já existe</small>':`<small class="x">Nova, ${FASE[t.id]}</small>`;
let tema=''; const vivos=[];
const poe=(p,id)=>{const d=document.createElement('div');d.className='in';p.replaceChildren(d);d.append(monta(id,tema));return d};
document.querySelector('.logo').innerHTML=`<span class="fone" style="width:auto;height:auto;background:none;display:flex;overflow:visible">${marca(54)}</span>`;
const n={muda:0,nova:0,plano:0};ORDEM.forEach(i=>n[T[i].st]++);
$('cont').textContent=`${n.muda} telas já existem e mudam de desenho. ${n.nova+n.plano} são novas.`;

// Mapa
const VOLTA=['voltar','fechar'];
const L=148,V=96,H=329;
function mapa(){
  $('m-mapa').innerHTML=Object.entries(G).map(([g,[nome,de]])=>{
    const ids=ORDEM.filter(i=>T[i].g===g), x=i=>i*(L+V), arcos=[], retas=[], rot=[];
    ids.forEach((id,i)=>T[id].vai.filter(a=>!VOLTA.includes(a[1])).forEach(([d,l])=>{const j=ids.indexOf(d);if(j<0)return;j===i+1?retas.push([i,l]):arcos.push([i,j,l])}));
    arcos.sort((a,b)=>Math.abs(a[0]-a[1])-Math.abs(b[0]-b[1]));const niv=[];
    arcos.forEach(a=>{const e=Math.min(a[0],a[1]),d=Math.max(a[0],a[1]);let k=0;while((niv[k]||[]).some(([p,q])=>e<q&&d>p))k++;(niv[k]=niv[k]||[]).push([e,d]);a.k=k});
    const topo=18+niv.length*30;let s='';
    const seta=(X,Y,r)=>`<path d="M-9 -5L0 0L-9 5" transform="translate(${X},${Y}) rotate(${r})" fill="none" stroke="currentColor" stroke-width="2"/>`;
    retas.forEach(([i,l])=>{const a=x(i)+L+8,b=x(i+1)-8,y=topo+H/2;s+=`<path d="M${a} ${y}H${b}" stroke="currentColor" stroke-width="2"/>`+seta(b,y,0);rot.push(`<span class="rot" style="left:${a}px;width:${b-a}px;bottom:calc(100% - ${y-7}px)">${l}</span>`)});
    const saida={};arcos.forEach(a=>{const [i,j,l]=a,f=j>i,y=topo-14-a.k*30,A=x(i)+L/2+(f?18:-18)+(saida[i]=(saida[i]||0)+1)*7,B=x(j)+L/2+(f?-26:26)-a.k*6*(f?1:-1);s+=`<path d="M${A} ${topo-2}V${y+8}Q${A} ${y} ${A+(f?8:-8)} ${y}H${B+(f?-8:8)}Q${B} ${y} ${B} ${y+8}V${topo-3}" fill="none" stroke="currentColor" stroke-width="1.6"/>`+seta(B,topo-3,90);rot.push(`<span class="rot arco" style="left:${(A+B)/2}px;top:${y}px">${l}</span>`)});
    return `<div class="faixa"><div class="miolo"><h3>${nome}</h3><p class="de">${de}</p></div><div class="trilho" tabindex="0" aria-label="Telas de ${nome}"><div class="tril" style="padding-top:${topo}px"><svg width="10" height="10" aria-hidden="true">${s}</svg>${rot.join('')}${ids.map(id=>{const f=T[id].vai.filter(([d,l])=>T[d].g!==g&&!VOLTA.includes(l));return `<button class="no" data-id="${id}"><span class="palco" style="display:block" inert></span><b>${T[id].n}</b>${st1(T[id])}${f.map(([d,l])=>`<small>${l}: ${T[d].n}</small>`).join('')}</button>`}).join('')}</div></div></div>`}).join('');
  $('m-mapa').querySelectorAll('.no').forEach(b=>{poe(b.firstChild,b.dataset.id);b.onclick=()=>{location.hash='prototipo';abre(b.dataset.id)}});
}

// Relógio único das animações
const rel=(f,d,fim)=>{let t0=0,vivo=true;const q=t=>{if(!vivo)return;t0=t0||t;const x=t-t0;f(Math.min(x,d));x<d?requestAnimationFrame(q):fim&&fim()};requestAnimationFrame(q);return()=>vivo=false};

// Protótipo
let atual='abertura', hist=[], ocupado=false, inn;
function ficha(id){const t=T[id];$('p-grupo').textContent=G[t.g][0];$('p-nome').textContent=t.n;$('p-nota').textContent=t.nota;$('p-st').textContent=st(t);$('p-vai').innerHTML=t.vai.map(([d,l])=>`<button data-v="${d}">${l[0].toUpperCase()+l.slice(1)}: ${T[d].n}</button>`).join('');$('p-sel').value=id;$('p-volta').disabled=!hist.length}
function abre(id){hist.push(atual);atual=id;ocupado=false;inn=poe($('palco'),id);ficha(id)}
function vai(id,tr,de,volta){
  if(ocupado||!T[id]||id===atual)return; const R=TR[tr]||TR.passo, a=inn.lastElementChild;
  if(!volta)hist.push(atual); atual=id; ficha(id);
  if(CALMO){inn=poe($('palco'),id);return}
  ocupado=true; const b=monta(id,tema);a.style.cssText='position:absolute;inset:0;z-index:1';b.style.cssText='position:absolute;inset:0;z-index:2';inn.append(b);
  const r=de&&ret(de,inn), f=R.f(a,b,r,inn,de);f(0);const meu=inn;
  rel(f,R.d+60,()=>{if(meu===inn&&atual===id){inn=poe($('palco'),id);ocupado=false}});
}
$('palco').addEventListener('click',e=>{const b=e.target.closest('[data-ir]');if(b)vai(b.dataset.ir,b.dataset.t,b,b.dataset.t==='volta')});
$('p-vai').onclick=e=>{const b=e.target.closest('[data-v]');if(!b)return;const no=inn.querySelector(`[data-ir="${b.dataset.v}"]`);vai(b.dataset.v,no?no.dataset.t:'passo',no)};
$('p-volta').onclick=()=>{const v=hist.pop();if(v)vai(v,'volta',null,true)};
$('p-zero').onclick=()=>{atual='abertura';hist=[];ocupado=false;inn=poe($('palco'),atual);ficha(atual)};
$('p-sel').innerHTML=Object.entries(G).map(([g,[nm]])=>`<optgroup label="${nm}">${ORDEM.filter(i=>T[i].g===g).map(i=>`<option value="${i}">${T[i].n}</option>`).join('')}</optgroup>`).join('');
$('p-sel').onchange=e=>abre(e.target.value);

// Movimento
const para={};
function roda(p,m,laco){para[m.id+!!laco]&&para[m.id+!!laco]();const d=document.createElement('div');d.className='in';d.inert=true;p.replaceChildren(d);const f=toca(d,m,tema);if(CALMO&&!p.dataset.pedido){f(m.d);return}para[m.id+!!laco]=rel(f,m.d+(laco?1600:0),()=>laco&&p.isConnected&&p.offsetParent&&setTimeout(()=>p.offsetParent&&roda(p,m,1),300))}
$('movs').innerHTML=MOV.map(m=>`<article data-m="${m.id}"><div class="palco"></div><h2>${m.n}</h2><p>${m.pq}</p><dl><dt>Tempo</dt><dd>${m.spec}</dd><dt>No Compose</dt><dd>${m.compose}</dd><dt>Com animações desligadas</dt><dd>${m.reduz}</dd></dl><button class="rep">Tocar de novo</button></article>`).join('');
const olho=new IntersectionObserver(es=>es.forEach(e=>{const m=MOV.find(x=>x.id===e.target.parentNode.dataset.m);if(e.isIntersecting&&!e.target._foi){e.target._foi=1;roda(e.target,m)}if(!e.isIntersecting)e.target._foi=0}),{threshold:.55});
document.querySelectorAll('#movs article').forEach(a=>{const p=a.firstChild,m=MOV.find(x=>x.id===a.dataset.m),g=()=>{p.dataset.pedido=1;roda(p,m)};a.querySelector('.rep').onclick=p.onclick=g});
function movIni(){document.querySelectorAll('#movs article').forEach(a=>{const p=a.firstChild;if(!p.firstChild)poe(p,MOV.find(x=>x.id===a.dataset.m).tela).inert=true;olho.observe(p)})}

// Sistema
const capaS=()=>{const c=$('s-cob').value/100;$('s-capa').innerHTML=`<span class="fone ${tema}" style="width:auto;height:auto;background:none;overflow:visible">${capa(c,1,250)}</span>`;$('s-cobv').textContent=c.toFixed(2).replace('.',',')+' vezes';$('s-cobt').textContent=c<1?'Falta caixa: o vermelho transborda por todos os lados.':c<1.27?'Cobre, mas aperta: o vermelho começa a aparecer nas bordas.':'Há folga: o disco cabe inteiro no quadrado.'};
const pesoS=()=>{const c=+$('s-conf').value;$('s-peso').style.cssText=peso(c);$('s-confv').textContent=c+'%'};
$('s-cob').oninput=capaS;$('s-conf').oninput=pesoS;
$('s-voz').innerHTML=Object.keys(VOZ).map(k=>`<div><p style="${vz(k)}">“${CLI[k][2]}”</p><small>${CLI[k][0]}, ${CLI[k][1]}</small></div>`).join('');

// Arena
const A=[['Falas, fatos escondidos e encerramento','tem','Já no app','Manter'],['Treinador com dica','tem','Já no app','Manter'],['Nota com citação das falas','tem','Já no app, em 100 pontos','Manter a escala nova'],['Replay e nova tentativa','tem','Já no app, melhor que no Arena','Manter'],['Voz, ritmo e vícios de fala','tem','Já no app, melhor que no Arena','Manter'],['PDF, backup e modelo por papel','tem','Já no app','Falta o aceite do PDF'],['Dificuldade','falta','Pela metade: o cliente reage igual em qualquer nível','C25, cinco níveis de verdade'],['Comparar com encontros anteriores','falta','Pela metade: só compara com a tentativa original','C26'],['Seis clientes fixos','falta','Não tem','C24, aba Clientes'],['Oito situações com missão','falta','Não tem','C24'],['Armadilhas éticas','falta','Não tem','C25'],['Régua para cobrança e prospecção','falta','Não tem','C25'],['Dois decisores na mesa','falta','Não tem','C27'],['Criar cliente e situação','falta','Não tem','C27'],['Sua nota antes e segunda opinião','falta','Não tem','C18, já planejada'],['Proposta com gancho, curva por critério, desafio semanal','falta','Não tem ou pela metade','C10, C13 e C15, já planejadas'],['Servidor, CLI e versão de PC','','Descartados em dezembro','Não trazer']];
$('t-arena').tBodies[0].innerHTML=A.map(a=>`<tr><td>${a[0]}</td><td class="${a[1]}">${a[2]}</td><td>${a[3]}</td></tr>`).join('');
$('fases').innerHTML=[['C22','Linguagem visual','Cor, letra, componentes e movimento, sem mudar o que cada tela faz.','Pronta quando os testes atuais passam, o contraste é AA em tudo e a fonte variável não perde quadros no seu celular.'],['C23','Telas redesenhadas','Da abertura aos erros, nos dois temas.','Pronta quando você aprova cada captura ao lado da referência.'],['C24','Clientes e encontros','Seis possíveis clientes, oito situações, sem gerar caso.','Pronta quando você conversa com os seis em pelo menos quatro situações, inclusive fechando o app no meio.'],['C25','Dificuldade e régua','O nível muda a paciência e o que o cliente revela. Cobrar e prospectar têm notas próprias.','Pronta quando a mesma pergunta genérica funciona no nível 1 e falha no nível 5, três vezes seguidas.'],['C26','Caderno do cliente','Ele lembra do combinado e você compara os encontros.','Pronta quando ele cita certo o encontro anterior em cinco de cinco tentativas.'],['C27','Dois na mesa e autoria','Dois decisores que discordam e clientes que você cria.','Pronta quando dez trocas saem sem fala na boca da pessoa errada.']].map(f=>`<div class="fase"><b>${f[0]}</b><div><h3>${f[1]}</h3><p>${f[2]}</p></div><p class="gg">${f[3]}</p></div>`).join('');

// Abas e tema
const VS=['mapa','prototipo','movimento','sistema','arena'];
function rota(){const h=VS.includes(location.hash.slice(1))?location.hash.slice(1):'mapa';VS.forEach(v=>$('v-'+v).hidden=v!==h);document.querySelectorAll('.abas a').forEach(a=>{const on=a.hash==='#'+h;on?a.setAttribute('aria-current','page'):a.removeAttribute('aria-current');a.querySelector('svg')?.remove();if(on)a.insertAdjacentHTML('beforeend',risco())});scrollTo(0,0);if(h==='movimento')movIni();if(h==='mapa')roda($('heroi'),MOV.find(m=>m.id==='virada'),1)}
function tudo(){mapa();inn=poe($('palco'),atual);ficha(atual);document.querySelectorAll('#movs .palco').forEach(p=>{olho.unobserve(p);p._foi=0;p.replaceChildren()});capaS();pesoS();rota()}
$('tema').onclick=()=>{tema=tema?'':'escuro';$('tema').textContent=tema?'Ver telas no claro':'Ver telas no escuro';const y=scrollY;tudo();scrollTo(0,y)};
addEventListener('hashchange',rota);tudo();
}
