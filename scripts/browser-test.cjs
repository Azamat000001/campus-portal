const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const base = 'http://127.0.0.1:18765';
// Compare computed sRGB foregrounds against the composite of ancestor backgrounds.
function contrast(el, focus) {
  const rgb = color => color.match(/[\d.]+/g).map(Number);
  const blend = (fg,bg) => fg.slice(0,3).map((v,i)=>bg[i]+(v-bg[i])*(fg[3]??1));
  const light = c => c.map(v=>v/255).map(v=>v<=0.04045?v/12.92:((v+0.055)/1.055)**2.4)
    .reduce((sum,v,i)=>sum+v*[0.2126,0.7152,0.0722][i],0);
  const style=getComputedStyle(el);
  if(focus && (style.outlineStyle==='none'||!parseFloat(style.outlineWidth))) return 0;
  let bg=[255,255,255];
  const layers=[];
  for(let node=focus?el.parentElement:el;node;node=node.parentElement)
    layers.unshift(rgb(getComputedStyle(node).backgroundColor));
  for(const layer of layers) bg=blend(layer,bg);
  const a=light(bg), b=light(blend(rgb(focus?style.outlineColor:style.color),bg));
  return (Math.max(a,b)+0.05)/(Math.min(a,b)+0.05);
}

async function dashboardMatrix(p, role) {
  const mode=p.locator('#themeMode');
  const stat=p.locator('#view .stat').first();
  await mode.selectOption('system');
  for(const colorScheme of ['dark','light']) {
    await p.emulateMedia({colorScheme,reducedMotion:'reduce'});
    await p.waitForSelector('html[data-theme='+colorScheme+']');
  }
  for(const theme of ['light','dark']) {
    await p.emulateMedia({colorScheme:theme==='light'?'dark':'light'});
    await mode.selectOption(theme);
    await p.reload();
    await stat.waitFor();
    assert.equal(await mode.inputValue(),theme);
    assert.equal(await p.locator('html').getAttribute('data-theme'),theme);
    for(const width of [320,390,768,1024,1440,1920]) {
      const label=[role,theme,width].join(' ');
      await p.setViewportSize({width,height:width<768?844:1050});
      await p.evaluate(async()=>{await document.fonts.ready; window.scrollTo(0,0)});
      assert(await stat.isVisible(),label);
      assert(await stat.evaluate(el=>{
        const rect=el.getBoundingClientRect();
        return rect.left>=-1 && rect.right<=innerWidth+1 && rect.top<innerHeight;
      }),label+' first metric outside viewport');
      assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),label+' horizontal overflow');
      if(width===1440) {
        await p.screenshot({path:'docs/screenshots/'+role+'-'+theme+'.png',animations:'disabled'});
        const button=p.locator('button[data-page=overview]');
        await button.focus();
        await p.keyboard.press('Tab');
        await p.keyboard.press('Shift+Tab');
        assert(await button.evaluate(el=>el.matches(':focus-visible')),label+' keyboard focus');
        for(const [element,focus,min] of [[button,true,3],[button,false,4.5],[mode,false,4.5]]) {
          const ratio=await element.evaluate(contrast,focus);
          assert(ratio>=min,label+' '+(focus?'focus':'text')+' contrast '+ratio+' required '+min);
        }
      }
    }
    console.log('PASS',role,theme,'six dashboard widths, contrast, keyboard and persistence');
  }
}

