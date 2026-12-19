const $ = s => document.querySelector(s);
const view = $('#view');
let currentUser = null;
let csrfToken = null;
const headings = { offerings:'Курсы по семестрам', terms:'Учебные периоды', overview:'Обзор', schedule:'Расписание', grades:'Оценки', courses:'Курсы', finance:'Оплата контракта', teacher:'Кабинет учителя', admin:'Администрирование', attendance:'Посещаемость', assignments:'Задания', notifications:'Уведомления', people:'Люди и группы', 'schedule-admin':'Управление расписанием', 'finance-admin':'Финансовая сводка', audit:'Журнал действий' };
const money = n => new Intl.NumberFormat('ru-RU').format(Number(n || 0)) + ' сом';

async function api(path, options = {}) {
  const method=(options.method||'GET').toUpperCase();
  const headers={...(options.body instanceof FormData?{}:{'Content-Type':'application/json'}),...(options.headers||{})};
  if(!['GET','HEAD','OPTIONS'].includes(method)){
    if(!csrfToken){const tokenResponse=await fetch('/api/auth/csrf');if(tokenResponse.ok)csrfToken=(await tokenResponse.json()).token;}
    if(csrfToken)headers['X-XSRF-TOKEN']=csrfToken;
  }
  const response = await fetch('/api' + path, { ...options, method, headers });
  if (!response.ok) {
    let body = {}; try { body = await response.json(); } catch {}
    throw new Error(body.message || `Ошибка сервера (${response.status})`);
  }
  if (response.status === 204) return null;
  return response.json();
}
function toast(message) { const el=$('#toast'); el.textContent=message; el.classList.add('show'); setTimeout(()=>el.classList.remove('show'),2600); }
function initials(name) { return (name||'').trim().split(/\s+/).slice(0,2).map(x=>x[0]).join('').toUpperCase() || '??'; }
function roleLabel(role, group) { return role==='STUDENT' ? `Студент · ${group}` : role==='TEACHER' ? 'Преподаватель' : 'Администратор'; }
function showLogin() { currentUser=null; $('#appShell').style.display='none'; $('#login-screen').style.display='grid'; }
function showApp(user) {
  currentUser=user;
  $('#login-screen').style.display='none'; $('#appShell').style.display='flex';
  document.querySelector('.top-actions').prepend($('#themeMode'));
  $('#profileName').textContent=user.fullName; $('#profileRole').textContent=roleLabel(user.role,user.groupName);
  $('#profileAvatar').textContent=initials(user.fullName); $('#topAvatar').textContent=initials(user.fullName);$('#accountName').textContent=user.fullName;$('#accountLogin').textContent=user.username;
  const hour=new Date().getHours(), greeting=hour<12?'Доброе утро':hour<18?'Добрый день':'Добрый вечер';
  $('#welcomeGreeting').textContent=greeting+', '+user.fullName;
  $('.welcome p').textContent={STUDENT:'Ваш учебный план, расписание и результаты',TEACHER:'Ваши занятия, курсы и работы студентов',ADMIN:'Сводка по университету и управление обучением'}[user.role];
  $('#welcomeDate').textContent=new Intl.DateTimeFormat('ru-RU',{weekday:'long',day:'numeric',month:'long',year:'numeric'}).format(new Date()).toUpperCase();
  document.querySelectorAll('[data-roles]').forEach(el=>el.style.display=el.dataset.roles.split(',').includes(user.role)?'flex':'none');
  document.querySelectorAll('.admin-only').forEach(el=>el.style.display=user.role==='ADMIN'?'flex':'none');
  navigate('overview');
  refreshUnread();
}
async function refreshUnread(){try{const d=await api('/notifications/unread-count');const n=Number(d.count||0);$('#navUnread').textContent=n||'';$('#topUnread').textContent=n||'';}catch{}}
function escapeHtml(value) { return String(value).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
function stat(label,value,note,icon) { return `<article class="card stat"><div class="stat-head">${label}<span class="stat-icon">${glyph(outlines[icon]?icon:'grades')}</span></div><div class="stat-value">${value}</div><div class="stat-note">${note}</div></article>`; }
function panel(title,body,action='') { return `<section class="panel"><div class="panel-head"><div class="panel-title" role="heading" aria-level="2">${title}</div>${action}</div>${body}</section>`; }
function navigate(page) { if(!currentUser)return; $('#pageTitle').textContent=headings[page]||headings.overview; document.querySelectorAll('.nav-item').forEach(b=>{const active=b.dataset.page===page;b.classList.toggle('active',active);if(active)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current');}); render(page); }
async function render(page) {
  view.innerHTML='<div class="panel placeholder" role="status">Загрузка…</div>';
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
    if(page==='terms') return await termsPage();
    if(page==='audit') return await auditPage();
  } catch(error) { view.innerHTML=`<section class="panel empty">Не удалось загрузить данные: ${escapeHtml(error.message)}</section>`; }
}








async function schedule(start=new Date(campusDate()+"T12:00:00Z")) {
  const from=new Date(start);from.setUTCDate(from.getUTCDate()-((from.getUTCDay()+6)%7));const date=from.toISOString().slice(0,10),items=await api(`/schedule/week?from=${date}`),days=['Понедельник','Вторник','Среда','Четверг','Пятница','Суббота','Воскресенье'];
  const body=items.length?days.map((day,index)=>{const rows=items.filter(x=>new Date(`${x.date}T12:00:00`).getDay()===(index+1)%7);return rows.length?`<h4>${day}</h4>`+rows.map(x=>`<div class="schedule-row"><div class="time">${escapeHtml(String(x.date))}<br>${escapeHtml(String(x.startsAt).slice(0,5))}–${escapeHtml(String(x.endsAt).slice(0,5))}</div><div class="bar ${x.status==='CANCELLED'?'yellow':''}"></div><div class="lesson"><b>${escapeHtml(x.course)}</b><small>${escapeHtml(x.teacher)} · ${escapeHtml(x.status==='CANCELLED'?'Занятие отменено':x.status==='MOVED'?'Перенесено':x.groupName||'')}</small></div><div class="room">${escapeHtml(x.room||'')}</div></div>`).join(''):''}).join(''):'<div class="empty">На этой неделе занятий нет</div>';
  view.innerHTML=panel('Календарь занятий',`<div class="toolbar"><button class="btn" id="prevWeek">← Предыдущая</button><span>${date}</span><button class="btn" id="nextWeek">Следующая →</button><a id="exportIcs" class="btn" href="/api/schedule/week.ics?from=${date}" download>Скачать ICS</a></div>${body}`);
  $('#prevWeek').onclick=()=>{from.setUTCDate(from.getUTCDate()-7);schedule(from).catch(e=>toast(e.message))};$('#nextWeek').onclick=()=>{from.setUTCDate(from.getUTCDate()+7);schedule(from).catch(e=>toast(e.message))};
}
async function grades() {
  const items=await api(`/students/${currentUser.personId}/grades`);
  view.innerHTML=panel('Мои оценки',items.length?`<table class="table"><thead><tr><th>ДИСЦИПЛИНА</th><th>РАБОТА</th><th>ОЦЕНКА</th><th>ДАТА</th></tr></thead><tbody>${items.map(x=>`<tr><td><b>${escapeHtml(x.course)}</b></td><td>${escapeHtml(x.assessment)}</td><td><span class="score">${x.score} / 100</span></td><td>${x.gradedAt}</td></tr>`).join('')}</tbody></table>`:'<div class="empty">Оценки появятся после проверки работ</div>');
}
async function courses() {
  const all=await api('/courses'), mine=currentUser.role==='STUDENT'?await api(`/students/${currentUser.personId}/courses`):[], ids=new Set(mine.map(c=>c.id));
  view.innerHTML=`<div class="panel-head"><div><div class="panel-title">Каталог курсов</div><div class="subtle">${currentUser.role==='STUDENT'?'Выбери дисциплины на этот семестр':'Курсы учебного портала'}</div></div></div><div class="course-grid">${all.map(c=>`<article class="card course-card"><span class="badge">${c.credits} кредита</span><h3>${escapeHtml(c.title)}</h3><p>${escapeHtml(c.description||'')}</p><div class="course-meta">◉ ${escapeHtml(c.teacher)}<br><br>⌂ ${c.enrolled} / ${c.capacity} мест</div>${currentUser.role==='STUDENT'?`<button class="btn" data-enroll="${c.id}" ${ids.has(c.id)||c.enrolled>=c.capacity?'disabled':''}>${ids.has(c.id)?'Вы записаны':c.enrolled>=c.capacity?'Мест нет':'Записаться на курс'}</button>`:''}</article>`).join('')}</div>`;
  document.querySelectorAll('[data-enroll]').forEach(b=>b.onclick=async()=>{try{await api(`/students/${currentUser.personId}/courses/${b.dataset.enroll}`,{method:'POST'});toast('Вы записаны на курс');courses();}catch(e){toast(e.message);}});
}
async function finance() {
  const s=await api(`/students/${currentUser.personId}`),paid=Number(s.contractPaid),total=Number(s.contractTotal),p=Math.round(paid/total*100);
  view.innerHTML=`<div class="layout">${panel('Оплата обучения',`<div class="subtle">Данные контракта из личного профиля</div><div class="stat-value">${money(total-paid)}</div><div class="stat-note">остаток к оплате по контракту</div><div class="progress-label"><span>Оплачено ${money(paid)}</span><b>${p}%</b></div><div class="progress"><i style="width:${p}%"></i></div><div class="green-box"><div><b>Контракт студента № ${s.id}</b><small>Общая стоимость · ${money(total)}</small></div><span class="badge">${p===100?'Оплачен':'Активен'}</span></div>`)}${panel('Сведения об оплате','<div class="empty">История платежей и даты платежей пока не ведутся в базе. Здесь отображается подтверждённая сумма контракта и остаток.</div>')}</div>`;
}
async function teacher() {
  const [d,gs]=await Promise.all([api('/dashboard/teacher'),api('/grades')]);
  const coursesForTeacher=d.courses;
  view.innerHTML=`<div class="grid">${stat('Мои курсы',d.courses.length,'активных дисциплин','courses')}${stat('Студенты',d.students,'на ваших курсах','people')}${stat('Оценки',gs.length,'записей в журнале','grades')}${stat('На проверке',d.pending,'работ студентов','assignments')}</div>
  <div class="layout">${lessons(d.upcoming)}${panel('Мои курсы',list(d.courses,c=>entry(c.title,'Записано студентов: '+c.enrolled),'Нет назначенных курсов'),shortcut('attendance','Посещаемость'))}</div>
  <div class="layout"><section class="panel"><div class="panel-head"><div class="panel-title">Выставить оценку</div></div><form id="gradeForm"><div class="toolbar"><select class="input" name="courseId" id="gradeCourse" required>${coursesForTeacher.map(c=>`<option value="${c.id}">${escapeHtml(c.title)}</option>`).join('')}</select><select class="input" name="studentId" id="gradeStudent" required><option value="">Сначала выберите курс</option></select></div><div class="toolbar"><input class="input" name="assessment" placeholder="Название работы" required><input class="input" name="score" type="number" min="0" max="100" placeholder="Баллы / 100" required><button class="primary" ${coursesForTeacher.length?'':'disabled'}>Сохранить оценку</button></div></form></section>${recentGrades(gs)}</div><div class="layout">${inbox(d.notifications)}${panel('Работы студентов',shortcut('assignments','Задания'))}</div>`; wireGo();
  const loadRoster=async()=>{const c=$('#gradeCourse').value;if(!c)return;try{const roster=await api(`/teacher/courses/${c}/students`);$('#gradeStudent').innerHTML=roster.map(s=>`<option value="${s.id}">${escapeHtml(s.fullName)} · ${escapeHtml(s.groupName)}</option>`).join('')||'<option value="">На курс никто не записан</option>';}catch(e){toast(e.message)}};
  $('#gradeCourse')?.addEventListener('change',loadRoster);await loadRoster();
  const form=$('#gradeForm');if(form)form.onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));d.studentId=+d.studentId;d.courseId=+d.courseId;d.score=+d.score;try{await api('/grades',{method:'POST',body:JSON.stringify(d)});toast('Оценка сохранена');teacher();}catch(err){toast(err.message);}};
}
async function teacherGrades() {
  const items=await api('/grades');
  view.innerHTML=panel('Оценки студентов',items.length?`<table class="table"><thead><tr><th>СТУДЕНТ</th><th>ДИСЦИПЛИНА</th><th>РАБОТА</th><th>БАЛЛ</th></tr></thead><tbody>${items.map(g=>`<tr><td>${escapeHtml(g.student)}</td><td>${escapeHtml(g.course)}</td><td>${escapeHtml(g.assessment)}</td><td><span class="score">${g.score}</span></td></tr>`).join('')}</tbody></table>`:'<div class="empty">Оценок пока нет</div>');
}
async function admin() {
  const [summary,students,teachers,groups,audit,finance]=await Promise.all(['/admin/summary','/students','/teachers','/admin/groups','/notifications/audit','/admin/finance'].map(p=>api(p)));
  const totals=finance.totals;
  const actions={RECOVERY_ISSUED:'Выдана ссылка для сброса',STUDENT_UNBLOCKED:'Студент разблокирован',STUDENT_BLOCKED:'Студент заблокирован',ATTENDANCE_CREATED:'Отмечена посещаемость',ATTENDANCE_UPDATED:'Изменена посещаемость',SEMESTER_CREATED:'Добавлен семестр',ACADEMIC_YEAR_CREATED:'Добавлен учебный год',STUDENT_CREATED:'Добавлен студент',STUDENT_UPDATED:'Обновлён профиль',STUDENT_ENABLED:'Доступ восстановлен',STUDENT_DISABLED:'Доступ закрыт',PASSWORD_RESET:'Пароль изменён',STUDENT_RECOVERY_ISSUED:'Создана ссылка',PASSWORD_RESET_ISSUED:'Выдана ссылка'};
  view.innerHTML=`<div class="admin-cards">${stat('Студенты',summary.students,'в реестре','people')}${stat('Преподаватели',summary.teachers,'в реестре','courses')}${stat('Группы',groups.length,'учебных групп','overview')}${stat('Курсы',summary.courses,'в каталоге','grades')}</div>
  <div class="layout">${panel('Оплата обучения',entry('Начислено','',money(totals.contractTotal))+entry('Оплачено','',money(totals.paidTotal))+progressBar(totals.paidPercent,'Доля оплаты')+entry('Задолженность','',money(totals.debtTotal)),shortcut('finance-admin','Сводка'))}
  ${panel('Последние действия',list(audit.slice(0,3),x=>entry(actions[x.action]||'Изменение записи',x.actor||'Система',shortDate(x.createdAt)),'Журнал пуст'),shortcut('audit','Журнал'))}</div>
  <div class="layout"><section class="panel"><div class="panel-head"><div class="panel-title">Студенты</div>${shortcut("people","Реестр")}<span class="badge">${students.length} записей</span></div><table class="table"><thead><tr><th>СТУДЕНТ</th><th>ГРУППА</th><th>ЛОГИН</th><th>ОСТАТОК</th></tr></thead><tbody>${students.slice().sort((a,b)=>a.fullName.localeCompare(b.fullName,"ru")).slice(0,5).map(s=>`<tr><td><b>${escapeHtml(s.fullName)}</b><div class="subtle">${escapeHtml(s.email)}</div></td><td>${escapeHtml(s.groupName)}</td><td><code>${escapeHtml(s.login||'')}</code></td><td>${money(Number(s.contractTotal)-Number(s.contractPaid))}</td></tr>`).join('')}</tbody></table></section><section class="panel"><div class="panel-head"><div class="panel-title">Добавить курс</div></div><form id="courseForm"><input class="input" name="title" placeholder="Название курса" required style="width:100%;margin-bottom:9px"><select class="input" name="teacherId" required style="width:100%;margin-bottom:9px">${teachers.map(t=>`<option value="${t.id}">${escapeHtml(t.name)}</option>`).join('')}</select><div class="toolbar"><input class="input" name="credits" type="number" value="3" min="1" placeholder="Кредиты"><input class="input" name="capacity" type="number" value="30" min="1" placeholder="Мест"></div><input class="input" name="description" placeholder="Описание" style="width:100%;margin-bottom:12px"><button class="primary">Создать курс</button></form></section></div>`; wireGo();
  $('#courseForm').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));d.teacherId=+d.teacherId;d.credits=+d.credits;d.capacity=+d.capacity;try{await api('/courses',{method:'POST',body:JSON.stringify(d)});toast('Курс создан');admin();}catch(err){toast(err.message);}};
}
function wireGo(){document.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>navigate(b.dataset.go));}

