// Draws the invented portraits of the people in the demo of the companion. They show nobody: everything is generated geometry.
// Usage: node portraits.mjs <companion Demo-data>
// Needs Playwright with Chromium. A person without "photo" in metadata.json has no portrait on purpose.
import fs from 'node:fs';import path from 'node:path';import {createRequire} from 'node:module'
const require=createRequire('/opt/node22/lib/node_modules/');let chromium
try{({chromium}=require('playwright'))}catch{({chromium}=await import('playwright'))}
const dir=process.argv[2],people=JSON.parse(fs.readFileSync(path.join(dir,'metadata.json'))).people.filter(p=>p.photo)
const SKIN=[['#f6d3b8','#e3ae8c'],['#e9b98f','#cf9468'],['#c98d5f','#a86d42'],['#9a6240','#784829'],['#6b4229','#4d2d1a'],['#fbe0cd','#e9b99c']]
const HAIR=['#2a1c17','#5a3521','#a2632c','#d9ab58','#15151c','#8d8f98','#7b2d26','#d8d5cf'],WEAR=['#1f3a5f','#7a2e3a','#2f5d50','#3b3355','#a4662d','#22252d','#59708a','#8c3f63']
const BACK=[['#fbb36b','#e0596b'],['#79c7d9','#2f6690'],['#b7a3e3','#5c4b93'],['#a8d5a2','#3f7d68'],['#f3d27a','#c97b3a'],['#f2a7b8','#8c4a72'],['#9fb4c9','#44556c']]
const W=400,H=600
function portrait(p,i){
 const pick=(list,k)=>list[(i*k+Math.floor(i/list.length))%list.length],[skin,shade]=pick(SKIN,5),hair=pick(HAIR,3),wear=pick(WEAR,3),[b0,b1]=pick(BACK,3),style=i%6,beard=i%5===1,glasses=i%4===2
 const long={1:'M112 250C96 90 304 90 288 250C300 350 306 410 296 452L104 452C94 410 100 350 112 250Z',4:'M116 250C104 100 296 100 284 250C290 300 290 330 280 352L120 352C110 330 110 300 116 250Z'}[style]??''
 const top={0:'M118 250C104 126 170 104 214 108C286 112 296 176 283 250C276 214 262 196 238 186C200 202 150 196 134 206C124 220 122 236 118 250Z',1:'M118 262C112 140 170 116 200 116C240 116 290 140 282 262C272 212 236 190 204 158C180 196 132 212 118 262Z',
  2:'M120 236C110 150 150 122 200 120C252 122 290 150 280 236C274 206 262 184 200 180C138 184 126 206 120 236Z',3:'M112 236C78 176 124 96 176 108C206 72 296 92 292 150C322 180 306 226 288 244C280 206 254 186 200 188C150 188 124 206 112 236Z',
  4:'M116 262C104 130 170 112 200 112C236 112 296 130 284 262C278 226 274 214 270 206L130 206C126 214 122 226 116 262Z',5:'M120 246C108 146 160 118 200 118C246 118 292 146 280 246C276 212 258 192 236 180C206 172 160 176 142 194C128 206 124 226 120 246Z'}[style]
 return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}"><defs><linearGradient id="b" x2=".4" y2="1"><stop stop-color="${b0}"/><stop offset="1" stop-color="${b1}"/></linearGradient>
 <linearGradient id="s" x2="1"><stop offset=".45" stop-color="${skin}"/><stop offset="1" stop-color="${shade}"/></linearGradient><linearGradient id="w" x2="1" y2="1"><stop stop-color="${wear}"/><stop offset="1" stop-color="#0d0f16"/></linearGradient></defs>
 <rect width="${W}" height="${H}" fill="url(#b)"/><circle cx="${90+i*47%220}" cy="150" r="190" fill="#fff" opacity=".13"/>
 ${style===5?`<circle cx="200" cy="104" r="42" fill="${hair}"/>`:''}<path d="${long}" fill="${hair}"/>
 <path d="M34 600C36 482 96 446 160 430L240 430C304 446 364 482 366 600Z" fill="url(#w)"/>
 <path d="M160 340H240V432C232 466 168 466 160 432Z" fill="${shade}"/>${i%3?`<path d="M150 432L200 520L250 432L268 444L204 566H196L132 444Z" fill="#fff" opacity=".85"/>`:''}
 <ellipse cx="118" cy="272" rx="14" ry="24" fill="${skin}"/><ellipse cx="282" cy="272" rx="14" ry="24" fill="${shade}"/>
 <path d="M120 240C120 150 280 150 280 240C282 330 250 386 200 388C150 386 118 330 120 240Z" fill="url(#s)"/>
 ${beard?`<path d="M121 282C126 352 154 396 200 398C246 396 274 352 279 282C268 318 246 326 226 324C210 316 190 316 174 324C154 326 132 318 121 282Z" fill="${hair}"/>`:''}
 <path d="${top}" fill="${hair}"/>
 <g fill="none" stroke-linecap="round"><path d="M148 238Q165 227 182 236M218 236Q235 227 252 238" stroke="${hair==='#d8d5cf'?'#8d8f98':hair}" stroke-width="7"/>
 <path d="M200 262Q190 300 200 304Q207 305 211 302" stroke="${shade}" stroke-width="5"/><path d="M174 340Q200 ${352+i%3*7} 226 340" stroke="#8f3f3a" stroke-width="7"/>
 ${glasses?'<g stroke="#1b1d26" stroke-width="5"><circle cx="165" cy="262" r="25"/><circle cx="235" cy="262" r="25"/><path d="M190 260Q200 253 210 260"/></g>':''}</g>
 <ellipse cx="166" cy="262" rx="8" ry="9" fill="#1d1a20"/><ellipse cx="234" cy="262" rx="8" ry="9" fill="#1d1a20"/><circle cx="169" cy="258" r="2.6" fill="#fff"/><circle cx="237" cy="258" r="2.6" fill="#fff"/></svg>`
}
const out=path.join(dir,'people');fs.mkdirSync(out,{recursive:true})
const browser=await chromium.launch(),page=await browser.newPage({viewport:{width:W,height:H}})
for(const [i,p] of people.entries()){await page.setContent(`<style>*{margin:0}svg{display:block}</style>${portrait(p,i)}`);await page.screenshot({path:path.join(out,`${p.photo}.jpg`),type:'jpeg',quality:82})}
await browser.close();console.log(`${people.length} portraits`)
