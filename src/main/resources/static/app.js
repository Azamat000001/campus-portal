const $ = s => document.querySelector(s);
const view = $('#view');
let currentUser = null;
let csrfToken = null;
const headings = () => ({ structure:I18n.fragment('Структура вуза'), offerings:I18n.fragment('Курсы по семестрам'), terms:I18n.fragment('Учебные периоды'), overview:I18n.fragment('Обзор'), schedule:I18n.fragment('Расписание'), grades:I18n.fragment('Оценки'), courses:I18n.fragment('Курсы'), finance:I18n.fragment('Оплата контракта'), teacher:I18n.fragment('Кабинет учителя'), admin:I18n.fragment('Администрирование'), attendance:I18n.fragment('Посещаемость'), assignments:I18n.fragment('Задания'), notifications:I18n.fragment('Уведомления'), people:I18n.fragment('Люди и группы'), 'schedule-admin':I18n.fragment('Управление расписанием'), 'finance-admin':I18n.fragment('Финансовая сводка'), audit:I18n.fragment('Журнал действий') });
const money = n => new Intl.NumberFormat(I18n.locale(),{style:'currency',currency:'KGS',currencyDisplay:'code'}).format(Number(n || 0));

async function api(path, options = {}) {
  const method=(options.method||'GET').toUpperCase();
  const headers={'Accept-Language':I18n.locale(),...(options.body instanceof FormData?{}:{'Content-Type':'application/json'}),...(options.headers||{})};
  if(!['GET','HEAD','OPTIONS'].includes(method)){
    if(!csrfToken){const tokenResponse=await fetch('/api/auth/csrf');if(tokenResponse.ok)csrfToken=(await tokenResponse.json()).token;}
    if(csrfToken)headers['X-XSRF-TOKEN']=csrfToken;
  }
  const response = await fetch('/api' + path, { ...options, method, headers });
  if (!response.ok) {
    let body = {}; try { body = await response.json(); } catch {}
    throw new Error(body.message || I18n.tpl`Ошибка сервера (${response.status})`);
  }
  if (response.status === 204) return null;
  return response.json();
}
function toast(message) { const el=$('#toast'); el.textContent=message; el.classList.add('show'); setTimeout(()=>el.classList.remove('show'),2600); }
function initials(name) { return (name||'').trim().split(/\s+/).slice(0,2).map(x=>x[0]).join('').toUpperCase() || '??'; }
function roleLabel(role, group) { return role==='STUDENT' ? I18n.tpl`Студент · ${group}` : role==='TEACHER' ? I18n.fragment('Преподаватель') : I18n.fragment('Администратор'); }
function showLogin() { currentUser=null; $('#public-header').hidden=false; $('#appShell').style.display='none'; $('#login-screen').style.display='grid'; }
function showApp(user) {
  currentUser=user;
  $('#public-header').hidden=true;
  $('#login-screen').style.display='none'; $('#appShell').style.display='flex';
  document.querySelector('.top-actions').prepend($('#themeMode'));
  updateShell(user);
  document.querySelectorAll('[data-roles]').forEach(el=>el.style.display=el.dataset.roles.split(',').includes(user.role)?'flex':'none');
  document.querySelectorAll('.admin-only').forEach(el=>el.style.display=user.role==='ADMIN'?'flex':'none');
  navigate('overview');
  refreshUnread();
}
function updateShell(user) {
  $('#profileName').textContent=user.fullName; $('#profileRole').textContent=roleLabel(user.role,user.groupName);
  $('#profileAvatar').textContent=initials(user.fullName); $('#topAvatar').textContent=initials(user.fullName);$('#accountName').textContent=user.fullName;$('#accountLogin').textContent=user.username;
  const hour=new Date().getHours(), greeting=hour<12?I18n.fragment('Доброе утро'):hour<18?I18n.fragment('Добрый день'):I18n.fragment('Добрый вечер');
  $('#welcomeGreeting').textContent=greeting+', '+user.fullName;
  $('#welcomeRole').textContent={STUDENT:I18n.fragment('Кабинет студента'),TEACHER:I18n.fragment('Кабинет преподавателя'),ADMIN:I18n.fragment('Администрирование')}[user.role];
  $('.welcome p').textContent={STUDENT:I18n.fragment('Ваш учебный план, расписание и результаты'),TEACHER:I18n.fragment('Ваши занятия, курсы и работы студентов'),ADMIN:I18n.fragment('Сводка по университету и управление обучением')}[user.role];
  $('#welcomeDate').textContent=new Intl.DateTimeFormat(I18n.locale(),{weekday:'long',day:'numeric',month:'long',year:'numeric'}).format(new Date()).toUpperCase();
}
async function refreshUnread(){try{const d=await api('/notifications/unread-count');const n=Number(d.count||0);$('#navUnread').textContent=n||'';$('#topUnread').textContent=n||'';}catch{}}
function escapeHtml(value) { return String(value).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
function stat(label,value,note,icon,progress=null) {
  const indicator=Number.isFinite(progress)?'<div class="metric-progress">'+progressBar(progress,label)+'</div>':'';
  const display=typeof value==='string' && value.includes('KGS')
    ? '<span class="money-value">'+escapeHtml(value.replace('KGS','').trim())+' <small>KGS</small></span>' : value;
  return `<article class="card stat"><div class="stat-head">${label}<span class="stat-icon">${glyph(outlines[icon]?icon:'grades')}</span></div><div class="stat-value">${display}</div><div class="stat-note">${note}</div>${indicator}</article>`;
}
function panel(title,body,action='') { return `<section class="panel"><div class="panel-head"><div class="panel-title" role="heading" aria-level="2">${title}</div>${action}</div>${body}</section>`; }
function navigate(page) { if(!currentUser)return; $('#pageTitle').textContent=headings()[page]||headings().overview; document.querySelectorAll('.nav-item').forEach(b=>{const active=b.dataset.page===page;b.classList.toggle('active',active);if(active)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current');}); return render(page); }
async function render(page) {
  view.dataset.page=page;
  view.innerHTML=I18n.fragment('<div class="panel placeholder" role="status">Загрузка…</div>');
  try {
    if(page==='overview') return currentUser.role==='TEACHER'?await teacher():currentUser.role==='ADMIN'?await admin():await studentDashboard();
    if(page==='schedule') return await schedule();
    if(page==='grades') return currentUser.role==='STUDENT'?await grades():await teacherGrades();
    if(page==='courses') return await courses();
    if(page==='finance') return await finance();
    if(page==='teacher') return await teacher();
    if(page==='admin') return await admin();
    if(page==='attendance') return await attendance();
    if(page==='assignments') return await assignments();
    if(page==='notifications') return await notificationsPage();
    if(page==='people') return await peoplePage();
    if(page==='schedule-admin') return await scheduleAdmin();
    if(page==='finance-admin') return await financeAdmin();
    if(page==='offerings') return await offeringsPage();
    if(page==='structure') return await structurePage();
    if(page==='terms') return await termsPage();
    if(page==='audit') return await auditPage();
  } catch(error) { view.innerHTML=I18n.tpl`<section class="panel empty">Не удалось загрузить данные: ${escapeHtml(error.message)}</section>`; }
}








async function schedule(start=new Date(campusDate()+"T12:00:00Z")) {
  const from=new Date(start);from.setUTCDate(from.getUTCDate()-((from.getUTCDay()+6)%7));const date=from.toISOString().slice(0,10),items=await api(`/schedule/week?from=${date}`),days=[I18n.fragment('Понедельник'),I18n.fragment('Вторник'),I18n.fragment('Среда'),I18n.fragment('Четверг'),I18n.fragment('Пятница'),I18n.fragment('Суббота'),I18n.fragment('Воскресенье')];
  const body=items.length?days.map((day,index)=>{const rows=items.filter(x=>new Date(`${x.date}T12:00:00`).getDay()===(index+1)%7);return rows.length?`<h4>${day}</h4>`+rows.map(x=>`<div class="schedule-row"><div class="time">${escapeHtml(I18n.date(x.date))}<br>${escapeHtml(I18n.time(x.startsAt))}–${escapeHtml(I18n.time(x.endsAt))}</div><div class="bar ${x.status==='CANCELLED'?'yellow':''}"></div><div class="lesson"><b>${escapeHtml(x.course)}</b><small>${escapeHtml(x.teacher)} · ${escapeHtml(x.status==='CANCELLED'?I18n.fragment('Занятие отменено'):x.status==='MOVED'?I18n.fragment('Перенесено'):x.groupName||'')}</small></div><div class="room">${escapeHtml(x.room||'')}</div></div>`).join(''):''}).join(''):I18n.fragment('<div class="empty">На этой неделе занятий нет</div>');
  view.innerHTML=panel(I18n.fragment('Календарь занятий'),I18n.tpl`<div class="toolbar"><button class="btn" id="prevWeek">← Предыдущая</button><span>${date}</span><button class="btn" id="nextWeek">Следующая →</button><a id="exportIcs" class="btn" href="/api/schedule/week.ics?from=${date}" download>Скачать ICS</a></div>${body}`);
  $('#prevWeek').onclick=()=>{from.setUTCDate(from.getUTCDate()-7);schedule(from).catch(e=>toast(e.message))};$('#nextWeek').onclick=()=>{from.setUTCDate(from.getUTCDate()+7);schedule(from).catch(e=>toast(e.message))};
}
async function grades() {
  const items=await api(`/students/${currentUser.personId}/grades`);
  view.innerHTML=panel(I18n.fragment('Мои оценки'),items.length?I18n.tpl`<table class="table"><thead><tr><th>ДИСЦИПЛИНА</th><th>РАБОТА</th><th>ОЦЕНКА</th><th>ДАТА</th></tr></thead><tbody>${items.map(x=>`<tr><td><b>${escapeHtml(x.course)}</b></td><td>${escapeHtml(x.assessment)}</td><td><span class="score">${x.score} / 100</span></td><td>${I18n.date(x.gradedAt)}</td></tr>`).join('')}</tbody></table>`:I18n.fragment('<div class="empty">Оценки появятся после проверки работ</div>'));
}
async function courses() {
  if (currentUser.role === 'ADMIN') return catalogPage();
  const all=await api('/courses'), mine=currentUser.role==='STUDENT'?await api(`/students/${currentUser.personId}/courses`):[], ids=new Set(mine.map(c=>c.id));
  view.innerHTML=I18n.tpl`<div class="panel-head"><div><div class="panel-title">Каталог курсов</div><div class="subtle">${currentUser.role==='STUDENT'?I18n.fragment('Выбери дисциплины на этот семестр'):I18n.fragment('Курсы учебного портала')}</div></div></div><div class="course-grid">${all.map(c=>I18n.tpl`<article class="card course-card"><span class="badge">${c.credits} кредита</span><h3>${escapeHtml(c.title)}</h3><p>${escapeHtml(c.description||'')}</p><div class="course-meta">◉ ${escapeHtml(c.teacher)}<br><br>⌂ ${c.enrolled} / ${c.capacity} мест</div>${currentUser.role==='STUDENT'?`<button class="btn" data-enroll="${c.id}" ${ids.has(c.id)||c.enrolled>=c.capacity?'disabled':''}>${ids.has(c.id)?I18n.fragment('Вы записаны'):c.enrolled>=c.capacity?I18n.fragment('Мест нет'):I18n.fragment('Записаться на курс')}</button>`:''}</article>`).join('')}</div>`;
  document.querySelectorAll('[data-enroll]').forEach(b=>b.onclick=async()=>{try{await api(`/students/${currentUser.personId}/courses/${b.dataset.enroll}`,{method:'POST'});toast(I18n.fragment('Вы записаны на курс'));courses();}catch(e){toast(e.message);}});
}
async function finance() {
  const container=document.createElement('div');
  container.className='layout';
  view.replaceChildren(container);
  await showPayments(container,currentUser.personId);
}
async function teacher() {
  const [d,gs,sections]=await Promise.all([api('/dashboard/teacher'),api('/grades'),api('/offerings')]);
  const coursesForTeacher=d.courses;
  view.innerHTML=I18n.tpl`<div class="grid">${stat(I18n.fragment('Секции'),sections.length,I18n.fragment('в семестрах'),'courses')}${stat(I18n.fragment('Студенты'),d.students,I18n.fragment('на ваших курсах'),'people')}${stat(I18n.fragment('Оценки'),gs.length,I18n.fragment('без семестра'),'grades')}${stat(I18n.fragment('На проверке'),d.pending,I18n.fragment('работ студентов'),'assignments')}</div>
  <div class="layout">${lessons(d.upcoming)}${panel(I18n.fragment('Мои курсы'),list(d.courses,c=>entry(c.title,I18n.fragment('Записано студентов: ')+c.enrolled),I18n.fragment('Нет назначенных курсов')),shortcut('attendance',I18n.fragment('Посещаемость')))}</div>
  <div class="layout"><section class="panel"><div class="panel-head"><div class="panel-title">Выставить оценку</div></div><form id="gradeForm"><div class="toolbar"><select class="input" name="courseId" id="gradeCourse" required>${coursesForTeacher.map(c=>`<option value="${c.id}">${escapeHtml(c.title)}</option>`).join('')}</select><select class="input" name="studentId" id="gradeStudent" required><option value="">Сначала выберите курс</option></select></div><div class="toolbar"><input class="input" name="assessment" placeholder="Название работы" required><input class="input" name="score" type="number" min="0" max="100" placeholder="Баллы / 100" required><button class="primary" ${coursesForTeacher.length?'':'disabled'}>Сохранить оценку</button></div></form></section>${recentGrades(gs)}</div><div class="layout">${inbox(d.notifications)}${panel(I18n.fragment('Семестровые курсы'),list(sections.slice(0,4),o=>entry(o.course,o.semester+' · '+o.groupName,'<span class="badge">'+Number(o.enrolled)+' / '+Number(o.capacity)+'</span>')+(Number(o.capacity)>0?'<div class="metric-progress">'+progressBar(Number(o.enrolled)*100/Number(o.capacity),I18n.fragment('Заполненность секции'))+'</div>':''),I18n.fragment('Нет секций'))+shortcut('offerings',I18n.fragment('Журнал'))+shortcut('assignments',I18n.fragment('Задания')))}</div>`; wireGo();
  const loadRoster=async()=>{const c=$('#gradeCourse').value;if(!c)return;try{const roster=await api(`/teacher/courses/${c}/students`);$('#gradeStudent').innerHTML=roster.map(s=>`<option value="${s.id}">${escapeHtml(s.fullName)} · ${escapeHtml(s.groupName)}</option>`).join('')||I18n.fragment('<option value="">На курс никто не записан</option>');}catch(e){toast(e.message)}};
  $('#gradeCourse')?.addEventListener('change',loadRoster);await loadRoster();
  const form=$('#gradeForm');if(form)form.onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));d.studentId=+d.studentId;d.courseId=+d.courseId;d.score=+d.score;try{await api('/grades',{method:'POST',body:JSON.stringify(d)});toast(I18n.fragment('Оценка сохранена'));teacher();}catch(err){toast(err.message);}};
}
async function teacherGrades() {
  const items=await api('/grades');
  view.innerHTML=panel(I18n.fragment('Оценки студентов'),items.length?I18n.tpl`<table class="table"><thead><tr><th>СТУДЕНТ</th><th>ДИСЦИПЛИНА</th><th>РАБОТА</th><th>БАЛЛ</th></tr></thead><tbody>${items.map(g=>`<tr><td>${escapeHtml(g.student)}</td><td>${escapeHtml(g.course)}</td><td>${escapeHtml(g.assessment)}</td><td><span class="score">${g.score}</span></td></tr>`).join('')}</tbody></table>`:I18n.fragment('<div class="empty">Оценок пока нет</div>'));
}
async function admin() {
  const [summary,students,teachers,groups,audit,finance]=await Promise.all(['/admin/summary','/students','/teachers','/admin/groups','/notifications/audit','/admin/finance'].map(p=>api(p)));
  const totals=finance.totals;
  const actions={RECOVERY_ISSUED:I18n.fragment('Выдана ссылка для сброса'),STUDENT_UNBLOCKED:I18n.fragment('Студент разблокирован'),STUDENT_BLOCKED:I18n.fragment('Студент заблокирован'),ATTENDANCE_CREATED:I18n.fragment('Отмечена посещаемость'),ATTENDANCE_UPDATED:I18n.fragment('Изменена посещаемость'),SEMESTER_CREATED:I18n.fragment('Добавлен семестр'),ACADEMIC_YEAR_CREATED:I18n.fragment('Добавлен учебный год'),STUDENT_CREATED:I18n.fragment('Добавлен студент'),STUDENT_UPDATED:I18n.fragment('Обновлён профиль'),STUDENT_ENABLED:I18n.fragment('Доступ восстановлен'),STUDENT_DISABLED:I18n.fragment('Доступ закрыт'),PASSWORD_RESET:I18n.fragment('Пароль изменён'),STUDENT_RECOVERY_ISSUED:I18n.fragment('Создана ссылка'),PASSWORD_RESET_ISSUED:I18n.fragment('Выдана ссылка')};
  view.innerHTML=I18n.tpl`<div class="admin-cards">${stat(I18n.fragment('Студенты'),summary.students,I18n.fragment('в реестре'),'people')}${stat(I18n.fragment('Преподаватели'),summary.teachers,I18n.fragment('в реестре'),'courses')}${stat(I18n.fragment('Группы'),groups.length,I18n.fragment('учебных групп'),'overview')}${stat(I18n.fragment('Курсы'),summary.courses,I18n.fragment('в каталоге'),'grades')}</div>
  <div class="layout">${panel(I18n.fragment('Оплата обучения'),entry(I18n.fragment('Начислено'),'',money(totals.contractTotal))+entry(I18n.fragment('Оплачено'),'',money(totals.paidTotal))+progressBar(totals.paidPercent,I18n.fragment('Доля оплаты'))+entry(I18n.fragment('Задолженность'),'',money(totals.debtTotal)),shortcut('finance-admin',I18n.fragment('Сводка')))}
  ${panel(I18n.fragment('Последние действия'),list(audit.slice(0,3),x=>entry(actions[x.action]||I18n.fragment('Изменение записи'),x.actor||I18n.fragment('Система'),shortDate(x.createdAt)),I18n.fragment('Журнал пуст')),shortcut('audit',I18n.fragment('Журнал')))}</div>
  <div class="layout"><section class="panel"><div class="panel-head"><div class="panel-title">Студенты</div>${shortcut("people",I18n.fragment("Реестр"))}<span class="badge">${students.length} записей</span></div><table class="table"><thead><tr><th>СТУДЕНТ</th><th>ГРУППА</th><th>ЛОГИН</th><th>ОСТАТОК</th></tr></thead><tbody>${students.slice().sort((a,b)=>a.fullName.localeCompare(b.fullName,"ru")).slice(0,5).map(s=>`<tr><td><b>${escapeHtml(s.fullName)}</b><div class="subtle">${escapeHtml(s.email)}</div></td><td>${escapeHtml(s.groupName)}</td><td><code>${escapeHtml(s.login||'')}</code></td><td>${money(Number(s.contractTotal)-Number(s.contractPaid))}</td></tr>`).join('')}</tbody></table></section><section class="panel"><div class="panel-head"><div class="panel-title">Добавить курс</div></div><form id="courseForm"><input class="input" name="title" placeholder="Название курса" required style="width:100%;margin-bottom:9px"><select class="input" name="teacherId" required style="width:100%;margin-bottom:9px">${teachers.map(t=>`<option value="${t.id}">${escapeHtml(t.name)}</option>`).join('')}</select><div class="toolbar"><input class="input" name="credits" type="number" value="3" min="1" placeholder="Кредиты"><input class="input" name="capacity" type="number" value="30" min="1" placeholder="Мест"></div><input class="input" name="description" placeholder="Описание" style="width:100%;margin-bottom:12px"><button class="primary">Создать курс</button></form></section></div>`; wireGo();
  $('#courseForm').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));d.teacherId=+d.teacherId;d.credits=+d.credits;d.capacity=+d.capacity;try{await api('/courses',{method:'POST',body:JSON.stringify(d)});toast(I18n.fragment('Курс создан'));admin();}catch(err){toast(err.message);}};
}
function wireGo(){document.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>navigate(b.dataset.go));}