async function studentDashboard(){
 const [d,tasks]=await Promise.all([api('/dashboard/student'),api('/assignments')]);
 const k=d.kpis,marked=d.attendance.overall.total>0;
 view.innerHTML=`<div class="grid">${stat('GPA',d.recentGrades.length?Number(k.gpa).toFixed(2):'—','из 4,00 · предварительно','grades')}${stat('Кредиты',k.earnedCredits+' / '+k.requiredCredits,k.curriculumPercent+'% учебного плана','courses')}${stat('Посещаемость',marked?k.attendancePercent+'%':'—',marked?'за весь период':'пока нет отметок','attendance')}${stat('К оплате',money(k.debt),'остаток по контракту','finance')}</div>
 <div class="layout">${lessons(d.upcoming)}${recentGrades(d.recentGrades)}</div>
 <div class="layout">${panel('Задания',list(tasks.filter(x=>!x.submittedAt).slice(0,4),x=>entry(x.title,x.course,x.dueAt?shortDate(x.dueAt):'Без срока'),'Нет активных заданий'),shortcut('assignments','Все'))}${inbox(d.notifications)}</div>`;wireGo();
}
async function attendance(){
 if(currentUser.role==='STUDENT') {const [s,h]=await Promise.all([api(`/attendance/students/${currentUser.personId}/summary`),api(`/attendance/students/${currentUser.personId}/history`)]);const overall=s.overall||{};view.innerHTML=`<div class="grid">${stat('Посещаемость',`${overall.rate||0}%`,'общий показатель','◉')}${stat('Занятий',overall.total||0,'учтено в системе','▦')}${stat('Пропусков',overall.absent||0,'без уважительной причины','!')}${stat('Опозданий',overall.late||0,'учтено занятий','◷')}</div>${panel('История посещений',h.length?`<table class="table"><thead><tr><th>ДАТА</th><th>ПРЕДМЕТ</th><th>СТАТУС</th><th>ПРИМЕЧАНИЕ</th></tr></thead><tbody>${h.map(x=>`<tr><td>${escapeHtml(x.date)}</td><td>${escapeHtml(x.course)}</td><td>${escapeHtml(x.status)}</td><td>${escapeHtml(x.note||'')}</td></tr>`).join('')}</tbody></table>`:'<div class="empty">Отметок пока нет</div>')}`;return;}
 if(currentUser.role==='ADMIN'){const s=await api('/admin/attendance/summary');view.innerHTML=panel('Общая статистика посещаемости',`<pre>${escapeHtml(JSON.stringify(s,null,2))}</pre>`);return;}
 const courses=await api('/attendance/teacher/courses');view.innerHTML=panel('Отметить посещаемость',`<form id="attendanceForm"><div class="toolbar"><select class="input" name="scheduleId" required>${courses.map(c=>`<option value="${c.scheduleId}">${escapeHtml(c.title)} · ${escapeHtml(c.groupName||'общий')} · ${['Пн','Вт','Ср','Чт','Пт','Сб','Вс'][c.dayOfWeek-1]} ${String(c.startsAt).slice(0,5)}</option>`).join('')}</select><input class="input" type="date" name="date" value="${campusDate()}" required><button type="button" class="btn" id="loadRoster">Загрузить студентов</button></div><div id="roster"></div><button class="primary" id="saveAttendance" style="display:none">Сохранить отметки</button></form>`);
 const f=$('#attendanceForm');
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
   const request=revision;const r=await api(`/attendance/roster?scheduleId=${f.elements.scheduleId.value}&date=${f.elements.date.value}`);if(request!==revision)return;$('#roster').innerHTML=r.map(x=>`<div class="toolbar"><div class="lesson"><b>${escapeHtml(x.fullName)}</b><small>${escapeHtml(x.groupName)}</small></div><select aria-label="Статус · ${escapeHtml(x.fullName)}" class="input" data-status="${x.studentId}"><option value="PRESENT">Присутствует</option><option value="ABSENT">Отсутствует</option><option value="LATE">Опоздал</option><option value="EXCUSED">Уважительная причина</option></select><input class="input" data-note="${x.studentId}" placeholder="Комментарий" value="${escapeHtml(x.note||'')}"></div>`).join('')||'<div class="empty">Нет записанных студентов</div>';for(const row of r){
   if(row.status) f.querySelector('[data-status="'+row.studentId+'"]').value=row.status;
 }
 if(r.length) $('#saveAttendance').style.display='inline-block';}catch(e){toast(e.message)}};
 f.onsubmit=async e=>{e.preventDefault();const entries=[...document.querySelectorAll('[data-status]')].map(x=>({studentId:+x.dataset.status,status:x.value,note:document.querySelector(`[data-note="${x.dataset.status}"]`).value}));try{await api('/attendance/batch',{method:'PUT',body:JSON.stringify({scheduleId:+f.elements.scheduleId.value,date:f.elements.date.value,entries})});toast('Посещаемость сохранена');}catch(err){toast(err.message)}};
}
async function assignments(){const [data,{files}]=await Promise.all([api('/assignments'),api('/assignments/capabilities')]);let body=files?'':'<p>Файлы временно недоступны. Просмотр заданий открыт.</p>';if(files&&currentUser.role==='TEACHER'){const mine=(await api('/dashboard/teacher')).courses;body+=`<form id="assignmentCreate" class="toolbar"><select class="input" name="courseId" required>${mine.map(c=>`<option value="${c.id}">${escapeHtml(c.title)}</option>`).join('')}</select><input class="input" name="title" placeholder="Название задания" required><input class="input" name="dueAt" type="datetime-local" required><input class="input" name="description" placeholder="Описание"><input name="material" type="file" accept=".pdf,.txt,.png,.jpg,.jpeg,.docx"><button class="primary">Создать</button></form>`;}
 body+=data.length?data.map(a=>`<article class="panel assignment"><div class="panel-head"><div><b>${escapeHtml(a.title)}</b><div class="subtle">${escapeHtml(a.course)} · срок ${escapeHtml(a.dueAt||'')}</div></div><span class="badge">${escapeHtml(a.status||`${a.submissionCount||0} отправлено`)}</span></div><p>${escapeHtml(a.description||'')}</p>${a.score!=null?`<div class="score">${a.score} / 100 ${escapeHtml(a.teacherComment||'')}</div>`:''}${files&&a.materialName?`<a href="/api/assignments/${a.id}/material" target="_blank">Материал: ${escapeHtml(a.materialName)}</a>`:''}${!files?'':currentUser.role==='STUDENT'?`<form data-submit="${a.id}" class="toolbar"><input type="file" name="file" required accept=".pdf,.txt,.png,.jpg,.jpeg,.docx"><input class="input" name="comment" placeholder="Комментарий"><button class="btn">Отправить работу</button></form>`:`<button class="btn" data-submissions="${a.id}">Работы студентов</button><div id="subs-${a.id}"></div>`}</article>`).join(''):'<div class="empty">Заданий пока нет</div>';view.innerHTML=panel('Задания',body);
 const cf=$('#assignmentCreate');if(cf)cf.onsubmit=async e=>{e.preventDefault();const f=new FormData(cf);const fields=new FormData();for(const [k,v] of f)if(k!=='material')fields.append(k,k==='dueAt'?new Date(v).toISOString():v);if(f.get('material')?.size)fields.append('material',f.get('material'));try{await api('/assignments',{method:'POST',body:fields});toast('Задание создано');assignments()}catch(err){toast(err.message)}};
 document.querySelectorAll('[data-submit]').forEach(f=>f.onsubmit=async e=>{e.preventDefault();const fd=new FormData(f);try{await api(`/assignments/${f.dataset.submit}/submit`,{method:'POST',body:fd});toast('Работа отправлена');assignments()}catch(err){toast(err.message)}});
 document.querySelectorAll('[data-submissions]').forEach(b=>b.onclick=async()=>{try{const rows=await api(`/assignments/${b.dataset.submissions}/submissions`),box=$(`#subs-${b.dataset.submissions}`);box.innerHTML=rows.map(s=>`<div class="schedule-row"><div class="lesson"><b>${escapeHtml(s.student)}</b><small>${escapeHtml(s.status)} · ${escapeHtml(s.fileName)}</small></div><a href="/api/assignments/submissions/${s.id}/file">Скачать</a><input class="input" type="number" min="0" max="100" step="any" required placeholder="Баллы" id="sc-${s.id}"><input class="input" placeholder="Комментарий" id="cm-${s.id}"><button class="btn" data-grade-sub="${s.id}">Оценить</button></div>`).join('')||'<div class="empty">Работ ещё нет</div>';box.querySelectorAll('[data-grade-sub]').forEach(g=>g.onclick=async()=>{const id=g.dataset.gradeSub;if(!document.getElementById("sc-"+id).reportValidity())return;try{await api(`/assignments/submissions/${id}/grade`,{method:'PUT',body:JSON.stringify({score:+$(`#sc-${id}`).value,comment:$(`#cm-${id}`).value})});toast('Работа оценена');}catch(e){toast(e.message)}})}catch(e){toast(e.message)}});
}
async function notificationsPage(){const [rows,count]=await Promise.all([api('/notifications'),api('/notifications/unread-count')]);view.innerHTML=panel(`Центр уведомлений · ${count.count} непрочитанных`,`<div class="toolbar"><button id="readAll" class="btn">Отметить все прочитанными</button></div>${rows.map(n=>`<article class="schedule-row"><div class="lesson"><b>${escapeHtml(n.title)}</b><small>${escapeHtml(n.message)} · ${escapeHtml(n.createdAt||'')}</small></div>${n.readAt?'':'<button class="btn" data-read="'+n.id+'">Прочитано</button>'}${n.link?`<button class="btn" data-link="${escapeHtml(n.link)}">Открыть</button>`:''}</article>`).join('')||'<div class="empty">Уведомлений пока нет</div>'}`);$('#readAll').onclick=async()=>{await api('/notifications/read-all',{method:'PATCH'});notificationsPage()};document.querySelectorAll('[data-read]').forEach(b=>b.onclick=async()=>{await api(`/notifications/${b.dataset.read}/read`,{method:'PATCH'});notificationsPage()});document.querySelectorAll('[data-link]').forEach(b=>b.onclick=()=>navigate(b.dataset.link.replace('/','')));}
async function peoplePage(){const [students,teachers,groups]=await Promise.all([api('/students'),api('/teachers'),api('/admin/groups')]);view.innerHTML=`${panel('Добавить студента',`<form id="newStudent" class="toolbar"><input class="input" name="fullName" placeholder="ФИО" required><input class="input" name="email" type="email" placeholder="Email" required><select class="input" name="groupId">${groups.map(g=>`<option value="${g.id}">${escapeHtml(g.groupName)}</option>`).join('')}</select><input class="input" name="contractTotal" type="number" placeholder="Контракт" required><input class="input" name="contractPaid" type="number" placeholder="Оплачено" required><button class="primary">Создать аккаунт</button></form><p class="subtle">При создании сервер выдаст шестизначный логин и временный пароль.</p>`)}${panel('Студенты',`<table class="table"><thead><tr><th>ФИО / Email</th><th>Группа</th><th>Логин</th><th>Аккаунт</th></tr></thead><tbody>${students.map(s=>`<tr><td>${escapeHtml(s.fullName)}<div class="subtle">${escapeHtml(s.email)}</div></td><td>${escapeHtml(s.groupName)}</td><td>${escapeHtml(s.login||'')}</td><td><button class="btn" data-toggle-student="${s.id}" data-enabled="${s.enabled!==false}">${s.enabled===false?'Разблокировать':'Заблокировать'}</button><button class="btn" data-recovery="${s.id}" ${s.enabled===false?'disabled':''}>Ссылка восстановления</button></td></tr>`).join('')}</tbody></table>`)}${panel('Группы и преподаватели',`${groups.map(g=>`<div class="schedule-row"><b>${escapeHtml(g.groupName)}</b><span>${escapeHtml(g.programName)}</span></div>`).join('')}<h4>Преподаватели · ${teachers.length}</h4>${teachers.map(t=>`<div class="schedule-row">${escapeHtml(t.name||t.fullName)} · ${escapeHtml(t.email||'')}</div>`).join('')}`)}`;
 view.insertAdjacentHTML('beforeend',panel('Добавить преподавателя',`<form id="newTeacher" class="toolbar"><input class="input" name="fullName" placeholder="ФИО преподавателя" required><input class="input" name="email" type="email" placeholder="Email" required><button class="primary">Создать профиль</button></form>`)+panel('Создать учебную группу',`<form id="newGroup" class="toolbar"><input class="input" name="groupName" placeholder="Например, SE-26-12" required><input class="input" name="programName" placeholder="Направление" required><input class="input" name="admissionYear" type="number" min="0" max="99" placeholder="Год: 26" required><input class="input" name="groupNumber" type="number" min="0" max="99" placeholder="Номер: 12" required><input class="input" name="requiredCredits" type="number" min="1" max="300" placeholder="Кредиты" value="120" required><button class="primary">Создать группу</button></form>`));
 document.querySelectorAll('[data-recovery]').forEach(button => button.onclick = async () => {
   if (!confirm('Личность студента подтверждена? Предыдущая ссылка перестанет работать.')) return;
   button.disabled = true;
   try {
     const {token} = await api('/admin/students/' + button.dataset.recovery + '/recovery', {method:'POST'});
     prompt('Передайте ссылку лично студенту. Она действует 15 минут.', location.origin + '/#reset=' + token);
   } catch (error) { toast(error.message); }
   finally { button.disabled = false; }
 });
 $('#newStudent').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));for(const k of ['groupId','contractTotal','contractPaid'])d[k]=Number(d[k]);try{const r=await api('/admin/students',{method:'POST',body:JSON.stringify(d)});alert(`Логин: ${r.login}\nВременный пароль: ${r.temporaryPassword}`);peoplePage()}catch(err){toast(err.message)}};$('#newTeacher').onsubmit=async e=>{e.preventDefault();try{const r=await api('/admin/teachers',{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(e.target)))});alert(`Логин: ${r.login}\nВременный пароль: ${r.temporaryPassword}`);peoplePage()}catch(err){toast(err.message)}};$('#newGroup').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));for(const k of ['admissionYear','groupNumber','requiredCredits'])d[k]=Number(d[k]);try{await api('/admin/groups',{method:'POST',body:JSON.stringify(d)});toast('Группа создана');peoplePage()}catch(err){toast(err.message)}};document.querySelectorAll('[data-toggle-student]').forEach(b=>b.onclick=async()=>{try{await api(`/admin/students/${b.dataset.toggleStudent}/enabled`,{method:'PATCH',body:JSON.stringify({enabled:b.dataset.enabled!=='true'})});peoplePage()}catch(e){toast(e.message)}})}
