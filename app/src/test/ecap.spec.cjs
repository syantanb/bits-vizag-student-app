// Run with Playwright, a Chromium executable and the synthetic login form.
const {chromium}=require('playwright')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const production=fs.readFileSync('app/src/main/assets/ecap.js','utf8')
;(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROMIUM})
 try {
  const page=await browser.newPage()
  const origin='http://127.0.0.1:8877'
  // Keep Chrome's synthetic navigation local. Only the in-memory fixture gets this origin.
  const script=production.replace("const origin = 'http://115.245.45.2'", "const origin = '"+origin+"'")
  assert.notEqual(script,production)
  const url=origin+'/ecap/Default.aspx'
  // All network traffic is intercepted, including any form POST.
  await page.route('**/*',route=>route.request().url()===url && route.request().method()==='GET' ?
    route.fulfill({body:'<form method="post"><input id="txtId2"><input type="password" id="txtPwd2"><button id="imgBtn2">Go</button></form><input id="txtPwd1">',contentType:'text/html'}):route.abort())
  await page.goto(url)
  assert.equal((await page.evaluate(production+"('login',{})")).error,'origin')
  const call=(op='snapshot',args={})=>page.evaluate(script+'('+JSON.stringify(op)+','+JSON.stringify(args)+')')
  assert.equal((await call()).login,true)
  for (const [selector,attr,value] of [['form','action','/outside'],['form','action','https://example.invalid/'],['#imgBtn2','formaction','/elsewhere'],['#imgBtn2','formmethod','get']]) {
    await page.locator(selector).evaluate((el,[k,v])=>el.setAttribute(k,v),[attr,value])
    assert.equal((await call('login',{roll:'TEST',secret:'fixture'})).error,'form')
    assert.equal(await page.inputValue('#txtPwd2'),'')
    await page.locator(selector).evaluate((el,k)=>el.removeAttribute(k),attr)
  }
  await page.evaluate(()=>document.querySelector('#imgBtn2').onclick=e=>{e.preventDefault();window.clicked=true})
  assert.equal((await call('login',{roll:'TEST',secret:require('crypto').randomUUID()})).sent,true)
  assert.equal(await page.evaluate(()=>window.clicked && document.querySelector('#txtId2').value==='TEST' && !document.querySelector('#txtPwd1').value),true)
  assert.equal((await call('auth')).pending,true)
  await page.setContent('<input type="password" id="txtPwd2">Incorrect password')
  assert.equal((await call('auth')).invalid,true)
  assert.equal((await call('open',{names:['attendance']})).login,true)
  await page.setContent('<div id="divscreens"><a href="https://example.invalid/">Profile</a></div>')
  assert.equal((await call('item',{title:'Profile'})).error,'link')
  assert.equal((await call('open',{names:['profile']})).error,'link')
  await page.setContent('<div id="divscreens"></div>')
  assert.equal((await call('auth')).pending,true)
  await page.setContent('<div id="divscreens"><a>PROFILE</a><a>ATTENDANCE</a></div>')
  assert.deepEqual((await call('auth')).names,['profile','attendance'])
  await page.setContent('<input id="txtRollNo"><button id="btnShow">Show</button><div id="divProfile_BioData"></div>')
  assert.equal((await call('profile',{roll:'TEST'})).pending,true)
  await page.fill('#txtRollNo','TEST')
  assert.equal((await call('profile',{roll:'TEST'})).sent,true)
  console.log('Synthetic student form, delayed menu and incomplete profile passed, submission suppressed')
  await page.setContent('<a href="javascript:__doPostBack()">Attendance</a><script>function __doPostBack(){window.called=true}</script><iframe></iframe>')
  assert.equal((await call('open',{names:['attendance']})).sent,true)
  await page.waitForFunction(()=>window.called)
  await page.frames()[1].setContent('<input id="txtFromDate"><input id="txtToDate"><button onclick="setTimeout(()=>document.querySelector(\'table\').innerHTML=\'<tr><td>A</td></tr>\',250)">Show</button><table></table>')
  // about:blank inherits the parent origin but has a distinct location.origin.

  assert.equal((await call('filter',{from:'01/02/2026',to:'02/02/2026'})).sent,true)
  assert.equal((await call()).pages[1].changed,false)
  await page.frames()[1].waitForSelector("td")
  const result=(await call()).pages[1]
  assert.equal(result.changed,true)
  assert.equal(result.to,'02/02/2026')
  assert.equal(result.tables[0][0][0],'A')
  await page.setContent('<div id="divProfile_BioData" hidden><table><tr><td>RollNo</td><td>:</td><td>TEST</td></tr><tr><td>Name</td><td>:</td><td>Fixture</td></tr></table></div><input id="txtRollNo" value="TEST"><button id="btnShow">Show</button>')
  assert.deepEqual((await call()).pages[0].fields,[['RollNo','TEST'],['Name','Fixture']])
  assert.equal((await call('profile',{roll:'OTHER'})).error,'identity')
  for (const [roll,department,semester,section] of [
    ['TEST-01','Civil Engineering','Semester 1','A'],
    ['TEST-02','Electrical Engineering','Semester 7','C']
  ]){
    const fields=[['RollNo',roll],['Name','Synthetic student'],['Department',department],
      ['Semester',semester],['Section',section]]
    await page.setContent('<div id="divProfile_BioData"><table>'+
      fields.map(([k,v])=>'<tr><td>'+k+'</td><td>:</td><td>'+v+'</td></tr>').join('')+
      '</table></div><input id="txtRollNo" value="'+roll+'"><button id="btnShow">Show</button>')
    assert.deepEqual((await call()).pages[0].fields,fields)
    assert.equal((await call('profile',{roll:'OTHER'})).error,'identity')
  }
  await page.setContent('<input type="radio" id="radPeriod"><input id="txtFromDate"><input id="txtToDate"><div id="divReport"><table><tr><td colspan="2">TOTAL</td><td>2</td></tr></table></div>')
  assert.equal((await call('period',{mode:'Period'})).sent,true)
  assert.equal(await page.isChecked('#radPeriod'),true)
  assert.deepEqual((await call()).pages[0].tables[0][0],['TOTAL','','2'])
  assert.equal((await call('filter',{mode:'Period',exclude:true})).missing,true)
  await page.setContent('<input id="radPeriod" type="radio" name="range"><input id="radTillNow" type="radio" name="range"><input id="radMonthly" type="radio" name="range"><input id="txtFromDate"><input id="txtToDate"><input id="chkexclude" type="checkbox"><select id="ddlMonth"><option>January</option><option>February</option></select><select id="ddlYear"><option>2025</option><option>2026</option></select><button id="btnShow">Show..</button><div id="divReport"></div>')
  await page.evaluate(()=>document.querySelector('#btnShow').onclick=()=>{
    document.querySelector('#divReport').innerHTML='<table><tr><td>'+(document.querySelector('#chkexclude').checked?'filtered':'all')+'</td></tr></table>'
  })
  for(const mode of ['Period','Monthly','TillNow']){
    assert.equal((await call('period',{mode})).sent,true)
    for(const exclude of [true,false]){
      assert.equal((await call('filter',{mode,exclude,month:2,year:2026,from:'01/02/2026',to:'02/02/2026'})).sent,true)
      const report=(await call()).pages[0]
      assert.equal(report.mode,'rad'+mode)
      assert.equal(report.exclude,exclude)
      assert.equal(report.report,exclude?'filtered':'all')
      assert.ok(report.changed)
    }
  }
  assert.equal(await page.inputValue('#ddlMonth'),'February')
  assert.equal(await page.inputValue('#ddlYear'),'2026')
  await page.evaluate(()=>document.querySelector('#chkexclude').disabled=true)
  assert.equal((await call('filter',{mode:'TillNow',exclude:true})).error,'exclude')
  // Till now must work even if ECAP omits both date fields.
  await page.setContent('<input id="radTillNow" type="radio"><input id="chkexclude" type="checkbox"><button id="btnShow">Show</button>')
  assert.equal((await call('period')).sent,true)
  assert.equal(await page.isChecked('#radTillNow'),true)
  assert.equal((await call('filter',{exclude:false})).sent,true)
  await page.setContent('<div id="divbooks">No issue books</div>')
  assert.equal((await call()).pages[0].library,true)
  await page.setContent('<input id="captcha">')
  assert.equal((await call()).challenge,true)
  console.log('Synthetic postback, asynchronous filter, DOM and challenge checks passed')
 } finally {await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