async function studentDashboard(){
 const [d,tasks,gpa]=await Promise.all([api('/dashboard/student'),api('/assignments'),api('/offerings/gpa')]);
 const k=d.kpis,marked=d.attendance.overall.total>0;
 if(gpa.cumulativeGpa!=null){
   k.earnedCredits=gpa.credits;
   k.curriculumPercent=Math.min(100,Math.round(gpa.credits*100/k.requiredCredits));
 }
 view.innerHTML=`<div class="grid">${stat('GPA',gpa.cumulativeGpa!=null?Number(gpa.cumulativeGpa).toLocaleString(I18n.locale(),{minimumFractionDigits:2,maximumFractionDigits:2}):d.recentGrades.length?Number(k.gpa).toLocaleString(I18n.locale(),{minimumFractionDigits:2,maximumFractionDigits:2}):'—',gpa.cumulativeGpa!=null?I18n.fragment('по семестрам · предварительно'):I18n.fragment('старый журнал · предварительно'),'grades')}${stat(I18n.fragment('Кредиты'),k.earnedCredits+' / '+k.requiredCredits,k.curriculumPercent+I18n.fragment('% учебного плана'),'courses',Number(k.curriculumPercent))}${stat(I18n.fragment('Посещаемость'),marked?I18n.number(k.attendancePercent/100,{style:'percent',maximumFractionDigits:1}):'—',marked?I18n.fragment('за весь период'):I18n.fragment('пока нет отметок'),'attendance',marked?Number(k.attendancePercent):null)}${stat(I18n.fragment('К оплате'),money(k.debt),I18n.fragment('остаток по контракту'),'finance')}</div>
 <div class="layout">${lessons(d.upcoming)}${panel(I18n.fragment('Оценки без семестра'),list(d.recentGrades,g=>entry(g.course,g.assessment,String(g.score)),I18n.fragment('Нет оценок')),shortcut('offerings',I18n.fragment('По семестрам')))}</div>
 <div class="layout">${panel(I18n.fragment('Задания'),list(tasks.filter(x=>!x.submittedAt).slice(0,4),x=>entry(x.title,x.course,x.dueAt?shortDate(x.dueAt):I18n.fragment('Без срока')),I18n.fragment('Нет активных заданий')),shortcut('assignments',I18n.fragment('Все')))}${inbox(d.notifications)}</div>`;wireGo();
}
async function attendance(){
 if(currentUser.role==='STUDENT') {const [s,h]=await Promise.all([api(`/attendance/students/${currentUser.personId}/summary`),api(`/attendance/students/${currentUser.personId}/history`)]);const overall=s.overall||{};view.innerHTML=`<div class="grid">${stat(I18n.fragment('Посещаемость'),`${I18n.number((overall.rate||0)/100,{style:'percent',maximumFractionDigits:1})}`,I18n.fragment('общий показатель'),'◉')}${stat(I18n.fragment('Занятий'),overall.total||0,I18n.fragment('учтено в системе'),'▦')}${stat(I18n.fragment('Пропусков'),overall.absent||0,I18n.fragment('без уважительной причины'),'!')}${stat(I18n.fragment('Опозданий'),overall.late||0,I18n.fragment('учтено занятий'),'◷')}</div>${panel(I18n.fragment('По семестрам'),list(s.bySemester||[],x=>entry(x.semester,x.total+I18n.fragment(' занятий'),I18n.number(x.rate/100,{style:'percent',maximumFractionDigits:1})),I18n.fragment('Нет отметок за семестр')))}${panel(I18n.fragment('По курсам'),list(s.byCourse||[],x=>entry(x.title,x.total+I18n.fragment(' занятий'),I18n.number(x.rate/100,{style:'percent',maximumFractionDigits:1})),I18n.fragment('Нет отметок по курсам')))}${panel(I18n.fragment('История посещений'),h.length?I18n.tpl`<table class="table"><thead><tr><th>ДАТА</th><th>ПРЕДМЕТ</th><th>СТАТУС</th><th>ПРИМЕЧАНИЕ</th></tr></thead><tbody>${h.map(x=>`<tr><td>${escapeHtml(I18n.date(x.date))}</td><td>${escapeHtml(x.course)}</td><td>${escapeHtml(I18n.status(x.status))}</td><td>${escapeHtml(x.note||'')}</td></tr>`).join('')}</tbody></table>`:I18n.fragment('<div class="empty">Отметок пока нет</div>'))}`;return;}
 if(currentUser.role==='ADMIN'){const s=await api('/admin/attendance/summary');view.innerHTML=panel(I18n.fragment('Общая статистика посещаемости'),`<pre>${escapeHtml(JSON.stringify(s,null,2))}</pre>`);return;}
 const courses=await api('/attendance/teacher/courses');view.innerHTML=panel(I18n.fragment('Отметить посещаемость'),I18n.tpl`<form id="attendanceForm"><div class="toolbar"><select class="input" name="scheduleId" required>${courses.map(c=>`<option value="${c.scheduleId}">${escapeHtml(c.title)} · ${escapeHtml(c.groupName||I18n.fragment('общий'))} · ${[I18n.fragment('Пн'),I18n.fragment('Вт'),I18n.fragment('Ср'),I18n.fragment('Чт'),I18n.fragment('Пт'),I18n.fragment('Сб'),I18n.fragment('Вс')][c.dayOfWeek-1]} ${I18n.time(c.startsAt)}${c.substitutionDate ? I18n.fragment(" · замена ") + escapeHtml(c.substitutionDate) : ""}</option>`).join('')}</select><input class="input" type="date" name="date" value="${campusDate()}" required><button type="button" class="btn" id="loadRoster">Загрузить студентов</button></div><div id="roster"></div><button class="primary" id="saveAttendance" style="display:none">Сохранить отметки</button></form>`);
 const f=$('#attendanceForm');
 const setSubDate=()=>{const date=courses[f.elements.scheduleId.selectedIndex]?.substitutionDate;if(date)f.elements.date.value=date};
 f.elements.scheduleId.addEventListener('change',setSubDate);setSubDate();
 let revision=0;
 function clearRoster(){
   revision++;
   $('#roster').replaceChildren();
   $('#saveAttendance').style.display='none';
 }
 f.elements.date.onchange=clearRoster;
 f.elements.scheduleId.onchange=()=>{
   clearRoster();
   const slot=courses.find(c=>String(c.scheduleId)===f.elements.scheduleId.value);
   if(slot) f.elements.date.value=previousLesson(slot.dayOfWeek);
 };
 f.elements.scheduleId.onchange();
 $('#loadRoster').disabled=!courses.length;
 $('#loadRoster').onclick=async()=>{try{
   clearRoster();
   const request=revision;const r=await api(`/attendance/roster?scheduleId=${f.elements.scheduleId.value}&date=${f.elements.date.value}`);if(request!==revision)return;$('#roster').innerHTML=r.map(x=>I18n.tpl`<div class="toolbar"><div class="lesson"><b>${escapeHtml(x.fullName)}</b><small>${escapeHtml(x.groupName)}</small></div><select aria-label="Статус · ${escapeHtml(x.fullName)}" class="input" data-status="${x.studentId}"><option value="PRESENT">Присутствует</option><option value="ABSENT">Отсутствует</option><option value="LATE">Опоздал</option><option value="EXCUSED">Уважительная причина</option></select><input class="input" data-note="${x.studentId}" placeholder="Комментарий" value="${escapeHtml(x.note||'')}"></div>`).join('')||I18n.fragment('<div class="empty">Нет записанных студентов</div>');for(const row of r){
   if(row.status) f.querySelector('[data-status="'+row.studentId+'"]').value=row.status;
 }
 if(r.length) $('#saveAttendance').style.display='inline-block';}catch(e){toast(e.message)}};
 f.onsubmit=async e=>{e.preventDefault();const entries=[...document.querySelectorAll('[data-status]')].map(x=>({studentId:+x.dataset.status,status:x.value,note:document.querySelector(`[data-note="${x.dataset.status}"]`).value}));try{await api('/attendance/batch',{method:'PUT',body:JSON.stringify({scheduleId:+f.elements.scheduleId.value,date:f.elements.date.value,entries})});toast(I18n.fragment('Посещаемость сохранена'));}catch(err){toast(err.message)}};
}
async function notificationsPage(){const [rows,count]=await Promise.all([api('/notifications'),api('/notifications/unread-count')]);view.innerHTML=panel(I18n.tpl`Центр уведомлений · ${count.count} непрочитанных`,I18n.tpl`<div class="toolbar"><button id="readAll" class="btn">Отметить все прочитанными</button></div>${rows.map(n=>`<article class="schedule-row"><div class="lesson"><b>${escapeHtml(n.title)}</b><small>${escapeHtml(n.message)} · ${escapeHtml(n.createdAt?I18n.date(n.createdAt,{dateStyle:'medium',timeStyle:'short'}):'')}</small></div>${n.readAt?'':'<button class="btn" data-read="'+n.id+I18n.fragment('">Прочитано</button>')}${n.link?I18n.tpl`<button class="btn" data-link="${escapeHtml(n.link)}">Открыть</button>`:''}</article>`).join('')||I18n.fragment('<div class="empty">Уведомлений пока нет</div>')}`);$('#readAll').onclick=async()=>{await api('/notifications/read-all',{method:'PATCH'});notificationsPage()};document.querySelectorAll('[data-read]').forEach(b=>b.onclick=async()=>{await api(`/notifications/${b.dataset.read}/read`,{method:'PATCH'});notificationsPage()});document.querySelectorAll('[data-link]').forEach(b=>b.onclick=()=>navigate(b.dataset.link.replace('/','')));}
async function peoplePage(){const [students,teachers,groups]=await Promise.all([api('/students'),api('/teachers'),api('/admin/groups')]);view.innerHTML=`${panel(I18n.fragment('Добавить студента'),I18n.tpl`<form id="newStudent" class="toolbar"><input class="input" name="fullName" placeholder="ФИО" required><input class="input" name="email" type="email" placeholder="Email" required><select class="input" name="groupId">${groups.map(g=>`<option value="${g.id}">${escapeHtml(g.groupName)}</option>`).join('')}</select><input class="input" name="contractTotal" type="number" placeholder="Контракт" required><input class="input" name="contractPaid" type="number" placeholder="Оплачено" required><button class="primary">Создать аккаунт</button></form><p class="subtle">При создании сервер выдаст шестизначный логин и временный пароль.</p>`)}${panel(I18n.fragment('Студенты'),I18n.tpl`<table class="table"><thead><tr><th>ФИО / Email</th><th>Группа</th><th>Логин</th><th>Аккаунт</th></tr></thead><tbody>${students.map(s=>I18n.tpl`<tr><td>${escapeHtml(s.fullName)}<div class="subtle">${escapeHtml(s.email)}</div></td><td>${escapeHtml(s.groupName)}</td><td>${escapeHtml(s.login||'')}</td><td><button class="btn" data-toggle-student="${s.id}" data-enabled="${s.enabled!==false}">${s.enabled===false?I18n.fragment('Разблокировать'):I18n.fragment('Заблокировать')}</button><button class="btn" data-recovery="${s.id}" ${s.enabled===false?'disabled':''}>Ссылка восстановления</button></td></tr>`).join('')}</tbody></table>`)}${panel(I18n.fragment('Группы и преподаватели'),I18n.tpl`${groups.map(g=>`<div class="schedule-row"><b>${escapeHtml(g.groupName)}</b><span>${escapeHtml(g.programName)}</span></div>`).join('')}<h4>Преподаватели · ${teachers.length}</h4>${teachers.map(t=>`<div class="schedule-row">${escapeHtml(t.name||t.fullName)} · ${escapeHtml(t.email||'')}</div>`).join('')}`)}`;
 view.insertAdjacentHTML('beforeend',panel(I18n.fragment('Добавить преподавателя'),I18n.tpl`<form id="newTeacher" class="toolbar"><input class="input" name="fullName" placeholder="ФИО преподавателя" required><input class="input" name="email" type="email" placeholder="Email" required><button class="primary">Создать профиль</button></form>`)+panel(I18n.fragment('Создать учебную группу'),I18n.tpl`<form id="newGroup" class="toolbar"><input class="input" name="groupName" placeholder="Например, SE-26-12" required><input class="input" name="programName" placeholder="Направление" required><input class="input" name="admissionYear" type="number" min="0" max="99" placeholder="Год: 26" required><input class="input" name="groupNumber" type="number" min="0" max="99" placeholder="Номер: 12" required><input class="input" name="requiredCredits" type="number" min="1" max="300" placeholder="Кредиты" value="120" required><button class="primary">Создать группу</button></form>`));
 document.querySelectorAll('[data-recovery]').forEach(button => button.onclick = async () => {
   if (!confirm(I18n.fragment('Личность студента подтверждена? Предыдущая ссылка перестанет работать.'))) return;
   button.disabled = true;
   try {
     const {token} = await api('/admin/students/' + button.dataset.recovery + '/recovery', {method:'POST'});
     prompt(I18n.fragment('Передайте ссылку лично студенту. Она действует 15 минут.'), location.origin + '/#reset=' + token);
   } catch (error) { toast(error.message); }
   finally { button.disabled = false; }
 });
 $('#newStudent').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));for(const k of ['groupId','contractTotal','contractPaid'])d[k]=Number(d[k]);try{const r=await api('/admin/students',{method:'POST',body:JSON.stringify(d)});alert(I18n.tpl`Логин: ${r.login}\nВременный пароль: ${r.temporaryPassword}`);peoplePage()}catch(err){toast(err.message)}};$('#newTeacher').onsubmit=async e=>{e.preventDefault();try{const r=await api('/admin/teachers',{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(e.target)))});alert(I18n.tpl`Логин: ${r.login}\nВременный пароль: ${r.temporaryPassword}`);peoplePage()}catch(err){toast(err.message)}};$('#newGroup').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));for(const k of ['admissionYear','groupNumber','requiredCredits'])d[k]=Number(d[k]);try{await api('/admin/groups',{method:'POST',body:JSON.stringify(d)});toast(I18n.fragment('Группа создана'));peoplePage()}catch(err){toast(err.message)}};document.querySelectorAll('[data-toggle-student]').forEach(b=>b.onclick=async()=>{try{await api(`/admin/students/${b.dataset.toggleStudent}/enabled`,{method:'PATCH',body:JSON.stringify({enabled:b.dataset.enabled!=='true'})});peoplePage()}catch(e){toast(e.message)}})}
