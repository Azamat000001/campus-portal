async function structurePage() {
  const root = document.createElement('div');
  root.className = 'offerings';
  root.textContent = I18n.fragment('Загрузка структуры…');
  view.replaceChildren(root);
  const path = '/admin/structure';
  const active = () => root.isConnected && currentUser?.role === 'ADMIN';
  const select = (key,label,rows) => '<label>' + label + '<select required name="' + key + I18n.fragment('"><option value="">Выберите…</option>') +
    rows.map(r => '<option value="' + Number(r.id) + '">' + escapeHtml(r.label || r.name) + '</option>').join('') + '</select></label>';
  function editor(route,r,faculties,departments) {
    const parent = route==='departments' ? select('parentId',I18n.fragment('Факультет'),faculties) :
      route==='programs' ? select('parentId',I18n.fragment('Кафедра'),departments) : '';
    const id = Number(r.facultyId || r.departmentId);
    return '<details><summary>'+escapeHtml(r.label || r.name)+'</summary><form data-route="'+route+'" data-edit="'+Number(r.id)+'">'+
      parent.replace('value="'+id+'"','value="'+id+'" selected') +
      I18n.fragment('<label>Название<input required name="name" maxlength="')+(route==='programs'?120:160)+'" value="'+escapeHtml(r.name)+'"></label>'+
      I18n.fragment('<button class="btn">Сохранить изменения</button><span role="alert"></span></form></details>');
  }
  async function render() {
    const {faculties,departments,programs,groups} = await api(path);
    if (!active()) return;
    const find = (rows,id) => rows.find(r => r.id === id);
    departments.forEach(d => d.label = find(faculties,d.facultyId).name + ' / ' + d.name);
    programs.forEach(p => p.label = find(departments,p.departmentId).label + ' / ' + p.name);
    const section = (title,route,rows,parent='',ready=true) => panel(title,
      (ready ? '<form class="toolbar" data-route="' + route + '">' + parent +
      I18n.fragment('<label>Название<input required maxlength="') + (route === 'programs' ? 120 : 160) + I18n.fragment('" name="name"></label><button class="primary">Создать</button><span role="alert"></span></form>') :
      I18n.fragment('<p>Сначала создайте вышестоящее подразделение.</p>')) +
      rows.map(r => editor(route,r,faculties,departments)).join(''));
    root.innerHTML = section(I18n.fragment('Факультеты'),'faculties',faculties) +
      section(I18n.fragment('Кафедры'),'departments',departments,select('facultyId',I18n.fragment('Факультет'),faculties),faculties.length) +
      section(I18n.fragment('Образовательные программы'),'programs',programs,select('departmentId',I18n.fragment('Кафедра'),departments),departments.length) +
      panel(I18n.fragment('Программы групп'), (groups.length && programs.length ?
        '<form class="toolbar" data-route="groups">' + select('groupId',I18n.fragment('Группа'),groups) +
        select('programId',I18n.fragment('Программа'),programs) + I18n.fragment('<button class="primary">Связать</button><span role="alert"></span></form>') :
        I18n.fragment('<p>Для связи нужны группа и программа.</p>')) +
        groups.map(g => '<p>' + escapeHtml(g.name) + ' — ' + escapeHtml(find(programs,g.programId)?.label || I18n.fragment('Не назначена')) + '</p>').join(''));
  }
  root.onsubmit = async event => {
    event.preventDefault();
    const form = event.target;
    const button = form.querySelector('button');
    const data = Object.fromEntries(new FormData(form));
    const link = form.dataset.route === 'groups';
    for (const key in data) if (key.endsWith('Id')) data[key] = Number(data[key]);
    const url = form.dataset.edit ? '/admin/catalog/' + form.dataset.route + '/' + form.dataset.edit : path + '/' + form.dataset.route + (link ? '/' + data.groupId : '');
    delete data.groupId;
    button.disabled = true;
    try {
      await api(url,{method:link || form.dataset.edit?'PUT':'POST',body:JSON.stringify(data)});
      if (active()) { toast(I18n.fragment('Сохранено')); await render(); }
    } catch (error) { form.querySelector('[role=alert]').textContent = error.message; }
    finally { button.disabled = false; }
  };
  try { await render(); } catch (error) { root.textContent = error.message; }
}

