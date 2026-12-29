'use strict';
const $=s=>document.querySelector(s),all=s=>Array.from(document.querySelectorAll(s)),root=document.documentElement;
function pref(name,v){try{if(v===undefined)return localStorage.getItem(name);localStorage.setItem(name,v)}catch{}}
const paths={moon:'M21 13A9 9 0 0 1 11 3 9 9 0 1 0 21 13Z',sun:$('#theme path').getAttribute('d'),play:'M6 4l13 8-13 8Z',pause:'M8 5v14M16 5v14'};
function toggleIcon(id,label,symbol){$(id).setAttribute('aria-label',label);$(id+' path').setAttribute('d',paths[symbol])}
function theme(light){root.classList.toggle('light',light);toggleIcon('#theme',light?'Switch to dark mode':'Switch to light mode',light?'moon':'sun');all('meta[name=theme-color]').forEach(m=>m.content=light?'#f4f9ff':'#050d20')}
const systemDark=matchMedia('(prefers-color-scheme: dark)');
let previousDark=systemDark.matches;
function followSystem(){
 previousDark=systemDark.matches;
 root.classList.remove('manual-dark');
 theme(!previousDark);
}
followSystem();
if(systemDark.addEventListener)systemDark.addEventListener('change',followSystem);
else if(systemDark.addListener)systemDark.addListener(followSystem);
function refreshAppearance(){if(previousDark!==systemDark.matches)followSystem()}
document.addEventListener('visibilitychange',refreshAppearance);
window.addEventListener('pageshow',refreshAppearance);
$('#theme').onclick=()=>{
 const light=!root.classList.contains('light');
 root.classList.toggle('manual-dark',!light);
 theme(light);
};
const reduce=matchMedia('(prefers-reduced-motion:reduce)');
function motion(){let stop=reduce.matches||pref('motion')==='off';root.classList.toggle('still',stop);$('#motion').style.visibility=reduce.matches?'hidden':'visible';toggleIcon('#motion',stop?'Play animations':'Pause animations',stop?'play':'pause');if(stop){$('.rig').removeAttribute('style');$('.cursor').removeAttribute('style')}}
motion();reduce.addEventListener?.('change',motion);$('#motion').onclick=()=>{pref('motion',root.classList.contains('still')?'on':'off');motion()};
function menu(v){$('#nav').classList.toggle('open',v);$('#menu').setAttribute('aria-expanded',String(v))}
$('#menu').onclick=()=>menu(!$('#nav').classList.contains('open'));
document.addEventListener('click',e=>{if(!e.target.closest('#menu'))menu(false);const a=e.target.closest('a[href^="#"]');if(a)expand(a.hash)});
function expand(hash){const el=document.getElementById(hash.slice(1));if(el?.tagName==='DETAILS')el.open=true;if(hash==='#iphone')$('#signing').open=true}
expand(location.hash);addEventListener('hashchange',()=>expand(location.hash));
const links=all('nav a'), sections=links.map(a=>$(a.hash)),progress=$('.progress');
let ticking=false;
function scrollPage(){
 const total=root.scrollHeight-innerHeight;progress.style.transform='scaleX('+Math.min(1,Math.max(0,scrollY/total))+')';
 let current=sections.filter(x=>x.getBoundingClientRect().top<innerHeight*.36).length-1;
 links.forEach((a,j)=>{if(j===current)a.setAttribute('aria-current','location');else a.removeAttribute('aria-current')});ticking=false
}
addEventListener('scroll',()=>{if(!ticking){ticking=true;requestAnimationFrame(scrollPage)}},{passive:true});scrollPage();
if('IntersectionObserver'in window){
 const reveal=new IntersectionObserver(entries=>entries.forEach(e=>{if(e.isIntersecting){e.target.classList.remove('wait');reveal.unobserve(e.target)}}),{rootMargin:'80px'});
 all('.reveal').forEach(el=>{el.classList.add('wait');reveal.observe(el)});
}
if(matchMedia('(hover:hover) and (pointer:fine)').matches){
 const rig=$('.rig'),spot=$('.cursor');
 $('#overview').onpointermove=e=>{if(root.classList.contains('still'))return;rig.style.setProperty('--rx',(e.clientX/innerWidth-.5)*13+'deg');rig.style.setProperty('--ry',(.5-e.clientY/innerHeight)*9+'deg');spot.style.transform='translate('+e.pageX+'px,'+e.pageY+'px)'};
 $('#overview').onpointerleave=()=>rig.removeAttribute('style');
 all('.magnetic').forEach(b=>{b.onpointermove=e=>{if(root.classList.contains('still'))return;let r=b.getBoundingClientRect();b.style.transform='translate('+((e.clientX-r.left-r.width/2)*.06)+'px,'+((e.clientY-r.top-r.height/2)*.15)+'px)'};b.onpointerleave=()=>b.removeAttribute('style')})
}
const rail=$('.rail'),cards=all('.rail button'),viewer=$('dialog'),size=cards.length;
let selected=0,slide=0,origin;
const previews=[...['.front','.back'].map(s=>$(s)),...cards];
const wrap=(i,n=size)=>(i+n)%n;
function show(i){selected=wrap(i,previews.length);const card=previews[selected],img=card.querySelector('img');$('dialog img').src=img.src;$('dialog img').alt=img.alt;$('dialog strong').textContent=(selected<2?['Ocean dashboard · Sample data','Attendance · Sample data'][selected]:card.innerText).replace(/\n+/g,' · ');$('dialog output').textContent=(selected+1)+' / '+previews.length;if(!viewer.open){origin=document.activeElement;viewer.showModal()}}
all('[data-shot]').forEach(b=>b.onclick=()=>show(+b.dataset.shot));
$('#close').onclick=()=>viewer.close();viewer.onclose=()=>origin?.focus({preventScroll:true});
function focusSlide(j){cards.forEach((b,i)=>b.classList.toggle('chosen',i===j));$('#gallery output').textContent=(j+1)+' / '+size}
function stride(){return cards[1].offsetLeft-cards[0].offsetLeft}
rail.onscroll=()=>{if(rail.scrollWidth<=rail.clientWidth+1)return;slide=Math.max(0,Math.min(size-1,Math.round(rail.scrollLeft/stride())));$('#gallery output').textContent=(slide+1)+' / '+size};
function move(d){if(viewer.open)show(selected+d);else{slide=wrap(slide+d);focusSlide(slide);rail.scrollTo({left:stride()*slide,behavior:root.classList.contains('still')?'auto':'smooth'})}}
all('[data-dir]').forEach(b=>b.onclick=()=>move(+b.dataset.dir));
document.addEventListener('keydown',e=>{if(e.key==='Escape')menu(false);if((viewer.open||$('#gallery').contains(e.target))&&['ArrowLeft','ArrowRight'].includes(e.key)){e.preventDefault();move(e.key==='ArrowLeft'?-1:1)}});
let sx,sy;viewer.ontouchstart=e=>{sx=e.touches[0].clientX;sy=e.touches[0].clientY};viewer.ontouchend=e=>{let x=sx-e.changedTouches[0].clientX;if(Math.abs(x)>55&&Math.abs(x)>Math.abs(sy-e.changedTouches[0].clientY))move(Math.sign(x))};
async function releases(){
 const expected={"BITS-Vizag.apk": "sha256:2d450a76c8662960ee4966f14f40b08caaec69a0ae97ee418a165564bd046796", "BITS-Vizag-iOS-Unsigned.ipa": "sha256:ad26820fd1e28db1bd90ce24e92ba064fdd60ce74e5d385ab036d7fcc3b56f8e"};
 const abort=new AbortController(),timer=setTimeout(()=>abort.abort(),6000);
 try{
 const r=await fetch('https://api.github.com/repos/syantanb/bits-vizag-student-app/releases',{credentials:'omit',referrerPolicy:'no-referrer',redirect:'error',signal:abort.signal});if(!r.ok || !r.headers.get('content-type')?.includes('application/json'))return;
 const data=await r.json();if(!Array.isArray(data))return;
 for(const [id,tag,file] of [['apk','v1.2.6','BITS-Vizag.apk'],['ipa','ios-v2.0','BITS-Vizag-iOS-Unsigned.ipa']]){
 const rel=data.find(x=>x.tag_name===tag&&!x.draft&&!x.prerelease),asset=rel?.assets.find(x=>x.name===file&&x.state==='uploaded');
 if(asset&&asset.digest===expected[file]&&Number.isSafeInteger(asset.size)&&asset.size>0&&Date.parse(rel.published_at))$('#'+id).textContent=new Date(rel.published_at).toLocaleDateString('en-GB',{day:'numeric',month:'short',year:'numeric',timeZone:'Asia/Kolkata'})+' · '+(asset.size/1e6).toFixed(2)+' MB'
 }
 }catch{}finally{clearTimeout(timer)}
}
if('IntersectionObserver'in window){const once=new IntersectionObserver(es=>{if(es.some(e=>e.isIntersecting)){once.disconnect();releases()}},{rootMargin:'350px'});once.observe($('#install'))}
const versions=all('.switcher button');
versions.forEach((btn,i)=>btn.onclick=()=>{
 const img=$('.switcher img');
 img.src=i?'ocean.webp':'earlier.webp';
 img.alt=i?'Ocean Edition navigation with a blue glass background':'Earlier iPhone navigation with a dark background';
 versions.forEach(v=>v.setAttribute('aria-pressed',String(v===btn)));
});