async function scheduleAdmin(start=campusDate()){const offerings=await api('/offerings'),groups=await api('/admin/groups'),courses=await api('/courses'),events=await api(`/schedule/week?from=${start}`);view.innerHTML=`${panel(I18n.fragment('Создать регулярное занятие'),I18n.tpl`<form id="newSlot" class="toolbar"><label>Проведение<select class="input" name="offeringId"><option value="">Без семестра</option>${offerings.map(o=>`<option value="${o.id}">${escapeHtml(o.course)} · ${escapeHtml(o.semester)} · ${escapeHtml(o.groupName)} №${o.id}</option>`).join("")}</select></label><select class="input" name="courseId">${courses.map(c=>`<option value="${c.id}">${escapeHtml(c.title)}</option>`).join('')}</select><select class="input" name="groupName" required><option value="">Выберите группу</option>${groups.map(g=>`<option>${escapeHtml(g.groupName)}</option>`).join('')}</select><select class="input" name="dayOfWeek">${[I18n.fragment('Пн'),I18n.fragment('Вт'),I18n.fragment('Ср'),I18n.fragment('Чт'),I18n.fragment('Пт'),I18n.fragment('Сб'),I18n.fragment('Вс')].map((x,i)=>`<option value="${i+1}">${x}</option>`).join('')}</select><input class="input" name="startsAt" type="time" required><input class="input" name="endsAt" type="time" required><input class="input" name="room" placeholder="Аудитория" required><button class="primary">Добавить занятие</button></form>`)}${panel(I18n.fragment('Занятия за неделю'),I18n.fragment('<label>Дата недели <input id="weekDate" type="date" value="')+start+'"></label>'+(events.map(x=>I18n.tpl`<article class="schedule-row"><div class="time">${escapeHtml(I18n.date(x.date))}<br>${I18n.time(x.startsAt)}</div><div class="bar ${x.status==='CANCELLED'?'yellow':''}"></div><div class="lesson"><b>${escapeHtml(x.course)} · ${escapeHtml(x.groupName||I18n.fragment('общий курс'))}</b><small>${escapeHtml(x.teacher)} · ${escapeHtml(x.room||'')} · ${escapeHtml(I18n.status(x.status))}</small></div><button class="btn" data-override="${x.scheduleId}" data-date="${x.date}" data-start="${x.startsAt}" data-end="${x.endsAt}" data-room="${escapeHtml(x.room||'')}">Перенести / отменить</button></article>`).join('')||I18n.fragment('<div class="empty">Нет занятий на этой неделе</div>')))}`;$('#weekDate').onchange=e=>{if(e.target.value)scheduleAdmin(e.target.value).catch(err=>toast(err.message))}; const slotForm=$('#newSlot');slotForm.elements.offeringId.onchange=()=>{slotForm.elements.courseId.disabled=slotForm.elements.groupName.disabled=!!slotForm.elements.offeringId.value};$('#newSlot').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));if(d.offeringId)d.offeringId=+d.offeringId;else{delete d.offeringId;d.courseId=+d.courseId}d.dayOfWeek=+d.dayOfWeek;try{await api('/schedule',{method:'POST',body:JSON.stringify(d)});toast(I18n.fragment('Занятие создано'));scheduleAdmin(start)}catch(err){toast(err.message)}};wireOverrides(events,start);}
async function financeAdmin(){const d=await api('/admin/finance'),t=d.totals;view.innerHTML=`<div class="grid">${stat(I18n.fragment('Начислено'),money(t.contractTotal),I18n.fragment('контракты студентов'),'◇')}${stat(I18n.fragment('Оплачено'),money(t.paidTotal),I18n.tpl`${t.paidPercent}% от суммы`,'✓')}${stat(I18n.fragment('Задолженность'),money(t.debtTotal),I18n.fragment('остаток по контрактам'),'!')}${stat(I18n.fragment('Должников'),d.debtors.length,I18n.fragment('студентов'),'♙')}</div>${panel(I18n.fragment('Должники'),I18n.tpl`<table class="table"><thead><tr><th>СТУДЕНТ</th><th>ГРУППА</th><th>КОНТРАКТ</th><th>ОПЛАЧЕНО</th><th>ДОЛГ</th></tr></thead><tbody>${d.debtors.map(s=>`<tr><td>${escapeHtml(s.fullName)}</td><td>${escapeHtml(s.groupName)}</td><td>${money(s.contractTotal)}</td><td>${money(s.contractPaid)}</td><td>${money(s.debt)}</td></tr>`).join('')}</tbody></table>`)}${panel(I18n.fragment('Объявление'),I18n.tpl`<form id="announcement"><input class="input" name="title" placeholder="Заголовок" required><select class="input" name="audience"><option value="ALL">Все</option><option value="STUDENTS">Студенты</option><option value="TEACHERS">Преподаватели</option></select><textarea class="input" name="message" placeholder="Сообщение" required></textarea><button class="primary">Опубликовать</button></form>`)}`;await paymentForm();$('#announcement').onsubmit=async e=>{e.preventDefault();try{await api('/admin/announcements',{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(e.target)))});toast(I18n.fragment('Объявление отправлено'))}catch(err){toast(err.message)}}}
async function auditPage(){const rows=await api('/notifications/audit');view.innerHTML=panel(I18n.fragment('Последние действия'),rows.length?I18n.tpl`<table class="table"><thead><tr><th>ВРЕМЯ</th><th>ПОЛЬЗОВАТЕЛЬ</th><th>ДЕЙСТВИЕ</th><th>ОБЪЕКТ</th></tr></thead><tbody>${rows.map(x=>`<tr><td>${escapeHtml(x.createdAt?I18n.date(x.createdAt,{dateStyle:'medium',timeStyle:'short'}):'')}</td><td>${escapeHtml(x.actor||'')}</td><td>${escapeHtml(x.action)}</td><td>${escapeHtml(x.objectType||'')} ${escapeHtml(x.objectId||'')}</td></tr>`).join('')}</tbody></table>`:I18n.fragment('<div class="empty">Записей пока нет</div>'))}