function wireOverrides(events,start) {
  view.querySelectorAll('[data-override]').forEach((button,i) => button.onclick = async () => {
    const event = events[i];
    button.disabled = true;
    try {
      const teachers = await api('/teachers');
      if (!button.isConnected) return;
      view.querySelector('#editOccurrence')?.remove();
      const form = document.createElement('form');
      form.className = 'toolbar panel';
      form.id = 'editOccurrence';
      form.innerHTML = I18n.tpl`
        <label>Действие <select name="status">
          <option value="MOVED">Перенос или замена</option>
          <option value="CANCELLED">Отменить занятие</option>
        </select></label>
        <label>Дата <input required type="date" name="targetDate" value="${escapeHtml(event.date)}"></label>
        <label>Начало <input required type="time" name="startsAt" value="${escapeHtml(event.startsAt.slice(0,5))}"></label>
        <label>Окончание <input required type="time" name="endsAt" value="${escapeHtml(event.endsAt.slice(0,5))}"></label>
        <label>Аудитория <input required name="room" value="${escapeHtml(event.room || '')}"></label>
        <label>Замена <select name="substituteTeacherId">
          <option value="">Основной преподаватель</option>
          ${teachers.map(t=>`<option value="${Number(t.id)}" ${t.id===event.substituteTeacherId?'selected':''}>${escapeHtml(t.name || t.fullName)}</option>`).join('')}
        </select></label>
        <label>Причина <input required name="reason" maxlength="200"></label>
        <button class="primary">Сохранить</button>
        <button class="btn" type="button">Закрыть</button><span role="alert"></span>`;
      button.closest('article').after(form);
      form.elements.status.focus();
      form.querySelector('.btn').onclick=()=>{form.remove();button.focus()};
      form.elements.status.onchange=()=>{
        for(const key of ['targetDate','startsAt','endsAt','room','substituteTeacherId'])
          form.elements[key].disabled=form.elements.status.value==='CANCELLED';
      };
      form.onsubmit=async e=>{
        e.preventDefault();
        const data=Object.fromEntries(new FormData(form));
        data.classDate=event.originalDate || event.date;
        if(data.substituteTeacherId)data.substituteTeacherId=Number(data.substituteTeacherId);
        else delete data.substituteTeacherId;
        if(data.status==='CANCELLED'&&!confirm(I18n.fragment('Подтвердить отмену занятия?')))return;
        const save=form.querySelector('.primary');
        save.disabled=true;
        try {
          await api('/schedule/'+Number(event.scheduleId)+'/overrides',{method:'POST',body:JSON.stringify(data)});
          if(form.isConnected){toast(I18n.fragment('Расписание обновлено'));await scheduleAdmin(data.targetDate || start)}
        } catch(error){form.querySelector('[role=alert]').textContent=error.message}
        finally{save.disabled=false}
      };
    } catch(error){toast(error.message)}
    finally{button.disabled=false}
  });
}

async function catalogPage() {
  const root=document.createElement('div');
  root.className='offerings';
  root.textContent=I18n.fragment('Загрузка каталога…');
  view.replaceChildren(root);
  const [courses,teachers]=await Promise.all([api('/admin/catalog'),api('/teachers')]);
  if(!root.isConnected)return;
  const esc=escapeHtml;
  const editor=c=>I18n.tpl`<form data-course="${Number(c.id||0)}">
    <label>Название<input name="title" maxlength="160" required value="${esc(c.title||'')}"></label>
    <label>Преподаватель<select required name="teacherId"><option value="">Выберите…</option>
      ${teachers.map(t=>`<option value="${Number(t.id)}" ${t.id===c.teacherId?'selected':''}>${esc(t.name||t.fullName)}</option>`).join('')}</select></label>
    <label>Кредиты<input type="number" required min="1" max="60" name="credits" value="${Number(c.credits||3)}"></label>
    <label>Места<input type="number" required min="1" max="500" name="capacity" value="${Number(c.capacity||30)}"></label>
    <label>Описание<textarea name="description" maxlength="2000">${esc(c.description||'')}</textarea></label>
    <button class="primary">${c.id?I18n.fragment('Сохранить'):I18n.fragment('Добавить курс')}</button>
    ${c.id?`<button class="btn" type="button" data-state="${!c.active}">${c.active?I18n.fragment('В архив'):I18n.fragment('Восстановить')}</button>`:''}
    <span role="alert"></span></form>`;
  root.innerHTML=panel(I18n.fragment('Добавить курс'),editor({}))+panel(I18n.fragment('Каталог курсов'),
    courses.map(c=>`<details><summary>${esc(c.title)} · ${c.active?I18n.fragment('Активен'):I18n.fragment('Архив')}</summary>${editor(c)}</details>`).join('')||I18n.fragment('Курсов пока нет'));
  void historyReview(root);
  async function save(form,route,method,data){
    const buttons=form.querySelectorAll('button');
    buttons.forEach(b=>b.disabled=true);
    try {
      await api(route,{method,body:JSON.stringify(data)});
      if(root.isConnected){toast(I18n.fragment('Каталог обновлён'));await render('courses')}
    } catch(err){form.querySelector('[role=alert]').textContent=err.message}
    finally{buttons.forEach(b=>b.disabled=false)}
  }
  root.onsubmit=e=>{
    e.preventDefault();
    const id=Number(e.target.dataset.course);
    const data=Object.fromEntries(new FormData(e.target));
    for(const key of ['teacherId','credits','capacity'])data[key]=Number(data[key]);
    save(e.target,id?'/admin/courses/'+id:'/courses',id?'PUT':'POST',data);
  };
  root.querySelectorAll('[data-state]').forEach(b=>b.onclick=()=>{
    if(confirm(I18n.fragment('Изменить доступность курса в каталоге?')))
      save(b.form,'/admin/catalog/courses/'+b.form.dataset.course,'PATCH',{active:b.dataset.state==='true'});
  });
}

