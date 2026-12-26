// Draws the product panels of the README from real app screens: node tools/showcase.mjs <folder with fonts> <folder with screens> [panel…]
// The screens come from the demo provider; docs/demo-provider.md tells how to take them. Needs Playwright with Chromium.
import {createRequire} from 'node:module'
import {execFileSync} from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
const {chromium}=createRequire(import.meta.url)('playwright')
const [fonts,screens,...only]=process.argv.slice(2),out=path.resolve(import.meta.dirname,'../docs/images/showcase')
const data=(f,t)=>`data:${t};base64,${fs.readFileSync(f).toString('base64')}`
const font=(n,w)=>`@font-face{font-family:Showcase;font-weight:${w};src:url(${data(path.join(fonts,'@fontsource',n,'files',`${n}-latin-${w}-normal.woff2`),'font/woff2')})}`
const logo=data(path.resolve(import.meta.dirname,'../docs/branding/streamcore-logo.webp'),'image/webp')
const panels={
 hero:{size:[1600,900],glow:['#4b2fb0','#0f7f94'],phones:['film','movies','swipe-match'],
  en:['IPTV,<br>the way it<br>should be.','Your own subscriptions, as rich as a streaming service.',['Powerful','No ads','No nonsense']],
  nl:['IPTV,<br>the way it<br>should be.','Je eigen abonnementen, zo rijk als een streamingdienst.',['Krachtig','Geen reclame','Geen onzin']]},
 bundle:{glow:['#7a2a3c','#b0672f'],phones:['search-Asfal','streams'],
  en:['Six streams.<br>One film.','Every language and quality in one place. StreamCore picks the best one and tells you why. You can always choose yourself.'],
  nl:['Zes streams.<br>Eén film.','Elke taal en kwaliteit op één plek. StreamCore kiest de beste en vertelt waarom. Zelf kiezen kan altijd.']},
 order:{glow:['#1c5f8f','#b85a86'],phones:['time-year','time-story'],
  en:['The whole story.<br>In the right order.','See every film of a series, by release or by the timeline of the story. And exactly which one you miss.'],
  nl:['Het hele verhaal.<br>Op volgorde.','Alle films van een reeks, op jaartal of op de tijdlijn van het verhaal. En precies welke je mist.']},
 together:{glow:['#0d7a55','#4b2fb0'],phones:['swipe-lobby','swipe-card','swipe-result'],
  en:['Stop scrolling.<br>Start swiping.','Everybody swipes on their own device. What you all like is a match.'],
  nl:['Niet scrollen.<br>Swipen.','Iedereen swipet op een eigen toestel. Wat jullie allemaal leuk vinden, is een match.']},
 series:{glow:['#3a4fae','#23305e'],phones:['serie','episodes'],
  en:['Pick up<br>right where<br>you left off.','Seasons, episodes and your progress on one page. With the next episode ready to go.'],
  nl:['Verder waar je<br>gebleven was.','Seizoenen, afleveringen en je voortgang op één pagina. Met de volgende aflevering al klaar.']},
 tv:{glow:['#0f7f94','#1f3f7a'],phones:['tv','guide'],
  en:['What’s on<br>right now?','All your channels with the current programme, and a guide that you can search.'],
  nl:['Wat is er<br>nu op tv?','Al je zenders met het programma van nu, en een gids waarin je kunt zoeken.']},
 addon:{glow:['#b3541e','#4b2fb0'],phones:['alone','film'],
  en:['Works alone.<br>Shines together.','Left: StreamCore with only your provider. Right: the same film with the optional Metadata Companion. You decide.'],
  nl:['Werkt alleen.<br>Straalt samen.','Links: StreamCore met alleen je provider. Rechts: dezelfde film met de optionele Metadata Companion. Jij kiest.']},
 demo:{glow:['#5b3fd0','#0f7f94'],phones:['start','started'],
  en:['No subscription?<br>Try it anyway.','One tap fills the app with 49 films, 15 series and 14 channels. Offline, without an account, all inside the APK.'],
  nl:['Geen abonnement?<br>Probeer het toch.','Eén tik vult de app met 49 films, 15 series en 14 zenders. Offline, zonder account, helemaal in de APK.']},
}
const phone=(name,i,n,h)=>{const mid=(n-1)/2,side=n===3?Math.abs(i-mid):0,w=h*411/891
 return `<div class="phone" style="width:${w}px;height:${h}px;z-index:${10-side};transform:translateY(${n===2?(i?34:-34):side?46:0}px) scale(${side?.86:1});margin:0 ${n===3?-w*.045:16}px"><img src="${data(path.join(screens,name+'.png'),'image/png')}"></div>`}
const page=(p,lang)=>{const [W,H]=p.size??[1600,800],[title,text,chips]=p[lang],h=H*(p.size?.82:p.phones.length===3?.82:.84)
 return `<!doctype html><style>${font('inter',400)}${font('inter',800)}
*{box-sizing:border-box;margin:0}body{width:${W}px;height:${H}px;overflow:hidden;font-family:Showcase;color:#fff;background:radial-gradient(900px 700px at 78% 30%,${p.glow[0]}cc,transparent 70%),radial-gradient(800px 700px at 40% 110%,${p.glow[1]}aa,transparent 70%),#08080f}
main{display:flex;height:100%;align-items:center;padding-left:86px}section{width:${p.phones.length===3?520:640}px;flex:none;position:relative;z-index:20}
h1{font-weight:800;font-size:${p.phones.length===3?68:76}px;line-height:1.04;letter-spacing:-.035em}p{font-size:29px;line-height:1.42;color:#d5d6e6;margin-top:28px}
.chips{display:flex;gap:12px;margin-top:34px}.chips span{border:1.5px solid #ffffff44;background:#ffffff14;border-radius:99px;padding:11px 20px;font-size:21px;white-space:nowrap}
.logo{width:92px;border-radius:22px;margin-bottom:30px;display:block}.stage{flex:1;display:flex;justify-content:center;align-items:center}
.phone{flex:none;border-radius:44px;padding:9px;background:linear-gradient(145deg,#5b5c70,#17171f 40%,#2d2e3b);box-shadow:0 40px 90px #000c,0 0 0 1px #ffffff1c}.phone img{width:100%;height:100%;object-fit:cover;object-position:top;border-radius:36px;display:block}
</style><main><section>${p.size?`<img class="logo" src="${logo}">`:''}<h1>${title}</h1><p>${text}</p>${chips?`<div class="chips">${chips.map(c=>`<span>${c}</span>`).join('')}</div>`:''}</section><div class="stage">${p.phones.map((n,i)=>phone(n,i,p.phones.length,h)).join('')}</div></main>`}
const browser=await chromium.launch()
await Promise.all(Object.entries(panels).filter(([k])=>!only.length||only.includes(k)).flatMap(([k,p])=>['en','nl'].map(async lang=>{
 const [width,height]=p.size??[1600,800],tab=await browser.newPage({viewport:{width,height}}),dir=path.join(out,lang),png=path.join(dir,k+'.png')
 fs.mkdirSync(dir,{recursive:true});await tab.setContent(page(p,lang));await tab.evaluate(()=>document.fonts.ready);await tab.screenshot({path:png});await tab.close()
 execFileSync('python3',['-c','import sys;from PIL import Image;Image.open(sys.argv[1]).convert("RGB").save(sys.argv[1][:-3]+"webp",quality=86,method=6)',png]);fs.unlinkSync(png)
})))
await browser.close()
