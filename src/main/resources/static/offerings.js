async function offeringsPage() {
  const user = currentUser;
  const admin = user.role === 'ADMIN';
  const page = document.createElement('div');
  page.className = 'offerings';
  page.innerHTML = I18n.fragment('<div role="status">Загрузка проведений…</div>');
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
        data[name] = ['assessment','category'].includes(name) ? value.trim() : Number(value);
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
    page.innerHTML = panel(I18n.fragment('Новое проведение'), ready ? `<form id="newOffering">
      ${select('courseId',I18n.fragment('Курс'),courses,c=>c.title)}
      ${select('semesterId',I18n.fragment('Семестр'),terms.semesters,s=>s.name + ' · ' + s.startsOn)}
      ${select('teacherId',I18n.fragment('Преподаватель'),teachers,t=>t.name || t.fullName)}
      ${select('groupId',I18n.fragment('Группа'),available,g=>g.groupName)}
      ${number('sectionNumber',I18n.fragment('Номер секции'),1)}
      ${number('credits',I18n.fragment('Кредиты'),3)}
      ${number('capacity',I18n.fragment('Количество мест'),30)}
      ${submit(I18n.fragment('Создать проведение'))}</form>` :
      I18n.fragment('<p>Для создания нужны курс, семестр, преподаватель и активная группа.</p>'));
    bind(page.querySelector('#newOffering'), '/offerings', I18n.fragment('Проведение создано'), result=>load(result.id));
  }
  if (user.role === 'STUDENT') {
    const report = await api('/offerings/gpa');
    if (!active()) return;
    page.innerHTML = panel(I18n.fragment('Предварительный GPA по секциям'),
      I18n.fragment('<p>Накопленный GPA · ') + esc(report.cumulativeGpa ?? I18n.fragment('Нет данных')) + I18n.fragment(' · Зачтено кредитов ') + esc(report.credits) + '</p>' +
      report.semesters.map(t=>'<p>'+esc(t.semester)+' · GPA '+esc(t.gpa)+I18n.fragment(' · Кредиты ')+esc(t.credits)+'</p>').join(''));
  }
  const list = document.createElement('section');
  list.className = 'panel';
  page.append(list);

  async function load(selected) {
    list.innerHTML = I18n.fragment('<div role="status">Загрузка курсов…</div>');
    try {
      const rows = await api('/offerings');
      if (!active()) return;
      if (!rows.length) {
        list.textContent = I18n.fragment('Пока нет доступных проведений курсов.');
        return;
      }
      list.innerHTML = select('offeringId',I18n.fragment('Проведение курса'),rows,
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
    box.textContent = I18n.fragment('Загрузка журнала…');
    const path = '/offerings/' + Number(course.id);
    try {
      const [rows, history] = await Promise.all([api(path + '/roster'), api(path + '/history')]);
      const info = (row, title) => history.find(h=>h.enrollmentId===row.enrollmentId && h.assessment===title);
      const labels = {ASSIGNMENT:I18n.fragment('Работа'), MIDTERM:I18n.fragment('Рубежный контроль'), EXAM:I18n.fragment('Экзамен'), FINAL:I18n.fragment('Итог')};
      if (!active() || !box.isConnected) return;
      const eligible = admin ? students.filter(s=>s.groupName === course.groupName &&
        !rows.some(row=>row.studentId === s.id)) : [];
      let actions = '';
      if (admin) {
        if (course.enrolled >= course.capacity) actions = I18n.fragment('<p>Свободных мест нет.</p>');
        else if (!eligible.length) actions = I18n.fragment('<p>Нет доступных для записи студентов группы.</p>');
        else actions = `<form id="offeringEnrollment">
          ${select('studentId',I18n.fragment('Студент группы'),eligible,s=>s.fullName + ' · №' + s.id)}
          ${submit(I18n.fragment('Записать студента'))}</form>`;
      }
      if (user.role === 'TEACHER' && rows.length) {
        actions = I18n.tpl`<form id="offeringGrade">
          ${select('enrollmentId',I18n.fragment('Студент'),rows.map(r=>({...r,id:r.enrollmentId})),r=>r.fullName + ' · №' + r.studentId)}
          <label>Название работы<input name="assessment" list="gradeTitles" maxlength="120" required></label><datalist id="gradeTitles"></datalist>
          <label>Категория<select name="category">${Object.entries(labels).map(([id,label])=>`<option value="${id}">${label}</option>`).join('')}</select></label>
          <label>Максимум<input name="maxScore" type="number" min="0.01" max="99999.99" step="0.01" value="100" required></label>
          <label>Вес<input name="weight" type="number" min="0.01" max="99999.99" step="0.01" value="1" required></label>
          <label>Баллы<input name="score" type="number" min="0" max="99999.99" step="0.01" required></label>
          ${submit(I18n.fragment('Сохранить оценку'))}</form><p class="subtle">Чтобы изменить оценку, укажите то же название работы.</p>`;
      }
      box.innerHTML = I18n.tpl`<p>${esc(course.teacher)} · Кредиты ${esc(course.credits)} · Занято мест ${esc(course.enrolled)} из ${esc(course.capacity)}</p>
        ${actions}<h3>${user.role === 'STUDENT' ? I18n.fragment('Мои оценки') : I18n.fragment('Журнал')}</h3>
        ${rows.map(r=>`<article><strong>${esc(r.fullName)}</strong>
          ${r.grades.map(g=>`<div class="progress-label"><span>${esc(g.assessment)}</span><span class="score">${esc(g.score)} / ${esc(info(r,g.assessment)?.maxScore ?? 100)} · ${esc(labels[info(r,g.assessment)?.category] ?? I18n.fragment("Работа"))} × ${esc(info(r,g.assessment)?.weight ?? 1)}</span></div>`).join('') ||
          I18n.fragment('<p class="subtle">Оценок пока нет.</p>')}</article>`).join('') || I18n.fragment('<p>Студенты пока не записаны.</p>')}`;
      const events = history.filter(h=>h.changedAt && h.previousScore!=null);
      if (events.length) {
        const names = new Map(rows.map(r=>[r.enrollmentId,r.fullName]));
        box.insertAdjacentHTML('beforeend',I18n.tpl`<details><summary>История оценок</summary>${events.map(h=>
          `<p>${esc(new Date(h.changedAt).toLocaleString(I18n.locale()))} · ${esc(names.get(h.enrollmentId))} · ${esc(h.assessment)} · ${esc(h.previousScore)} / ${esc(h.previousMax ?? 100)}</p>`).join('')}</details>`);
      }
      bind(box.querySelector('#offeringEnrollment'),path+'/enrollments',I18n.fragment('Студент записан'),()=>load(course.id));
      const grade=box.querySelector('#offeringGrade');
      if (grade) {
        const picker=grade.elements.enrollmentId;
        const titles=box.querySelector('#gradeTitles');
        picker.onchange=()=>{
          const row=rows.find(r=>String(r.enrollmentId)===picker.value);
          titles.replaceChildren(...row.grades.filter(g=>!info(row,g.assessment)?.assignmentId).map(g=>new Option(g.assessment,g.assessment)));
          grade.elements.assessment.value='';
          grade.elements.assessment.oninput=()=>{
            const meta=info(row,grade.elements.assessment.value.trim());
            grade.elements.maxScore.value=meta?.maxScore ?? 100;
            grade.elements.weight.value=meta?.weight ?? 1;
            grade.elements.category.value=meta?.category ?? 'ASSIGNMENT';
          };
          grade.elements.assessment.oninput();
          grade.elements.score.value='';
        };
        if (previous && rows.some(r=>r.enrollmentId===previous.enrollmentId)) {
          picker.value=String(previous.enrollmentId);
          grade.elements.assessment.focus();
        }
        picker.onchange();
        bind(grade,path+'/grades',I18n.fragment('Оценка сохранена'),(_,data)=>roster(course,data),'PUT');
      }
    } catch (err) {
      box.textContent = err.message;
    }
  }
  await load();
}
