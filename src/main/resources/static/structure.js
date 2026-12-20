async function structurePage() {
  const root = document.createElement('div');
  root.className = 'offerings';
  root.textContent = 'Загрузка структуры…';
  view.replaceChildren(root);
  const path = '/admin/structure';
  const active = () => root.isConnected && currentUser?.role === 'ADMIN';
  const select = (key,label,rows) => '<label>' + label + '<select required name="' + key + '"><option value="">Выберите…</option>' +
    rows.map(r => '<option value="' + Number(r.id) + '">' + escapeHtml(r.label || r.name) + '</option>').join('') + '</select></label>';
  async function render() {
    const {faculties,departments,programs,groups} = await api(path);
    if (!active()) return;
    const find = (rows,id) => rows.find(r => r.id === id);
    departments.forEach(d => d.label = find(faculties,d.facultyId).name + ' / ' + d.name);
    programs.forEach(p => p.label = find(departments,p.departmentId).label + ' / ' + p.name);
    const section = (title,route,rows,parent='',ready=true) => panel(title,
      (ready ? '<form class="toolbar" data-route="' + route + '">' + parent +
      '<label>Название<input required maxlength="' + (route === 'programs' ? 120 : 160) + '" name="name"></label><button class="primary">Создать</button><span role="alert"></span></form>' :
      '<p>Сначала создайте вышестоящее подразделение.</p>') +
      rows.map(r => '<p>' + escapeHtml(r.label || r.name) + '</p>').join(''));
    root.innerHTML = section('Факультеты','faculties',faculties) +
      section('Кафедры','departments',departments,select('facultyId','Факультет',faculties),faculties.length) +
      section('Образовательные программы','programs',programs,select('departmentId','Кафедра',departments),departments.length) +
      panel('Программы групп', (groups.length && programs.length ?
        '<form class="toolbar" data-route="groups">' + select('groupId','Группа',groups) +
        select('programId','Программа',programs) + '<button class="primary">Связать</button><span role="alert"></span></form>' :
        '<p>Для связи нужны группа и программа.</p>') +
        groups.map(g => '<p>' + escapeHtml(g.name) + ' — ' + escapeHtml(find(programs,g.programId)?.label || 'Не назначена') + '</p>').join(''));
  }
  root.onsubmit = async event => {
    event.preventDefault();
    const form = event.target;
    const button = form.querySelector('button');
    const data = Object.fromEntries(new FormData(form));
    const link = form.dataset.route === 'groups';
    for (const key in data) if (key.endsWith('Id')) data[key] = Number(data[key]);
    const url = path + '/' + form.dataset.route + (link ? '/' + data.groupId : '');
    delete data.groupId;
    button.disabled = true;
    try {
      await api(url,{method:link?'PUT':'POST',body:JSON.stringify(data)});
      if (active()) { toast('Сохранено'); await render(); }
    } catch (error) { form.querySelector('[role=alert]').textContent = error.message; }
    finally { button.disabled = false; }
  };
  try { await render(); } catch (error) { root.textContent = error.message; }
}
