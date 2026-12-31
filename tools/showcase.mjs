// Draws the product panels of the README from real app screens: node tools/showcase.mjs <folder with fonts> <folder with screens in en/ and nl/> [panel…]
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
 bundle:{glow:['#7a2a3c','#b0672f'],phones:['film','streams'],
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
  en:['No subscription?<br>Try it anyway.','One tap fills the app with 49 films, 15 series and 14 channels. No account needed, and one more tap fetches the video.'],
  nl:['Geen abonnement?<br>Probeer het toch.','Eén tik vult de app met 49 films, 15 series en 14 zenders. Zonder account, en met nog een tik heb je ook de video.']},
 watch:{glow:['#0f7f94','#0d7a55'],phones:['watch-choose','watch-call'],
  en:['Start here.<br>Finish there.','Battery empty? Send the film to the tablet. It asks once, and goes on at the same minute.'],
  nl:['Hier beginnen.<br>Daar verder.','Accu leeg? Stuur de film naar de tablet. Die vraagt het één keer, en gaat verder op dezelfde minuut.']},
 subtitles:{glow:['#8a5a1e','#23305e'],phones:['subtitles','subtitles-settings'],
  en:['Your language.<br>Even when the<br>stream has none.','One tap finds subtitles that fit the film. In the player, and on the TV.'],
  nl:['Jouw taal.<br>Ook als de<br>stream die niet heeft.','Eén tik vindt ondertitels die bij de film passen. In de speler, en op de tv.']},
 accounts:{glow:['#3a4fae','#0f7f94'],phones:['accounts-sources','accounts-film'],
  en:['Two accounts.<br>One clean<br>catalog.','Two accounts at one provider? Every stream shows once, and plays through the account that has room.'],
  nl:['Twee accounts.<br>Eén nette<br>catalogus.','Twee accounts bij één provider? Elke stream staat er één keer, en speelt via het account met plek.']},
 cast:{glow:['#7a2a3c','#4b2fb0'],phones:['cast','person'],
  en:['“Where do<br>I know them<br>from?”','Tap the face. All their films and series, and how many you already have.'],
  nl:['“Waar ken ik<br>die van?”','Tik op het gezicht. Alle films en series, en hoeveel je er al hebt.']},
 library:{glow:['#4b2fb0','#1c5f8f'],phones:['library','film'],
  en:['Never look<br>for it again.','What you started, starred and saved for later, in one tab. Each person has their own.'],
  nl:['Nooit meer<br>zoeken.','Wat je begon, een ster gaf en bewaarde voor later, in één tabblad. Voor ieder apart.']},
 timemachine:{glow:['#5a2f6e','#0f7f94'],phones:['timeline','movies'],
  en:['See what<br>your provider<br>changed.','New, changed, gone or back again. Day by day, after every synchronization.'],
  nl:['Zie wat je<br>provider heeft<br>veranderd.','Nieuw, gewijzigd, weg of weer terug. Dag voor dag, na elke synchronisatie.']},
 profiles:{glow:['#0d7a55','#3a4fae'],phones:['profiles','library'],
  en:['One app.<br>Everybody<br>their own.','Own history, own library, own preferences. The sources are shared.'],
  nl:['Eén app.<br>Ieder zijn<br>eigen.','Eigen geschiedenis, eigen bibliotheek, eigen voorkeuren. De bronnen zijn gedeeld.']},
 settings:{glow:['#23305e','#4b2fb0'],phones:['settings','settings-preferences'],
  en:['Seven groups.<br>No maze.','Open a group, tap a subject, done. The version and the explanation are on top.'],
  nl:['Zeven groepen.<br>Geen doolhof.','Open een groep, tik op een onderwerp, klaar. De versie en de uitleg staan bovenaan.']},
 help:{glow:['#0f7f94','#23305e'],phones:['settings','help-pick'],
  en:['Not sure?<br>Just tap it.','Switch on Explanation and tap anything on the screen. The app tells you what it does.'],
  nl:['Geen idee?<br>Tik het aan.','Zet Uitleg aan en tik iets aan op het scherm. De app vertelt wat het doet.']},
 lists:{glow:['#b0672f','#5a2f6e'],phones:['lists','birthday'],
  en:['What shall<br>we watch<br>tonight?','Trending, new, by genre, or out on this very day. With what you already have.'],
  nl:['Wat kijken<br>we vanavond?','Trending, nieuw, per genre, of vandaag jarig. Met wat je al hebt.']},
 cinema:{glow:['#1c5f8f','#4b2fb0'],phones:['rails','movies','series'],
  en:['Your list.<br>Now a cinema.','One film in the spotlight, rows of posters below, and nothing that jumps around.'],
  nl:['Je lijst.<br>Nu een<br>bioscoop.','Eén film in de schijnwerpers, rijen met posters eronder, en niets dat verspringt.']},
 sync:{glow:['#0d7a55','#0f7f94'],phones:['film','sync-done'],
  en:['Confirm once.<br>Known<br>everywhere.','One press, and your own devices recognise the film too. Directly, without a server.'],
  nl:['Eén keer<br>bevestigen.<br>Overal bekend.','Eén druk, en ook je andere toestellen herkennen de film. Rechtstreeks, zonder server.']},
 start:{glow:['#0d7a55','#4b2fb0'],phones:['started','movies'],
  en:['Installed.<br>Filled.<br>Watching.','Add your own source or the demo. StreamCore does the tidying.'],
  nl:['Geïnstalleerd.<br>Gevuld.<br>Kijken.','Voeg je eigen bron of de demo toe. StreamCore ruimt het op.']},
 privacy:{glow:['#0d7a55','#23305e'],phones:['settings-addons','settings'],
  en:['Yours.<br>And it stays<br>that way.','No account, no ads, no tracking. Everything that asks something outside is a switch, and starts off.'],
  nl:['Van jou.<br>En dat<br>blijft zo.','Geen account, geen reclame, geen tracking. Alles wat iets buiten je toestel vraagt, is een schakelaar en begint uit.']},
 tvscreen:{glow:['#23305e','#0f7f94'],phones:['tv-pick','tv-remote'],
  en:['The big screen.<br>Your phone is<br>the remote.','Pick the TV, press play. Pause, volume and subtitles stay in your hand.']},
 offline:{glow:['#0f7f94','#4b2fb0'],phones:['offline-film-ready','offline-library','travel-kids'],
  en:['On the road<br>without<br>internet.','Ready before you leave, with a simple screen for the children.']},
 trailers:{glow:['#a33a4a','#1f3f7a'],phones:['film','own-trailers'],
  en:['Trailers.<br>On your terms.','Every source is off until you switch it on. The search stays on your device.']},
 sources:{glow:['#1c5f8f','#0d7a55'],phones:['started','rails'],
  en:['Subscription in.<br>Library out.','An account, a playlist or a single stream. You choose what to fetch; the tidying is done for you.'],
  nl:['Abonnement erin.<br>Bibliotheek eruit.','Een account, een afspeellijst of een losse stream. Jij kiest wat je ophaalt; opruimen gaat vanzelf.']},
 search:{glow:['#3a4fae','#7a2a3c'],phones:['search-Asfal','film'],
  en:['Type it.<br>Find it.','Words in any order, in any language, and straight to the film you mean.'],
  nl:['Typ het.<br>Vind het.','Woorden in elke volgorde, in elke taal, en meteen bij de film die je bedoelt.']},
 language:{glow:['#0f7f94','#4b2fb0'],phones:['en/film','nl/film'],
  en:['English?<br>Nederlands?<br>Both.','One tap changes the whole app. The titles of your provider stay as they are.'],
  nl:['English?<br>Nederlands?<br>Allebei.','Eén tik verandert de hele app. De titels van je provider blijven zoals ze zijn.']},
 ratings:{glow:['#b0672f','#23305e'],phones:['rating-film','rating-order'],
  en:['The score<br>you trust,<br>on top.','More than one source? Put your favourite first. The next one fills the gaps.'],
  nl:['Het cijfer<br>dat jij vertrouwt,<br>bovenaan.','Meer dan één bron? Zet je favoriet vooraan. De volgende vult de gaten.']},
 failover:{glow:['#a33a4a','#0d7a55'],phones:['streams','film'],
  en:['A stream breaks.<br>Your evening<br>does not.','Another version of the same film takes over, and goes on where you were.'],
  nl:['De stream valt weg.<br>Je avond niet.','Een andere versie van dezelfde film neemt het over, en gaat verder waar je was.']},
}
/** A panel in Dutch shows the Dutch app: <folder with screens>/nl. Screens that exist once may stand in the folder itself. */
const screen=(name,lang)=>[path.join(screens,lang,name+'.png'),path.join(screens,name+'.png')].find(f=>fs.existsSync(f)) ?? (()=>{throw Error(`No screen ${name} in ${lang}`)})()
const phone=(name,i,n,h,lang)=>{const mid=(n-1)/2,side=n===3?Math.abs(i-mid):0,w=h*411/891
 return `<div class="phone" style="width:${w}px;height:${h}px;z-index:${10-side};transform:translateY(${n===2?(i?34:-34):side?46:0}px) scale(${side?.86:1});margin:0 ${n===3?-w*.045:16}px"><img src="${data(screen(name,lang),'image/png')}"></div>`}
