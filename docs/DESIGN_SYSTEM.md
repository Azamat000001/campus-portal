# Campus Portal · Premium Modern Academic

## Палитра

Холодные синие и приглушённые бирюзовые оттенки задают общую палитру. Основная поверхность остаётся нейтральной. Градиент отделяет приветствие и ключевую метрику от рабочих карточек. В обычных таблицах и формах используем сплошной фон.

| Назначение | Светлая тема | Тёмная тема |
|---|---|---|
| Фон | #F4F6F9 | #172332 |
| Поверхность | #FFFFFF | #223245 |
| Вложенная поверхность | #E1E9F2 | #2B4056 |
| Основной текст | #24354A | #DCE5ED |
| Вторичный текст | #4B6077 | #B4C6D8 |
| Ссылки и действия | #365F89 | #A5C8EB |
| Границы элементов ввода | #657D95 | #7C92A7 |
| Акценты Steel, Ocean, Teal | #7894B2, #426B96, #70A4A8 | те же оттенки для декора |

Расчётный контраст вторичного текста на вложенной поверхности составляет 5,29:1 и 6,09:1 соответственно. Для границ элементов ввода он составляет 3,48:1 и 3,31:1. Светлые акцентные оттенки используются в декоративных деталях. Текст и интерактивные элементы используют отдельные токены.

## Типографика и композиция

- Segoe UI и системные запасные шрифты для интерфейса, Georgia для крупных редакционных заголовков About Us и входа. Manrope, Plus Jakarta Sans и Inter рассмотрены. Системные шрифты выбраны для кириллицы и мгновенной загрузки без внешних запросов и файлов шрифтов.
- Приветственный блок сообщает роль и дату. Bento-сетка выделяет первую метрику и даёт больше места рабочим панелям с плотным содержанием. Мобильная версия сохраняет порядок чтения и отдельную прокрутку широких таблиц.
- Индикаторы основаны на текущем прогрессе учебного плана, посещаемости, заполненности секции и доле оплаты. При отсутствии данных отображается пустое состояние. Проценты и подписи несут смысл вместе с цветом.
- Вход использует уже размещённую WebP-визуализацию кампуса. Подпись отмечает, что кампус вымышленный. About Us сохраняет редакционную композицию и ту же тему.
- В Campus AI читаемые пузырьки, отдельная область управления и скроллируемые блоки кода. Состояния отправки и очистки сохраняются.
- Переходы короткие и ограничены фоном, границей, тенью и появлением панелей. При prefers-reduced-motion эффект отключается. Контур фокуса сохраняется.

## Проверка

Maven verify и Edge на тестовой PostgreSQL. Матрица проверяет три роли и две темы на ширинах 320, 390, 768, 1024, 1440 и 1920 px. Парные снимки до и после сняты на 1440 и 390 px. Визуальная проверка не заменяет полный аудит WCAG.

Парные снимки можно повторить через scripts/capture-visual.cjs с аргументом before или after при запущенной тестовой сборке на порту 18765. Файлы сохраняются в target/visual-review.

## Interface languages

The globe selector offers ru-RU, en-US and ky-KG and shares the preference across portal pages using localStorage. The same design tokens and system fonts support both themes and Kyrgyz Cyrillic characters. Navigation and forms accommodate longer labels with wrapping and horizontal scrolling where needed.

Source-authored interface strings use the shared frontend dictionary and language manager. Spring MessageSource bundles localize server messages using Accept-Language. Dates, times, numbers and currency display follow the selected locale while retaining KGS and the original values. User-provided text and academic names without localized records remain unchanged. The About page shares the portal locale.

The dictionary check and Edge tests are available in scripts/check-i18n.cjs and scripts/i18n-test.cjs. Screenshots are in docs/screenshots/i18n-ru.png, i18n-en.png and i18n-ky.png.