async function scheduleAdmin(){const groups=await api('/admin/groups'),courses=await api('/courses'),events=await api(`/schedule/week?from=${campusDate()}`);view.innerHTML=`${panel('Создать регулярное занятие',`<form id="newSlot" class="toolbar"><select class="input" name="courseId">${courses.map(c=>`<option value="${c.id}">${escapeHtml(c.title)}</option>`).join('')}</select><select class="input" name="groupName" required><option value="">Выберите группу</option>${groups.map(g=>`<option>${escapeHtml(g.groupName)}</option>`).join('')}</select><select class="input" name="dayOfWeek">${['Пн','Вт','Ср','Чт','Пт','Сб','Вс'].map((x,i)=>`<option value="${i+1}">${x}</option>`).join('')}</select><input class="input" name="startsAt" type="time" required><input class="input" name="endsAt" type="time" required><input class="input" name="room" placeholder="Аудитория" required><button class="primary">Добавить занятие</button></form>`)}${panel('Занятия этой недели',events.map(x=>`<article class="schedule-row"><div class="time">${escapeHtml(x.date)}<br>${String(x.startsAt).slice(0,5)}</div><div class="bar ${x.status==='CANCELLED'?'yellow':''}"></div><div class="lesson"><b>${escapeHtml(x.course)} · ${escapeHtml(x.groupName||'общий курс')}</b><small>${escapeHtml(x.teacher)} · ${escapeHtml(x.room||'')} · ${escapeHtml(x.status)}</small></div><button class="btn" data-override="${x.scheduleId}" data-date="${x.date}" data-start="${x.startsAt}" data-end="${x.endsAt}" data-room="${escapeHtml(x.room||'')}">Перенести / отменить</button></article>`).join('')||'<div class="empty">Нет занятий на этой неделе</div>')}`;$('#newSlot').onsubmit=async e=>{e.preventDefault();const d=Object.fromEntries(new FormData(e.target));d.courseId=+d.courseId;d.dayOfWeek=+d.dayOfWeek;try{await api('/schedule',{method:'POST',body:JSON.stringify(d)});toast('Занятие создано');scheduleAdmin()}catch(err){toast(err.message)}};document.querySelectorAll('[data-override]').forEach(b=>b.onclick=async()=>{const cancel=confirm('Нажмите OK, чтобы перенести занятие. Нажмите Отмена, чтобы отменить его.');const req={classDate:b.dataset.date,status:cancel?'MOVED':'CANCELLED',startsAt:cancel?prompt('Новое время начала (ЧЧ:ММ)',String(b.dataset.start).slice(0,5)):null,endsAt:cancel?prompt('Новое время окончания (ЧЧ:ММ)',String(b.dataset.end).slice(0,5)):null,room:cancel?prompt('Аудитория',b.dataset.room):null,reason:prompt('Причина изменения','Изменение расписания')||''};if(cancel&&(!req.startsAt||!req.endsAt||!req.room))return;try{await api(`/schedule/${b.dataset.override}/overrides`,{method:'POST',body:JSON.stringify(req)});toast('Расписание обновлено');scheduleAdmin()}catch(e){toast(e.message)}})}
async function financeAdmin(){const d=await api('/admin/finance'),t=d.totals;view.innerHTML=`<div class="grid">${stat('Начислено',money(t.contractTotal),'контракты студентов','◇')}${stat('Оплачено',money(t.paidTotal),`${t.paidPercent}% от суммы`,'✓')}${stat('Задолженность',money(t.debtTotal),'остаток по контрактам','!')}${stat('Должников',d.debtors.length,'студентов','♙')}</div>${panel('Должники',`<table class="table"><thead><tr><th>СТУДЕНТ</th><th>ГРУППА</th><th>КОНТРАКТ</th><th>ОПЛАЧЕНО</th><th>ДОЛГ</th></tr></thead><tbody>${d.debtors.map(s=>`<tr><td>${escapeHtml(s.fullName)}</td><td>${escapeHtml(s.groupName)}</td><td>${money(s.contractTotal)}</td><td>${money(s.contractPaid)}</td><td>${money(s.debt)}</td></tr>`).join('')}</tbody></table>`)}${panel('Объявление',`<form id="announcement"><input class="input" name="title" placeholder="Заголовок" required><select class="input" name="audience"><option>ALL</option><option>STUDENTS</option><option>TEACHERS</option></select><textarea class="input" name="message" placeholder="Сообщение" required></textarea><button class="primary">Опубликовать</button></form>`)}`;$('#announcement').onsubmit=async e=>{e.preventDefault();try{await api('/admin/announcements',{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(e.target)))});toast('Объявление отправлено')}catch(err){toast(err.message)}}}
async function auditPage(){const rows=await api('/notifications/audit');view.innerHTML=panel('Последние действия',rows.length?`<table class="table"><thead><tr><th>ВРЕМЯ</th><th>ПОЛЬЗОВАТЕЛЬ</th><th>ДЕЙСТВИЕ</th><th>ОБЪЕКТ</th></tr></thead><tbody>${rows.map(x=>`<tr><td>${escapeHtml(x.createdAt||'')}</td><td>${escapeHtml(x.actor||'')}</td><td>${escapeHtml(x.action)}</td><td>${escapeHtml(x.objectType||'')} ${escapeHtml(x.objectId||'')}</td></tr>`).join('')}</tbody></table>`:'<div class="empty">Записей пока нет</div>')}