// A browser handoff must come from the visitor's own tap.
(function instagramBrowser(ua){
 if(!/\bInstagram\b/i.test(ua))return;
 const android=/Android/i.test(ua),apple=/iPhone|iPad|iPod/i.test(ua);
 const url='https://syantanb.github.io/bits-vizag-student-app/';
 const note=document.createElement('aside');
 note.className='ig-note';
 note.setAttribute('aria-label','Open outside Instagram');
 function item(tag,text,parent=note){
   const el=document.createElement(tag);el.textContent=text;parent.append(el);return el;
 }
 const close=item('button','×');close.className='ig-dismiss';
 close.setAttribute('aria-label','Dismiss browser suggestion');
 close.onclick=()=>note.remove();
 item('strong','Viewing inside Instagram?');
 const guide=item('div','For downloads, open this site in your browser. You can also use Instagram’s ••• menu.');
 guide.setAttribute('role','status');
 const row=item('div','');row.className='ig-row';
 if(android||apple){
   const open=item('a',android?'Open in browser':'Open in Safari',row);
   open.href=android?'intent://syantanb.github.io/bits-vizag-student-app/#Intent;scheme=https;action=android.intent.action.VIEW;category=android.intent.category.BROWSABLE;S.browser_fallback_url='+encodeURIComponent(url)+';end':'x-safari-https://syantanb.github.io/bits-vizag-student-app/';
   open.onclick=()=>{guide.textContent='Still here? Tap ••• in Instagram and choose Open in external browser, or copy this link.'};
 }
 const copy=item('button','Copy link',row);
 copy.onclick=async()=>{
   try{await navigator.clipboard.writeText(url);guide.textContent='Link copied. Paste it in your preferred browser.'}
   catch{guide.textContent='Press and hold to copy the link: ';item('span',url,guide)}
 };
 document.querySelector('#overview .copy').prepend(note);
})(navigator.userAgent);

$('#copy').onclick=async()=>{
 const source='https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/altstore.json';
 const status=$('#status');
 try{
  await navigator.clipboard.writeText(source);
  status.textContent='Copied. Paste the URL in AltStore Classic under Sources, then +.';
 }catch{
  status.textContent='Select and copy this source URL: ';
  const address=document.createElement('code');
  address.textContent=source;
  status.append(address);
 }
};