async function boot(){
  try { const user=await api('/auth/me'); showApp(user); }
  catch { showLogin(); }
}
$('#login-form').onsubmit=async e=>{
  e.preventDefault();$('#login-error').textContent='';
  const form=Object.fromEntries(new FormData(e.target));
  try { const user=await api('/auth/login',{method:'POST',body:JSON.stringify(form)});e.target.reset();showApp(user); }
  catch(error){$('#login-error').textContent=error instanceof TypeError ? I18n.fragment('Не удалось войти. Проверь, запущен ли сервер.') : error.message;}
};
$('#accountExit').onclick=()=>$('#logoutBtn').click();
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&$('#accountMenu').open){$('#accountMenu').open=false;$('#topAvatar').focus()}});
$('#logoutBtn').onclick=async()=>{try{await api('/auth/logout',{method:'POST'});}catch(error){toast(error.message);return;} location.replace('/');};
$('#nav').onclick=e=>{const button=e.target.closest('[data-page]');if(button)navigate(button.dataset.page);};
document.addEventListener('click',e=>{const button=e.target.closest('.top-actions [data-page]');if(button)navigate(button.dataset.page)});
setInterval(refreshUnread,30000);

function startRecovery(token) {
  history.replaceState(null, '', location.pathname);
  showLogin();
  $('#login-form').hidden = true;
  $('.login-card h1').textContent = I18n.fragment('Восстановление доступа');
  $('.login-intro').textContent = I18n.fragment('Введите минимум 12 символов. Пароль должен помещаться в 72 байта UTF-8.');
  const form = $('#recovery-form');
  form.hidden = false;
  form.onsubmit = async event => {
    event.preventDefault();
    const password = $('#new-password').value;
    const error = $('#recovery-error');
    if (password !== $('#confirm-password').value) {
      error.textContent = I18n.fragment('Пароли не совпадают');
      return;
    }
    const submit = form.querySelector('button');
    submit.disabled = true;
    try {
      await api('/auth/recovery', {method:'POST', body:JSON.stringify({token,password})});
      form.reset();
      alert(I18n.fragment('Пароль изменён. Войдите с новым паролем.'));
      location.replace('/');
    } catch (e) { error.textContent = e.message; }
    finally { submit.disabled = false; }
  };
}
installControls();
if (location.hash.startsWith('#reset=')) startRecovery(location.hash.slice(7));
else boot();

document.addEventListener('campus:language', async () => {
  if (!currentUser) {
    if ($('#recovery-form').hidden === false) {
      $('.login-card h1').textContent=I18n.t('Восстановление доступа');
      $('.login-intro').textContent=I18n.t('Введите минимум 12 символов. Пароль должен помещаться в 72 байта UTF-8.');
    }
    return;
  }
  updateShell(currentUser);
  const page=view.dataset.page || 'overview';
  const fields=[...view.querySelectorAll('input,select,textarea')];
  const values=fields.map(el=>({value:el.value,checked:el.checked,files:el.files}));
  const focused=fields.indexOf(document.activeElement);
  await navigate(page);
  [...view.querySelectorAll('input,select,textarea')].forEach((el,i)=>{
    const saved=values[i]; if(!saved) return;
    if(el.type==='file') { if(saved.files) el.files=saved.files; }
    else { el.value=saved.value; if(el.type==='checkbox'||el.type==='radio') el.checked=saved.checked; }
  });
  if(focused>=0) view.querySelectorAll('input,select,textarea')[focused]?.focus();
});