async function boot(){
  try { const user=await api('/auth/me'); showApp(user); }
  catch { showLogin(); }
}
$('#login-form').onsubmit=async e=>{
  e.preventDefault();$('#login-error').textContent='';
  const form=Object.fromEntries(new FormData(e.target));
  try { const user=await api('/auth/login',{method:'POST',body:JSON.stringify(form)});e.target.reset();showApp(user); }
  catch(error){$('#login-error').textContent=error instanceof TypeError ? 'Не удалось войти. Проверь, запущен ли сервер.' : error.message;}
};
$('#accountExit').onclick=()=>$('#logoutBtn').click();
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&$('#accountMenu').open){$('#accountMenu').open=false;$('#topAvatar').focus()}});
$('#logoutBtn').onclick=async()=>{try{await api('/auth/logout',{method:'POST'});}catch(error){toast(error.message);return;} location.replace('/');};
$('#nav').onclick=e=>{const button=e.target.closest('[data-page]');if(button)navigate(button.dataset.page);};
document.addEventListener('click',e=>{const button=e.target.closest('.top-actions [data-page]');if(button)navigate(button.dataset.page)});
setInterval(refreshUnread,30000);

const chat=$('#support-panel'),messages=$('#chat-messages');
function openChat(){chat.classList.add('open');$('#chat-input').focus();}
$('#support-fab').onclick=openChat;$('#support-open').onclick=openChat;$('#support-close').onclick=()=>chat.classList.remove('open');
function addMessage(text,kind){const node=document.createElement('div');node.className=`chat-bubble ${kind}`;node.textContent=text;messages.appendChild(node);messages.scrollTop=messages.scrollHeight;}
async function askAssistant(text){addMessage(text,'user');try{const result=await api('/support/chat',{method:'POST',body:JSON.stringify({message:text})});addMessage(result.reply,'assistant');}catch{addMessage('Не получилось связаться с помощником. Попробуй ещё раз.','assistant');}}
$('#chat-form').onsubmit=e=>{e.preventDefault();const input=$('#chat-input'),text=input.value.trim();if(!text)return;input.value='';askAssistant(text);};
document.querySelectorAll('[data-question]').forEach(b=>b.onclick=()=>askAssistant(b.dataset.question));
function startRecovery(token) {
  history.replaceState(null, '', location.pathname);
  showLogin();
  $('#login-form').hidden = true;
  $('.login-card h1').textContent = 'Восстановление доступа';
  $('.login-intro').textContent = 'Введите минимум 12 символов. Пароль должен помещаться в 72 байта UTF-8.';
  const form = $('#recovery-form');
  form.hidden = false;
  form.onsubmit = async event => {
    event.preventDefault();
    const password = $('#new-password').value;
    const error = $('#recovery-error');
    if (password !== $('#confirm-password').value) {
      error.textContent = 'Пароли не совпадают';
      return;
    }
    const submit = form.querySelector('button');
    submit.disabled = true;
    try {
      await api('/auth/recovery', {method:'POST', body:JSON.stringify({token,password})});
      form.reset();
      alert('Пароль изменён. Войдите с новым паролем.');
      location.replace('/');
    } catch (e) { error.textContent = e.message; }
    finally { submit.disabled = false; }
  };
}
installControls();
if (location.hash.startsWith('#reset=')) startRecovery(location.hash.slice(7));
else boot();