async function main() {
  assert.equal(process.env.DB_URL, 'jdbc:postgresql://localhost:5432/campus_portal_test?currentSchema=browserqa');
  const browser = await chromium.launch({channel:'msedge'});
  try {
    const errors = [];
    async function page(width=1366) {
      const p = await browser.newPage({viewport:{width,height:850}});
      p.setDefaultTimeout(5000);
      p.on('pageerror', e=>errors.push(e.message));
      p.on('response', r=>{if(r.status()>=500) errors.push(r.url())});
      await p.goto(base);
      return p;
    }
    async function api(p,path,code=200,data,method='POST') {
      const req=p.request;
      let headers={};
      if(data) {
        const csrf=await (await req.get(base+'/api/auth/csrf')).json();
        headers[csrf.headerName]=csrf.token;
      }
      const res=await req.fetch(base+'/api/'+path,{method:data?method:'GET',data,headers});
      if(code) assert.equal(res.status(),code,path+' returned '+res.status());
      return res;
    }
    async function login(user,password,role,width) {
      const p=await page(width);
      await p.fill('#username',user);
      await p.fill('#password',password);
      await p.click('.login-submit');
      await p.waitForSelector('#appShell:visible');
      const me=await (await api(p,'auth/me')).json();
      assert.equal(me.role,role);
      await p.waitForLoadState('networkidle');
      console.log(role, 'dashboard', await p.locator('#view').innerText().then(t=>t.slice(0,40)));
      assert(await p.locator('#view .stat').first().isVisible());
      assert(await p.locator('#view').evaluate(el=>el.getBoundingClientRect().left<innerWidth));
      assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      await p.screenshot({path:'target/'+role+'.png'});
      return p;
    }
    const anon=await page();
    const about=await page(1440);
    const aboutResponse=await about.goto(base+'/about');
    assert.equal(aboutResponse.status(),200);
    assert.match(aboutResponse.headers()['content-security-policy'],/frame-ancestors 'none'/);
    assert.equal(await about.locator('html').getAttribute('lang'),'en');
    assert.equal(await about.locator('main > section').count(),9);
    assert.match(await about.locator('main').innerText(),/fictional brands/);
    assert.equal((await about.request.get(base+'/api/admin/structure')).status(),403);
    assert.equal((await about.request.post(base+'/api/support/chat',{data:{message:'Contact'}})).status(),403);
    await about.keyboard.press('Tab');
    assert.equal(await about.evaluate(()=>document.activeElement.textContent),'Skip to content');
    await about.locator('main img').evaluateAll(async images=>{
      for (const img of images) { img.loading='eager'; await img.decode(); }
    });
    for (const theme of ['light','dark']){
      await about.selectOption('#themeMode',theme);
      await about.reload();
      assert.equal(await about.locator('html').getAttribute('data-theme'),theme);
      for (const width of [320,390,768,1024,1440,1920]){
        await about.setViewportSize({width,height:950});
        assert(await about.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'About overflow at '+theme+' '+width);
        assert(await about.locator('h1').evaluate(contrast,false)>=4.5);
        if (width===1440 || (width===390 && theme==='light')){
          await about.locator('main img').evaluateAll(async images=>{
            for(const img of images){img.loading='eager';await img.decode();}
          });
          await about.screenshot({path:'docs/screenshots/ABOUT-'+(width===390?'mobile':theme)+'.png',fullPage:true,animations:'disabled'});
        }
      }
    }
    const aboutLink=anon.locator('#public-header').getByRole('link',{name:'About Us'});
    await aboutLink.click();
    await anon.waitForURL(base+'/about');
    await anon.goto(base);
    await about.close();
    console.log('PASS public About Us, protected APIs, image loading, themes and six widths');
    await anon.selectOption('#themeMode','dark');
    await anon.click('#reveal');
    assert.equal(await anon.getAttribute('#password','type'),'text');
    await anon.click('#reveal');
    for(const theme of ['dark','light']){
      await anon.selectOption('#themeMode',theme);
      for(const selector of ['#username','#login-form .login-submit','#reveal','label[for=username]']){
        assert(await anon.locator(selector).evaluate(contrast,false)>=4.5,theme+' '+selector);
      }
    }
    await anon.fill('#username','invalid');
    await anon.fill('#password','invalid');
    await anon.press('#password','Enter');
    await anon.waitForSelector('#login-error:not(:empty)');
    assert.equal(await anon.inputValue('#username'),'invalid');
    const denied=await api(anon,'students',403);
    assert.match(denied.headers()['content-security-policy'],/frame-ancestors 'none'/);
    const s=await login('261201','Campus123!','STUDENT',390);
    const t=await login('teacher.elena','Teach123!','TEACHER');
    const admin=await login('admin','Admin123!','ADMIN');
    assert.equal(await s.locator('#appShell').getByRole('link',{name:'About Us'}).getAttribute('href'),'/about');
    for(const [p,role] of [[s,'STUDENT'],[t,'TEACHER'],[admin,'ADMIN']]) await dashboardMatrix(p,role);
    await s.setViewportSize({width:390,height:844});
    await s.click('#support-fab');
    await s.click('[data-question="Какие у меня оценки?"]');
    await s.locator('#chat-messages .chat-source').getByText('Local Assistant').waitFor();
    await s.locator('#chat-send').waitFor();
    const chatUrl = '**/api/support/chat';
    await s.route(chatUrl, route => route.fulfill({json:{
      source:'gemini', reply:'**Mock answer**\n\n```java\nString x = "<em>text</em>";\n```\n<em>plain</em>'
    }}));
    await s.fill('#chat-input','Explain Java strings');
    await s.click('#chat-send');
    await s.locator('#chat-messages pre code').waitFor();
    assert.match(await s.locator('#chat-messages pre code').innerText(), /<em>text<\/em>/);
    assert.equal(await s.locator('#chat-messages em').count(),0);
    await s.unroute(chatUrl);
    await s.click('#chat-clear');
    await s.waitForFunction(()=>document.querySelector('#chat-messages').childElementCount===0);
    await s.keyboard.press('Escape');
    assert.equal(await s.locator('#support-fab').evaluate(el=>el===document.activeElement),true);
    console.log('PASS Campus AI local response, safe Markdown and reset');
    await admin.click('#topAvatar');
    await admin.waitForSelector('#accountExit');
    await admin.keyboard.press('Escape');
    assert.equal(await admin.locator('#accountMenu').getAttribute('open'),null);
    assert.equal((await (await api(s,'assignments/capabilities')).json()).files,true);
    await s.setViewportSize({width:390,height:844});
    await admin.setViewportSize({width:390,height:844});
    await api(s,'admin/terms',403);
    await api(t,'admin/terms/years',403,{});
    await admin.press('[data-page=terms]','Enter');
    const year='QA '+Date.now();
    async function term(form,name,start,end) {
      await admin.fill(form+' [name=name]',name);
      await admin.fill(form+' [name=startsOn]',start);
      await admin.fill(form+' [name=endsOn]',end);
      const response=admin.waitForResponse(r=>r.url().endsWith('/terms/'+form.slice(1)));
      await admin.click(form+' button');
      return await response;
    }
    const y=await term('#years',year,'2031-09-01','2032-06-30');
    assert.equal(y.status(),201);
    const yearId=String((await y.json()).id);
    await admin.waitForSelector('#semesters option[value="'+yearId+'"]',{state:'attached'});
    await admin.selectOption('#semesters select',yearId);
    assert.equal((await term('#semesters','Осень','2031-08-01','2031-12-31')).status(),400);
    assert.equal(await admin.inputValue('#semesters [name=name]'),'Осень');
    const autumn=await term('#semesters','Осень','2031-09-01','2031-12-31');
    assert.equal(autumn.status(),201);
    await admin.waitForSelector('#view .entry b');
    assert(await admin.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    const spring=await api(admin,'admin/terms/semesters',201,{
      academicYearId:Number(yearId),name:'Весна',startsOn:'2032-01-15',endsOn:'2032-06-30'
    });
    const student=await (await api(s,'auth/me')).json();
    const teacher=await (await api(t,'auth/me')).json();
    const groups=await (await api(admin,'admin/groups')).json();
    const group=groups.find(g=>(g.groupName??g.group_name)===student.groupName);
    assert(group,'Expected a demo group matching the student');
    const enrolledCourses=await (await api(s,`students/${student.personId}/courses`)).json();
    const course=(await (await api(admin,'courses')).json()).find(x=>enrolledCourses.some(e=>e.id===x.id));
    assert(course,'The demo student must be enrolled in a legacy course');
    const week=await (await api(admin,'schedule/week?from=2031-10-06')).json();
    const slot=week.find(x=>x.groupName && x.room);
    assert(slot,'demo must have a scheduled class');
    const otherGroup=groups.find(g=>g.groupName!==slot.groupName).groupName;
    const otherCourse=(await (await api(admin,'courses')).json()).find(c=>c.teacher!==slot.teacher);
    const recurring={courseId:slot.courseId,groupName:otherGroup,room:'QA-unique',dayOfWeek:slot.dayOfWeek,startsAt:slot.startsAt,endsAt:slot.endsAt};
    await api(admin,'schedule',409,recurring);
    await api(admin,'schedule',409,{...recurring,courseId:otherCourse.id,room:slot.room});
    await api(admin,'schedule',409,{...recurring,courseId:otherCourse.id,groupName:slot.groupName});
    const other=week.find(x=>x.dayOfWeek===slot.dayOfWeek&&x.scheduleId!==slot.scheduleId);
    assert(other);
    await api(admin,'schedule/'+other.scheduleId+'/overrides',409,{classDate:other.date,status:'MOVED',startsAt:slot.startsAt,endsAt:slot.endsAt,room:slot.room});
    console.log('PASS teacher, room, group and moved class conflicts');
    const offerings=[];
    for(const semesterId of [(await autumn.json()).id,(await spring.json()).id]) {
      const input={courseId:course.id,semesterId,teacherId:teacher.personId,groupId:group.id,
        sectionNumber:1,credits:3,capacity:1};
      await api(t,'offerings',403,input);
      const {id}=await (await api(admin,'offerings',201,input)).json();
      const path='offerings/'+id;
      await api(s,path+'/roster',403);
      const member={studentId:student.personId};
      await api(s,path+'/enrollments',403,member);
      const enrollment=await (await api(admin,path+'/enrollments',201,member)).json();
      await api(admin,path+'/enrollments',409,member);
      offerings.push({id,path,enrollmentId:enrollment.id});
    }
    const candidates=(await (await api(admin,'students')).json()).filter(x=>x.groupName===student.groupName).slice(0,2);
    assert.equal(candidates.length,2);
    const {id:singleSeat}=await (await api(admin,'offerings',201,{
      courseId:course.id,teacherId:teacher.personId,semesterId:(await spring.json()).id,
      groupId:group.id,sectionNumber:2,credits:3,capacity:1
    })).json();
    const attempts=await Promise.all(candidates.map(x=>api(admin,'offerings/'+singleSeat+'/enrollments',0,{studentId:x.id})));
    assert.deepEqual(attempts.map(x=>x.status()).sort(),[201,409]);
    assert.equal((await (await api(admin,'offerings/'+singleSeat+'/roster')).json()).length,1);
    console.log('PASS concurrent last seat');
    const [fall,next]=offerings;
    const mark={enrollmentId:fall.enrollmentId,assessment:'QA-C06',score:87};
    await api(s,fall.path+'/grades',403,mark,'PUT');
    await api(t,next.path+'/grades',403,mark,'PUT');
    await api(t,fall.path+'/grades',200,mark,'PUT');
    for(const item of offerings) {
      const records=await (await api(s,item.path+'/roster')).json();
      assert.equal(records.length,1);
      assert.equal(records[0].studentId,student.personId);
      assert.deepEqual(records[0].grades,item===fall?[{assessment:mark.assessment,score:87}]:[]);
    }
    for(const p of [admin,t,s]) {
      await p.press('[data-page=offerings]','Enter');
      await p.selectOption('#offeringSelect',String(fall.id));
      await p.locator('#offeringRoster article').getByText(/QA-C06/).first().waitFor();
      assert.equal(await p.isVisible('#newOffering'),p===admin);
      assert.equal(await p.isVisible('#offeringEnrollment'),false);
      if(p===admin) assert.match(await p.innerText('#offeringRoster'),/Свободных мест нет/);
      assert.equal(await p.isVisible('#offeringGrade'),p===t);
    }
    const notices=async()=> (await (await api(s,'notifications')).json()).filter(n=>n.type==='OFFERING_GRADE');
    const before=await notices();
    await api(t,fall.path+'/grades',200,mark,'PUT');
    assert.equal((await notices()).length,before.length);
    await t.fill('#offeringGrade input[name=assessment]',mark.assessment);
    await t.fill('#offeringGrade input[name=score]','89.5');
    const graded=t.waitForResponse(r=>r.url().endsWith(fall.path+'/grades'));
    await t.click('#offeringGrade button');
    assert.equal((await graded).status(),200);
    await t.locator('#offeringRoster article .score').filter({hasText:/89[.]5/}).first().waitFor();
    assert.equal((await notices())[0].link,'/offerings');
    assert.equal((await (await api(s,fall.path+'/roster')).json())[0].grades[0].score,89.5);
    console.log('PASS two semesters, enrollment capacity, isolated grades and role-specific controls');
    const pattern={offeringId:fall.id,courseId:course.id,groupName:student.groupName,
      dayOfWeek:1,startsAt:'20:00',endsAt:'20:45',room:'QA-'+fall.id};
    await api(t,'schedule',403,pattern);
    const semesterScheduleId=(await (await api(admin,'schedule',201,pattern)).json()).id;
    try {
      for(const actor of [s,t]) {
        const events=async from=>(await (await api(actor,'schedule/week?from='+from)).json())
          .filter(x=>x.scheduleId===semesterScheduleId);
        assert.equal((await events('2031-10-06'))[0].offeringId,fall.id);
        assert.equal((await events('2032-02-02')).length,0);
      }
      await api(admin,'schedule/'+semesterScheduleId+'/overrides',400,{classDate:'2032-02-02',status:'CANCELLED'});
      const substitution=(await (await api(admin,'teachers')).json()).find(x=>x.id!==teacher.personId);
      await api(admin,'schedule/'+semesterScheduleId+'/overrides',200,{
        classDate:'2031-10-06',targetDate:'2031-10-14',substituteTeacherId:substitution.id,
        status:'MOVED',startsAt:'20:00',endsAt:'20:45',room:pattern.room
      });
      const original=(await (await api(s,'schedule/week?from=2031-10-06')).json());
      assert(!original.some(x=>x.scheduleId===semesterScheduleId));
      const moved=(await (await api(s,'schedule/week?from=2031-10-14')).json())
        .find(x=>x.scheduleId===semesterScheduleId && x.originalDate==='2031-10-06');
      assert.equal(moved.date,'2031-10-14');
      assert.equal(moved.originalDate,'2031-10-06');
      assert.equal(moved.substituteTeacherId,substitution.id);
    } finally {
      await api(admin,'schedule/'+semesterScheduleId,204,{},'DELETE');
    }
    const exam={...mark,assessment:'QA-C10',category:'EXAM',weight:3,maxScore:50,score:50};
    await api(t,fall.path+'/grades',400,{...exam,score:51},'PUT');
    await api(t,fall.path+'/grades',200,exam,'PUT');
    await api(t,'offerings/gpa',403);
    const gpa=await (await api(s,'offerings/gpa')).json();
    const fallId=(await autumn.json()).id;
    const result=gpa.semesters.find(x=>x.semesterId===fallId);
    assert.equal(result.gpa,4);
    assert.equal(result.credits,3);
    const history=await (await api(s,fall.path+'/history')).json();
    assert(history.some(x=>x.category==='EXAM' && x.weight===3 && x.maxScore===50));
    assert(history.filter(x=>x.assessment===mark.assessment).length>=2);
    async function upload(actor,path,multipart,expected) {
      const csrf=await (await api(actor,'auth/csrf')).json();
      const response=await actor.request.post(base+'/api/'+path,{
        headers:{[csrf.headerName]:csrf.token},multipart
      });
      assert.equal(response.status(),expected,path+' returned '+response.status());
      if(expected===201) return (await response.json()).id;
    }
    const draft={offeringId:String(fall.id),title:'QA-C11 '+fall.id,published:'false',
      maxScore:'20',allowResubmission:'false',dueAt:'2031-12-01T12:00:00Z'};
    await upload(s,'assignments',draft,403);
    const assignmentId=await upload(t,'assignments',draft,201);
    const assignmentPath='assignments/'+assignmentId;
    const myAssignment=async()=>(await (await api(s,'assignments')).json()).find(x=>x.id===assignmentId);
    assert.equal(await myAssignment(),undefined);
    await api(s,assignmentPath+'/publish',403,{},'PUT');
    await api(t,assignmentPath+'/publish',200,{},'PUT');
    assert.equal((await myAssignment()).offeringId,fall.id);
    const answer={file:{name:'answer.txt',mimeType:'text/plain',buffer:Buffer.from('Synthetic answer')}};
    const submissionId=await upload(s,assignmentPath+'/submit',answer,201);
    await upload(s,assignmentPath+'/submit',answer,409);
    const submissionPath='assignments/submissions/'+submissionId;
    assert.equal(await (await api(t,submissionPath+'/file')).text(),'Synthetic answer');
    await api(s,submissionPath+'/grade',403,{score:18},'PUT');
    await api(t,submissionPath+'/grade',400,{score:21},'PUT');
    await api(t,submissionPath+'/grade',200,{score:18,comment:'QA feedback'},'PUT');
    const submitted=await myAssignment();
    assert.equal(submitted.score,18);
    assert.equal(submitted.teacherComment,'QA feedback');
    console.log('PASS term schedule, weighted GPA, history, draft, publish, submission and feedback');
    const reviewPath='admin/history/students/'+student.personId;
    await api(s,reviewPath,403);
    const legacyLabel='QA legacy '+crypto.randomUUID();
    await api(admin,'grades',201,{studentId:student.personId,courseId:course.id,score:82,assessment:legacyLabel});
    const beforeMapping=await (await api(admin,reviewPath)).json();
    const legacy=beforeMapping.grades.find(x=>x.courseId===course.id && x.assessment===legacyLabel && x.mappedEnrollmentId==null);
    assert(legacy,'The demo student needs a legacy grade in the selected course');
    const mapping={gradeId:legacy.id,enrollmentId:fall.enrollmentId,studentId:student.personId,
      courseId:legacy.courseId,assessment:legacy.assessment,score:legacy.score,gradedAt:legacy.gradedAt};
    await api(admin,'admin/history/confirm',400,{...mapping,confirmed:false});
    await api(admin,'admin/history/confirm',201,{...mapping,confirmed:true});
    const afterMapping=await (await api(admin,reviewPath)).json();
    assert.equal(afterMapping.grades.find(x=>x.id===legacy.id).mappedEnrollmentId,fall.enrollmentId);
    assert.equal(afterMapping.grades.length,beforeMapping.grades.length);
    await admin.press('[data-page=people]','Enter');
    await admin.waitForSelector('[data-recovery]');
    assert(await admin.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
    for(const p of [s,t]){
      await p.press('[data-page=schedule]','Enter');
      const link=p.locator('#exportIcs');
      await link.waitFor();
      const url=await link.getAttribute('href');
      const res=await p.request.get(base+url);
      assert.equal(res.status(),200);
      assert.match(await res.text(),/BEGIN:VEVENT/);
      assert.equal((await admin.request.get(base+url)).status(),403);
      const download=p.waitForEvent('download');
      await link.click();
      assert.equal((await download).suggestedFilename(),'campus-week.ics');
    }
    await t.press('[data-page=attendance]','Enter');
    await t.click('#loadRoster');
    const first=t.locator('[data-status]').first();
    await first.waitFor();
    const studentId=await first.getAttribute('data-status');
    const date=await t.inputValue('input[name=date]');
    const scheduleId=await t.inputValue('select[name=scheduleId]');
    const roster='attendance/roster?scheduleId='+scheduleId+'&date='+date;
    await api(s,roster,403);
    const status=await first.inputValue()==='LATE'?'PRESENT':'LATE';
    await first.selectOption(status);
    const saved=t.waitForResponse(r=>r.url().endsWith('/attendance/batch'));
    await t.click('#saveAttendance');
    assert.equal((await saved).status(),200);
    const rows=await (await api(t,roster)).json();
    assert.equal(rows.find(r=>String(r.studentId)===studentId).status,status);
    const wrong=new Date(date);
    wrong.setUTCDate(wrong.getUTCDate()-1);
    await api(t,roster.replace(date,wrong.toISOString().slice(0,10)),409);
    await api(s,'attendance/students/2/history',403);
    console.log('PASS ICS and attendance');
    await s.press('[data-page=grades]','Enter');
    await s.waitForSelector('[data-page=grades][aria-current=page]');
    for(const p of [s,t]) {
      await api(p,'admin/summary',403);
      await api(p,'admin/students',403,{role:'ADMIN'});
    }
    await api(s,'students/2',403);
    assert.equal((await admin.request.post(base+'/api/admin/students',{data:{}})).status(),403);
    await api(admin,'admin/students',400,{});
    const groupId=(await (await api(admin,'admin/groups')).json())[0].id;
    const body={fullName:'QA Synthetic',email:'qa'+Date.now()+'@example.invalid',groupId,contractTotal:100,contractPaid:0};
    const results=await Promise.all([1,2].map(()=>api(admin,'admin/students',0,body)));
    assert.deepEqual(results.map(r=>r.status()).sort(),[201,409]);
    const {id,login:username,temporaryPassword}=await results.find(r=>r.status()===201).json();
    const audit=await (await api(admin,'notifications/audit')).json();
    assert(audit.some(a=>a.action==='STUDENT_CREATED' && a.objectId===id));
    const user=await page();
    await api(user,'auth/login',200,{username,password:temporaryPassword});
    const payment={receipt:'QA-'+crypto.randomUUID(),paidOn:'2025-01-15',amount:40.25};
    await api(s,'students/'+id+'/payments',403);
    await api(user,'students/'+id+'/payments',403,payment);
    await api(admin,'students/'+id+'/payments',201,payment);
    await api(admin,'students/'+id+'/payments',409,payment);
    const ledger=await (await api(user,'students/'+id+'/payments')).json();
    assert.equal(ledger.length,1);
    assert.equal(ledger[0].paid,40.25);
    assert.equal(ledger[0].opening,0);
    await api(t,'admin/structure',403);
    const structure='admin/structure/';
    const tag='QA '+crypto.randomUUID();
    const facultyId=(await (await api(admin,structure+'faculties',201,{name:tag})).json()).id;
    const departmentId=(await (await api(admin,structure+'departments',201,{name:tag,facultyId})).json()).id;
    const programId=(await (await api(admin,structure+'programs',201,{name:tag,departmentId})).json()).id;
    await api(admin,structure+'groups/'+groupId,200,{programId},'PUT');
    console.log('PASS payment deduplication and organization hierarchy');
    const path='admin/students/'+id;
    for(const enabled of [false,true]) await api(admin,path+'/enabled',200,{enabled},'PATCH');
    await api(user,'auth/me',401);
    const expired=await (await api(admin,path+'/recovery',200,{})).json();
    assert(Number.isSafeInteger(id));
    require('node:child_process').execFileSync('C:/Program Files/PostgreSQL/18/bin/psql.exe',
      ['-X','-w','-h','localhost','-p','5432','-U','postgres','-d','campus_portal_test','-v','ON_ERROR_STOP=1',
        '-c',"UPDATE browserqa.user_accounts SET reset_expires_at=now()-interval '1 second' WHERE student_id="+id]);
    await api(user,'auth/recovery',400,{token:expired.token,password:crypto.randomUUID()});
    const {token}=await (await api(admin,path+'/recovery',200,{})).json();
    const password=crypto.randomUUID();
    await anon.goto(base+'/#reset='+token);
    await anon.reload();
    await anon.fill('#new-password',password);
    await anon.fill('#confirm-password',password);
    const reset=anon.waitForResponse(r=>r.url().endsWith('/auth/recovery'));
    await anon.click('#recovery-form button');
    assert.equal((await reset).status(),204);
    await api(user,'auth/recovery',400,{token,password});
    await api(user,'auth/login',200,{username,password});
    await api(user,'auth/logout',204,{});
    await api(user,'auth/me',401);
    for(let i=0;i<6;i++) await api(user,'auth/login',i<5?401:429,{username:'qa-invalid',password:'bad'});
    assert.deepEqual(errors,[]);
    console.log('PASS role boundaries, CSRF, concurrent creation, audit, block, recovery, logout, throttle');
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e); process.exitCode=1});
