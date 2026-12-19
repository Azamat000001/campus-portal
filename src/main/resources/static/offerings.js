async function offeringsPage() {
  const user = currentUser;
  const admin = user.role === 'ADMIN';
  const page = document.createElement('div');
  page.className = 'offerings';
  page.innerHTML = '<div role="status">Загрузка проведений…</div>';
  view.replaceChildren(page);
  const active = () => page.isConnected && currentUser === user;
  const esc = escapeHtml;
  const select = (name, title, rows, label, id = '') =>
    `<label>${title}<select ${id ? 'id="' + id + '"' : ''} name="${name}" required>
      ${rows.map(row => `<option value="${Number(row.id)}">${esc(label(row))}</option>`).join('')}
    </select></label>`;
  const number = (name, title, value) =>
    `<label>${title}<input type="number" name="${name}" min="1" value="${value}" required></label>`;
  const submit = title => `<button class="primary" type="submit">${title}</button><span role="alert"></span>`;
  const [courses, terms, teachers, groups, students] = admin
    ? await Promise.all(['/courses','/admin/terms','/teachers','/admin/groups','/students'].map(path => api(path))) : [];
  if (!active()) return;

  function bind(form, path, message, done, method = 'POST') {
    if (!form) return;
    form.onsubmit = async event => {
      event.preventDefault();
      const button = form.querySelector('button');
      const error = form.querySelector('[role=alert]');
      if (button.disabled) return;
      button.disabled = true;
      error.textContent = '';
      const data = {};
      for (const [name, value] of new FormData(form)) {
        data[name] = name === 'assessment' ? value.trim() : Number(value);
      }
      try {
        const result = await api(path, {method, body: JSON.stringify(data)});
        if (!active() || !form.isConnected) return;
        toast(message);
        await done(result,data);
      } catch (err) {
        if (active()) error.textContent = err.message;
      } finally {
        button.disabled = false;
      }
    };
  }

  page.replaceChildren();
  if (admin) {
    const available = groups.filter(g => g.active !== false);
    const ready = courses.length && terms.semesters.length && teachers.length && available.length;
    page.innerHTML = panel('Новое проведение', ready ? `<form id="newOffering">
      ${select('courseId','Курс',courses,c=>c.title)}
      ${select('semesterId','Семестр',terms.semesters,s=>s.name + ' · ' + s.startsOn)}
      ${select('teacherId','Преподаватель',teachers,t=>t.name || t.fullName)}
      ${select('groupId','Группа',available,g=>g.groupName)}
      ${number('sectionNumber','Номер секции',1)}
      ${number('credits','Кредиты',3)}
      ${number('capacity','Количество мест',30)}
      ${submit('Создать проведение')}</form>` :
      '<p>Для создания нужны курс, семестр, преподаватель и активная группа.</p>');
    bind(page.querySelector('#newOffering'), '/offerings', 'Проведение создано', result=>load(result.id));
  }
  const list = document.createElement('section');
  list.className = 'panel';
  page.append(list);

  async function load(selected) {
    list.innerHTML = '<div role="status">Загрузка курсов…</div>';
    try {
      const rows = await api('/offerings');
      if (!active()) return;
      if (!rows.length) {
        list.textContent = 'Пока нет доступных проведений курсов.';
        return;
      }
      list.innerHTML = select('offeringId','Проведение курса',rows,
        o=>`${o.course} · ${o.semester} · ${o.groupName} · №${o.id}`, 'offeringSelect') +
        '<div id="offeringRoster" aria-live="polite"></div>';
      const picker = list.querySelector('select');
      if (selected) picker.value = String(selected);
      if (!picker.value) picker.selectedIndex = 0;
      picker.onchange = () => roster(rows[picker.selectedIndex]);
      await picker.onchange();
    } catch (err) {
      list.setAttribute('role','alert');
      list.textContent = err.message;
    }
  }

  async function roster(course, previous) {
    const box = document.createElement('div');
    list.querySelector('#offeringRoster').replaceChildren(box);
    box.textContent = 'Загрузка журнала…';
    const path = '/offerings/' + Number(course.id);
    try {
      const rows = await api(path + '/roster');
      if (!active() || !box.isConnected) return;
      const eligible = admin ? students.filter(s=>s.groupName === course.groupName &&
        !rows.some(row=>row.studentId === s.id)) : [];
      let actions = '';
      if (admin) {
        if (course.enrolled >= course.capacity) actions = '<p>Свободных мест нет.</p>';
        else if (!eligible.length) actions = '<p>Нет доступных для записи студентов группы.</p>';
        else actions = `<form id="offeringEnrollment">
          ${select('studentId','Студент группы',eligible,s=>s.fullName + ' · №' + s.id)}
          ${submit('Записать студента')}</form>`;
      }
      if (user.role === 'TEACHER' && rows.length) {
        actions = `<form id="offeringGrade">
          ${select('enrollmentId','Студент',rows.map(r=>({...r,id:r.enrollmentId})),r=>r.fullName + ' · №' + r.studentId)}
          <label>Название работы<input name="assessment" list="gradeTitles" maxlength="120" required></label><datalist id="gradeTitles"></datalist>
          <label>Баллы от 0 до 100<input name="score" type="number" min="0" max="100" step="0.01" required></label>
          ${submit('Сохранить оценку')}</form><p class="subtle">Чтобы изменить оценку, укажите то же название работы.</p>`;
      }
      box.innerHTML = `<p>${esc(course.teacher)} · Кредиты ${esc(course.credits)} · Занято мест ${esc(course.enrolled)} из ${esc(course.capacity)}</p>
        ${actions}<h3>${user.role === 'STUDENT' ? 'Мои оценки' : 'Журнал'}</h3>
        ${rows.map(r=>`<article><strong>${esc(r.fullName)}</strong>
          ${r.grades.map(g=>`<div class="progress-label"><span>${esc(g.assessment)}</span><span class="score">${esc(g.score)} / 100</span></div>`).join('') ||
          '<p class="subtle">Оценок пока нет.</p>'}</article>`).join('') || '<p>Студенты пока не записаны.</p>'}`;
      bind(box.querySelector('#offeringEnrollment'),path+'/enrollments','Студент записан',()=>load(course.id));
      const grade=box.querySelector('#offeringGrade');
      if (grade) {
        const picker=grade.elements.enrollmentId;
        const titles=box.querySelector('#gradeTitles');
        picker.onchange=()=>{
          const row=rows.find(r=>String(r.enrollmentId)===picker.value);
          titles.replaceChildren(...row.grades.map(g=>new Option(g.assessment,g.assessment)));
          grade.elements.assessment.value='';
          grade.elements.score.value='';
        };
        if (previous && rows.some(r=>r.enrollmentId===previous.enrollmentId)) {
          picker.value=String(previous.enrollmentId);
          grade.elements.assessment.focus();
        }
        picker.onchange();
        bind(grade,path+'/grades','Оценка сохранена',(_,data)=>roster(course,data),'PUT');
      }
    } catch (err) {
      box.textContent = err.message;
    }
  }
  await load();
}
