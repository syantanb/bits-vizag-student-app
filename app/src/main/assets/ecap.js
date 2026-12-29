(function (op, args) {
  const origin = 'http://115.245.45.2'
  if (location.href==='about:blank' || document.readyState==='loading') return {pending:true}
  if (location.protocol==='about:' || !document.body) return {pending:true}
  if (location.origin !== origin || !/^\/ecap\//i.test(location.pathname)) return {error:'origin'}
  const docs = []
  function visit(w) {
    try {
      if (docs.length >= 24 || (w.location.origin !== origin && w.location.href !== 'about:blank')) return
      if(w.document.readyState==="loading" || !w.document.body) return
      docs.push(w.document)
      for (let i=0;i<w.frames.length;i++) visit(w.frames[i])
    } catch (_) {}
  }
  visit(window)
  const all = (sel,d) => Array.from(d.querySelectorAll(sel))
  const visible = e => e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden'
  const clean = s => (s || '').replace(/\s+/g,' ').trim()
  const login = docs.find(d=>d.querySelector('#txtPwd2'))
  const challenge = docs.some(d=>all('[id*="captcha" i],[src*="captcha" i],input[autocomplete="one-time-code"]',d).some(visible))
  if (challenge) return {challenge:true}
  if (login) {
    if (op==='login') {
      const id=login.querySelector('#txtId2'), pwd=login.querySelector('#txtPwd2'), submit=login.querySelector('#imgBtn2')
      const allowed = url => {
        const u = new URL(url)
        return u.origin===origin && !u.username && !u.password && /^\/ecap\/default\.aspx$/i.test(u.pathname)
      }
      if (!allowed(login.URL) || !id || !submit || !pwd.form || id.form!==pwd.form || submit.form!==pwd.form ||
          !allowed(pwd.form.action) || submit.hasAttribute('formaction') ||
          submit.hasAttribute('formmethod') || submit.hasAttribute('formtarget') || pwd.form.target && pwd.form.target!=='_self' || pwd.form.method!=='post') return {error:'form'}
      if(login.__submitted) return {sent:true}
      id.value=args.roll
      pwd.value=args.secret
      login.__submitted=true
      submit.click()
      return {sent:true}
    }
    return {login:true,pending:!!login.__submitted,invalid:/invalid|incorrect|wrong password/i.test(login.body.innerText)}
  }
  const label = e => clean(e.innerText || e.alt || e.title || e.value || e.querySelector('img')?.alt)
  const controls=docs.flatMap(d=>all('a,button,input[type=button],input[type=submit],input[type=image],[onclick],[role=menuitem]',d))
    .filter(e=>!e.disabled && label(e).length>0 && label(e).length<=60)
  const key = s=>s.toLowerCase().replace(/[^a-z0-9]/g,'')
  const menu=all('#divscreens a',document).filter(e=>label(e) && label(e).length<=60)
  if(op==='menu') return {items:menu.map(label)}
  if(op==='auth' && !menu.length) return {pending:true}
  const menuNames=menu.map(e=>key(label(e)))
  if(op==='auth') return {items:menu.map(label),names:menuNames}
  if(op==='item'){
    const link=menu.find(e=>label(e)===args.title)
    if(!link) return {missing:true}
    if(link.href && !/^javascript:/i.test(link.href) && new URL(link.href).origin!==origin) return {error:'link'}
    link.click()
    return {sent:true}
  }
  if (op==='open') {
    const e=(menu.length && !args.names.includes("logout") ? menu : controls).find(e=>args.names.includes(key(label(e))))
    if (!e) return {missing:true}
    if(e.href && !/^javascript:/i.test(e.href) && new URL(e.href).origin!==origin) return {error:'link'}
    if(e.target==='_blank') e.target='_self'
    if(menu.includes(e)) for(const d of docs.slice(1)) d.__oldPage=true
    e.click()
    return {sent:true}
  }
  for(let i=docs.length-1;i>0;i--) if(docs[i].__oldPage) docs.splice(i,1)
  if(op==='profile'){
    const d=docs.find(d=>d.querySelector('#divProfile_BioData'))
    const input=d?.querySelector('input[id$=txtRollNo]')
    if(!input || !d.querySelector('#btnShow')) return {pending:true}
    if(!input.value.trim() || d.querySelector('#btnShow').disabled) return {pending:true}
    if(input.value.trim().toUpperCase()!==args.roll) return {error:'identity'}
    d.querySelector('#btnShow').click()
    return {sent:true}
  }
  if(op==='resources'){
    const d=docs.find(d=>d.querySelector('[id$=ddlResType]') && d.querySelector('#divList'))
    if(!d?.querySelector('#btnSearch')) return {pending:true}
    d.querySelector('#btnSearch').click()
    return {sent:true}
  }
  if(op==='period'){
    const mode=args.mode || 'TillNow'
    const d=docs.find(d=>d.querySelector('#radPeriod') || d.querySelector('#radTillNow'))
    if(!d) return {pending:true}
    const radio=d.querySelector('#rad'+mode)
    if(!radio || radio.disabled) return {error:'mode'}
    if(!radio.checked) radio.click()
    if(!radio.checked) return {error:'mode'}
    return {sent:true}
  }
  const date = (d,side)=>all('input:not([type=hidden])',d).find(e=>visible(e) &&
    [e.id,e.name,e.placeholder,e.labels?.[0]?.innerText].some(v=>new RegExp(side+'(date|dt)|date'+side+'|txt'+side+'$').test(key(v || ''))))
  const form=docs.find(d=>d.querySelector('#radPeriod') || d.querySelector('#radTillNow') || (date(d,'from') && date(d,'to')))
  const tables = d=>all('table',d).filter(t=>visible(t) && !t.querySelector('table')).slice(0,40)
    .map(t=>Array.from(t.rows).filter(visible).map(r=>Array.from(r.cells).flatMap(c=>[clean(c.innerText).slice(0,240),...Array(Math.min(39,c.colSpan-1)).fill('')])))
    .filter(t=>t.length && t.length<=500 && t.every(r=>r.length<=40))
  if(op==='filter'){
    if(!form) return {missing:true}
    const submit=controls.find(e=>e.ownerDocument===form && visible(e) &&
      /^(show|view|get|display|search|go|submit|generate|filter)(attendance|report|details|attendanceReport)?$/i.test(key(label(e))))
    if(!submit) return {missing:true}
    const mode=args.mode || (args.from && args.to ? 'Period' : 'TillNow')
    if((args.mode || mode==='TillNow') && !form.querySelector('#rad'+mode)?.checked) return {error:'mode'}
    const box=form.querySelector('#chkexclude')
    if(typeof args.exclude==='boolean'){
      if(!box || box.disabled || box.type!=='checkbox') return {error:'exclude'}
      if(box.checked!==args.exclude) box.click()
      if(box.checked!==args.exclude) return {error:'exclude'}
    }
    if(mode==='Monthly'){
      for(const [suffix,part] of [['ddlMonth',+args.month],['ddlYear',+args.year]]){
        const select=form.querySelector('select[id$="'+suffix+'"]')
        if(!select) return {error:'date'}
        const option=Array.from(select.options).find(o=>!o.disabled && (+o.text===part ||
          (suffix==='ddlMonth' && o.text.trim().slice(0,3).toLowerCase()===['jan','feb','mar','apr','may','jun','jul','aug','sep','oct','nov','dec'][part-1])))
          || Array.from(select.options).find(o=>!o.disabled && +o.value===part)
        if(!option) return {error:'date'}
        select.selectedIndex=option.index
        select.dispatchEvent(new Event('change',{bubbles:true}))
      }
    }
    if(mode==='Period') for(const side of ['from','to']){
      const e=date(form,side), parts=args[side].split('/')
      if(!e) return {error:'date'}
      const sep=(e.value || e.placeholder || '').includes('-')?'-':'/'
      e.value=e.type==='date'?parts.reverse().join('-'):parts.join(sep)
      for(const type of ['input','change']) e.dispatchEvent(new Event(type,{bubbles:true}))
      if(!e.value) return {error:'date'}
    }
    form.__before=JSON.stringify(tables(form))
    form.__updated=false
    form.__watch?.disconnect()
    const report=form.querySelector('#divReport') || form.body
    form.__watch=new MutationObserver(changes=>{
      if(changes.some(m=>m.target.closest?.("table") || [...m.addedNodes].some(n=>n.matches?.("table") || n.querySelector?.("table")))){
        form.__updated=true
        form.__watch.disconnect()
      }
    })
    form.__watch.observe(report,{childList:true,subtree:true})
    submit.click()
    return {sent:true}
  }
  const pages=docs.filter(d=>d.body).map(d=>{
    const rows=tables(d), body=d.body.innerText
    const bio=d.querySelector('#divProfile_BioData')
    if(bio){
      const fields=[], grades=[], history=[]
      for(const r of all('tr',bio)){
        const cells=Array.from(r.cells).map(c=>clean(c.textContent))
        for(let i=0;i+2<cells.length;i+=3){
          if(/^(RollNo|Name|Course|Branch|Department|Academic Year|Year|Semester|Section|Admission.No)$/i.test(cells[i]) && cells[i+2])
            fields.push([cells[i],cells[i+2]])
        }
      }
      const past=d.querySelector('#divProfile_Past')
      if(past){
        const cgpa=clean(past.textContent).match(/CGPA:\s*(\d+(?:\.\d+)?)/i)
        if(cgpa && +cgpa[1]<=10) fields.push(['CGPA',cgpa[1]])
        for(const t of all('table',past).filter(t=>!t.querySelector('table'))){
          const rows=Array.from(t.rows).map(r=>Array.from(r.cells).map(c=>clean(c.textContent)))
          if(rows[0]?.at(-1)==='SGPA' && rows[1]?.[0]==='Grade'){
            const gpa=rows[1].at(-1)
            if(gpa && +gpa>=0 && +gpa<=10) fields.push(['SGPA',gpa])
            for(let i=1;i<rows[0].length-1;i++) if(rows[1][i]) grades.push([rows[0][i],rows[1][i],rows[2]?.[i]||''])
          }
          if(rows[0]?.at(-1)==='Total' && rows[1]?.[0]==='Held' && rows[2]?.[0]==='Attend'){
            const semester=clean(t.parentElement.closest('tr')?.previousElementSibling?.textContent)
            if(semester && semester.length<60) history.push([semester,rows[1].at(-1),rows[2].at(-1)])
          }
        }
      }
      const sections=[]
      if(args.details){
        for(const section of all('div[id^="divProfile_"]',d)){
          const lines=[]
          for(const row of all('tr',section)){
            const cells=Array.from(row.cells).filter(c=>!c.querySelector('table')).map(c=>clean(c.textContent).slice(0,600))
            if(!cells.some(Boolean)) continue
            if(cells[1]===':'){
              for(let i=0;i+2<cells.length;i+=3) if(cells[i]) lines.push([cells[i],cells[i+2]])
            } else lines.push(cells)
          }
          const plain=clean(section.textContent)
          if(!lines.length && plain) lines.push([plain.slice(0,2000)])
          if(lines.length) sections.push({id:section.id.slice(11),lines:lines.slice(0,500)})
        }
      }
      return {fields,grades,history,sections,noBacklogs:/student have no backlogs/i.test(d.querySelector('#divProfile_Backlogs')?.textContent||''),text:'',tables:[]}
    }
    const labelled=(re)=>all("[id]",d).find(e=>re.test(e.id) && visible(e))?.innerText
    const roll=labelled(/lbl(roll_?(no)?|regno)$/i)
    const name=labelled(/lbl_?(student|stud)?name$/i)
    const fields=roll && name ? "Roll No :\t"+clean(roll)+"\nStudent Name :\t"+clean(name)+"\n" : ""
    return {
      text:fields+body.slice(0,8000), tables:rows,
      assignments:!!d.querySelector('#divAssignments'),pending:!!d.querySelector('#divAssign'),
      library:!!d.querySelector('#divbooks'),resources:!!d.querySelector('#divList'),
      source:d.location.pathname,
      timetable:!!d.querySelector('#divTimeTable'),report:clean(d.querySelector('#divReport')?.innerText).slice(0,1500),
      changed:d.__updated || d.__before!==JSON.stringify(rows),
      mode:d.querySelector('input[id^=rad]:checked')?.id,exclude:d.querySelector('#chkexclude')?.checked,
      from:date(d,'from')?.value,to:date(d,'to')?.value,
      empty:/\bno (?:attendance )?(?:records|data) (?:available|found)\b/i.test(body)
    }
  })
  return {pages, names:menu.length?menuNames:controls.map(e=>key(label(e))).slice(0,400)}
})
