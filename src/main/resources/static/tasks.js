async function assignments() {
  const user = currentUser;
  const student = user.role === 'STUDENT';
  const teacher = user.role === 'TEACHER';
  const esc = escapeHtml;
  const root = document.createElement('section');
  root.innerHTML = I18n.fragment('<p role="status">Загрузка заданий…</p>');
  view.replaceChildren(root);
  const active = () => root.isConnected && user === currentUser;
  const [tasks, {files}] = await Promise.all([api('/assignments'), api('/assignments/capabilities')]);
  const accept = '.pdf,.txt,.png,.jpg,.jpeg,.docx';
  const date = value => new Date(value).toLocaleString(I18n.locale(), {dateStyle:'medium',timeStyle:'short'});
  let create = '';
  if (teacher && files) {
    const [sections, {courses}] = await Promise.all([api('/offerings'),api('/dashboard/teacher')]);
    create = panel(I18n.fragment('Новое задание'), sections.length || courses.length ? I18n.tpl`
      <form id="assignmentCreate">
        <div class="toolbar">
          <label>Получатели
            <select name="target" required>
              <option value="">Выберите поток или курс</option>
              <optgroup label="Потоки">${sections.map(o=>`<option value="offeringId:${Number(o.id)}">${esc(o.course)} · ${esc(o.groupName)} · ${esc(o.semester)} · №${Number(o.id)}</option>`).join('')}</optgroup>
              <optgroup label="Курсы без потока">${courses.map(c=>`<option value="courseId:${Number(c.id)}">${esc(c.title)}</option>`).join('')}</optgroup>
            </select>
          </label>
          <label>Название <input class="input" name="title" maxlength="180" required></label>
          <label>Срок сдачи по местному времени <input type="datetime-local" name="dueAt" required></label>
          <label>Максимальный балл <input name="maxScore" type="number" value="100" min="0.01" max="100" step="0.01" required></label>
        </div>
        <div class="toolbar">
          <label>Описание <textarea name="description" maxlength="10000"></textarea></label>
          <label>Материал <input type="file" name="material" accept="${accept}"></label>
          <label><input type="checkbox" name="allowResubmission" checked> Разрешить повторную сдачу</label>
        </div>
        <div class="toolbar">
          <button class="btn" name="published" value="false">Сохранить черновик</button>
          <button class="primary" name="published" value="true">Опубликовать</button>
        </div>
      </form>` : I18n.fragment('<p>Нет назначенных курсов и потоков.</p>'));
  }
  if (!active()) return;

  function status(a) {
    if (!student) return a.published ? I18n.fragment('Сдано работ · ') + Number(a.submissionCount) : I18n.fragment('Черновик');
    if (a.status === 'LATE') return a.submissionId ? I18n.fragment('Сдано с опозданием') : I18n.fragment('Срок истёк');
    return {NEW:I18n.fragment('Новое'),SUBMITTED:I18n.fragment('Сдано'),GRADED:I18n.fragment('Проверено')}[a.status] || I18n.fragment('Без статуса');
  }

  function actions(a) {
    const id = Number(a.id);
    if (teacher && a.published) return I18n.tpl`<button class="btn" data-submissions="${id}" aria-controls="subs-${id}">Работы студентов</button><div id="subs-${id}" aria-live="polite"></div>`;
    if (!files) return '';
    if (teacher) return Date.parse(a.dueAt) > Date.now()
      ? I18n.tpl`<button class="primary" data-publish="${id}">Опубликовать</button>`
      : I18n.fragment('<p>Срок публикации истёк.</p>');
    if (!student) return '';
    const download = a.submissionId ? I18n.tpl`<a download href="/api/assignments/submissions/${Number(a.submissionId)}/file">Скачать свою работу</a>` : '';
    if (a.status === 'GRADED' || (a.submissionId && !a.allowResubmission)) return download;
    return I18n.tpl`${download}${a.submissionId ? I18n.fragment('<p>Повторная сдача заменит предыдущий файл.</p>') : ''}
      <form data-submit="${id}" class="toolbar">
        <label>Файл работы <input type="file" name="file" required accept="${accept}"></label>
        <label>Комментарий <input name="comment" maxlength="1000"></label>
        <button class="primary">${a.submissionId ? I18n.fragment('Заменить работу') : I18n.fragment('Отправить работу')}</button>
      </form>`;
  }

  root.innerHTML = create + panel(I18n.fragment('Задания'),
    (!files ? I18n.fragment('<p>Файлы, создание и публикация временно недоступны.</p>') : '') +
    (tasks.map(a=>I18n.tpl`<article class="panel assignment">
      <div class="panel-head"><b>${esc(a.title)}</b><span class="badge">${esc(status(a))}</span></div>
      <div class="subtle">${esc(a.course)} · ${a.offeringId ? I18n.fragment('Поток №') + Number(a.offeringId) : I18n.fragment('Курс без потока')} · ${esc(a.teacher)}</div>
      <p>Сдать до ${date(a.dueAt)} · Максимум ${Number(a.maxScore)} · Повторная сдача ${a.allowResubmission ? I18n.fragment('разрешена') : I18n.fragment('запрещена')}</p>
      <p>${esc(a.description || '')}</p>
      ${a.score != null ? `<span class="score">${Number(a.score)} / ${Number(a.maxScore)}</span><p>${esc(a.teacherComment || '')}</p>` : ''}
      ${files && (teacher || student) && a.materialName ? I18n.tpl`<p><a download href="/api/assignments/${Number(a.id)}/material">Материал · ${esc(a.materialName)}</a></p>` : ''}
      ${actions(a)}
    </article>`).join('') || I18n.fragment('<div class="empty">Заданий пока нет</div>')));

  async function perform(el, action) {
    const buttons = el.matches('button') ? [el] : [...el.querySelectorAll('button')];
    if (buttons.some(b=>b.disabled)) return;
    buttons.forEach(b=>b.disabled=true);
    try { await action(); }
    catch (err) {
      if (active()) toast(err.message);
    } finally { buttons.forEach(b=>b.disabled=false); }
  }

  async function save(path, options, message) {
    await api('/assignments' + path, options);
    if (!active()) return;
    toast(message);
    await render('assignments');
  }

  root.onsubmit = event => {
    event.preventDefault();
    const form = event.target;
    const data = new FormData(form);
    const published = event.submitter?.value === 'true';
    perform(form, async () => {
      if (form.id === 'assignmentCreate') {
        const [field, id] = data.get('target').split(':');
        data.delete('target');
        data.set(field,id);
        data.set('published',String(published));
        data.set('allowResubmission',String(data.has('allowResubmission')));
        const due = new Date(data.get('dueAt'));
        if (!(due > new Date())) throw new Error(I18n.fragment('Выберите будущую дату сдачи.'));
        data.set('dueAt',due.toISOString());
        if (!data.get('material').size) data.delete('material');
        return save('',{method:'POST',body:data},published ? I18n.fragment('Задание опубликовано') : I18n.fragment('Черновик сохранён'));
      }
      if (form.dataset.submit) return save('/'+form.dataset.submit+'/submit',{method:'POST',body:data},I18n.fragment('Работа отправлена'));
      if (form.dataset.grade) {
        const body = JSON.stringify({score:Number(data.get('score')),comment:data.get('comment')});
        await api('/assignments/submissions/'+form.dataset.grade+'/grade',{method:'PUT',body});
        if (active()) {
          toast(I18n.fragment('Оценка сохранена'));
          form.querySelector('button').textContent = I18n.fragment('Обновить оценку');
        }
      }
    });
  };

  root.onclick = event => {
    const button = event.target.closest('[data-publish],[data-submissions]');
    if (!button) return;
    perform(button, async () => {
      const {publish, submissions} = button.dataset;
      if (publish) return save('/'+publish+'/publish',{method:'PUT'},I18n.fragment('Задание опубликовано'));
      const rows = await api('/assignments/'+submissions+'/submissions');
      if (!active()) return;
      const max = Number(tasks.find(a=>String(a.id)===submissions).maxScore);
      const box = root.querySelector('#subs-'+submissions);
      box.innerHTML = rows.map(s=>I18n.tpl`
        <section class="assignment">
          <b>${esc(s.student)} · ${esc(s.groupName)}</b>
          <p>${date(s.submittedAt)} · ${esc(s.studentComment || '')}</p>
          ${files ? I18n.tpl`<a download href="/api/assignments/submissions/${Number(s.id)}/file">Скачать · ${esc(s.fileName)}</a>` : ''}
          <form class="toolbar" data-grade="${Number(s.id)}">
            <label>Баллы из ${max} <input name="score" type="number" min="0" max="${max}" step="0.01" required value="${s.score == null ? '' : Number(s.score)}" id="sc-${Number(s.id)}"></label>
            <label>Комментарий <input name="comment" maxlength="1000" value="${esc(s.teacherComment || '')}" id="cm-${Number(s.id)}"></label>
            <button class="btn" data-grade-sub="${Number(s.id)}">${s.score == null ? I18n.fragment('Оценить') : I18n.fragment('Обновить оценку')}</button>
          </form>
        </section>`).join('') || I18n.fragment('<p>Работ ещё нет.</p>');
    });
  };
}