async function historyReview(root) {
  const esc=escapeHtml;
  const section=document.createElement('section');
  section.className='panel';
  root.prepend(section);
  try {
    const students=await api('/students');
    section.innerHTML=I18n.tpl`<details><summary>Сверка прежних оценок с потоками</summary>
      <label>Студент<select id="historyStudent"><option value="">Выберите студента</option>
      ${students.map(s=>`<option value="${Number(s.id)}">${esc(s.fullName)} · ${esc(s.groupName)} · №${Number(s.id)}</option>`).join('')}</select></label>
      <div aria-live="polite"></div></details>`;
    const picker=section.querySelector('select');
    const list=section.querySelector('div');
    let revision=0;
    picker.onchange=async()=>{
      const request=++revision;
      const studentId=Number(picker.value);
      list.replaceChildren();
      if(!studentId)return;
      list.textContent=I18n.fragment('Загрузка оценок…');
      try {
        const {grades,targets}=await api('/admin/history/students/'+studentId);
        if(request!==revision || !root.isConnected)return;
        list.innerHTML=grades.map(g=>{
          const matches=targets.filter(t=>t.courseId===g.courseId);
          const options=matches.map(t=>I18n.tpl`<option value="${Number(t.enrollmentId)}">${esc(t.semester)} · ${esc(t.groupName)} · секция ${Number(t.sectionNumber)} · №${Number(t.enrollmentId)}</option>`).join('');
          return `<article><b>${esc(g.course)} · ${esc(g.assessment)}</b><p>${esc(g.gradedAt)} · ${Number(g.score)} / 100</p>
            ${g.mappedEnrollmentId?I18n.fragment('Связано с записью №')+Number(g.mappedEnrollmentId):!matches.length?I18n.fragment('Нет зачислений на этот курс'):
            I18n.tpl`<form data-grade-id="${Number(g.id)}"><label>Зачисление<select required><option value="">Укажите поток вручную</option>${options}</select></label>
            <button class="btn">Подтвердить перенос</button><span role="alert"></span></form>`}</article>`;
        }).join('')||I18n.fragment('Нет прежних оценок.');
        list.onsubmit=async event=>{
          event.preventDefault();
          event.stopPropagation();
          const form=event.target;
          const grade=grades.find(g=>g.id===Number(form.dataset.gradeId));
          const target=form.querySelector('select');
          if(!confirm(I18n.fragment('Перенести оценку ')+grade.score+I18n.fragment(' за «')+grade.assessment+I18n.fragment('» для ')+picker.selectedOptions[0].text+I18n.fragment(' в ')+target.selectedOptions[0].text+'?'))return;
          const {id,courseId,assessment,score,gradedAt}=grade;
          const body=JSON.stringify({gradeId:id,enrollmentId:Number(target.value),studentId,courseId,assessment,score,gradedAt,confirmed:true});
          const button=form.querySelector('button');
          button.disabled=true;
          try {
            await api('/admin/history/confirm',{method:'POST',body});
            if(root.isConnected&&request===revision)await picker.onchange();
          } catch(error){form.querySelector('[role=alert]').textContent=error.message}
          finally{button.disabled=false}
        };
      } catch(error){if(request===revision)list.textContent=error.message}
    };
  } catch(error){section.textContent=error.message}
}