const page=(p,lang)=>{const [W,H]=p.size??[1600,800],[title,text,chips]=p[lang],h=H*(p.size?.82:p.phones.length===3?.82:.84)
 return `<!doctype html><style>${font('inter',400)}${font('inter',800)}
*{box-sizing:border-box;margin:0}body{width:${W}px;height:${H}px;overflow:hidden;font-family:Showcase;color:#fff;background:radial-gradient(900px 700px at 78% 30%,${p.glow[0]}cc,transparent 70%),radial-gradient(800px 700px at 40% 110%,${p.glow[1]}aa,transparent 70%),#08080f}
main{display:flex;height:100%;align-items:center;padding-left:86px}section{width:${p.phones.length===3?520:640}px;flex:none;position:relative;z-index:20}
h1{font-weight:800;font-size:${p.phones.length===3?68:76}px;line-height:1.04;letter-spacing:-.035em}p{font-size:29px;line-height:1.42;color:#d5d6e6;margin-top:28px}
.chips{display:flex;gap:12px;margin-top:34px}.chips span{border:1.5px solid #ffffff44;background:#ffffff14;border-radius:99px;padding:11px 20px;font-size:21px;white-space:nowrap}
.logo{width:92px;border-radius:22px;margin-bottom:30px;display:block}.stage{flex:1;display:flex;justify-content:center;align-items:center}
.phone{flex:none;border-radius:44px;padding:9px;background:linear-gradient(145deg,#5b5c70,#17171f 40%,#2d2e3b);box-shadow:0 40px 90px #000c,0 0 0 1px #ffffff1c}.phone img{width:100%;height:100%;object-fit:cover;object-position:top;border-radius:36px;display:block}
</style><main><section>${p.size?`<img class="logo" src="${logo}">`:''}<h1>${title}</h1><p>${text}</p>${chips?`<div class="chips">${chips.map(c=>`<span>${c}</span>`).join('')}</div>`:''}</section><div class="stage">${p.phones.map((n,i)=>phone(n,i,p.phones.length,h,lang)).join('')}</div></main>`}
const browser=await chromium.launch()
await Promise.all(Object.entries(panels).filter(([k])=>!only.length||only.includes(k)).flatMap(([k,p])=>['en','nl'].filter(l=>p[l]).map(async lang=>{
 const [width,height]=p.size??[1600,800],tab=await browser.newPage({viewport:{width,height}}),dir=path.join(out,lang),png=path.join(dir,k+'.png')
 fs.mkdirSync(dir,{recursive:true});await tab.setContent(page(p,lang));await tab.evaluate(()=>document.fonts.ready);await tab.screenshot({path:png});await tab.close()
 execFileSync('python3',['-c','import sys;from PIL import Image;Image.open(sys.argv[1]).convert("RGB").save(sys.argv[1][:-3]+"webp",quality=86,method=6)',png]);fs.unlinkSync(png)
})))
await browser.close()
