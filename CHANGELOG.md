# Changelog / История изменений

## [0.12] - 2026-12-01
### English
- **Quick settings, in the spirit of Phoenix.** A battery chip (charge level and a Wi-Fi mark) sits at the top of the home screen; tap it, or choose *Quick settings* in the reader menu, to open a panel without leaving NookPoint. It shows the charge and has six switches: **Wi-Fi** (on/off with the network name and connection progress), **FTP** (a server for the memory card on port 2121, no password; the address is shown on the switch), **Rotation** (portrait / landscape for every app, via an invisible system overlay, like Rotation Locker), **Screenshot** (the whole screen with Phoenix's `fb2png`, saved to `Pictures/Screenshots`), **No refresh** (starts the NoRefresh app, which toggles the A2 mode of the Phoenix kernel: the screen stops redrawing) and **Reboot** (root). *Networks* connects to a saved Wi-Fi network; *System* opens the system settings.
- Wi-Fi: after switching it on, saved networks that Android 2.x left disabled are re-enabled and a reconnect is requested, and connecting from the list now saves the choice.
- Without root or `fb2png` the screenshot falls back to NookPoint's own screen.
### Русский
- **Быстрые настройки в духе Phoenix.** Вверху главного экрана плашка с зарядом батареи (процент и значок Wi-Fi); коснитесь её или выберите *Быстрые настройки* в меню читалки, и откроется панель, не выходя из NookPoint. Показан заряд и шесть переключателей: **Wi-Fi** (вкл/выкл, имя сети и ход подключения), **FTP** (сервер для карты памяти на порту 2121, без пароля; адрес виден на плитке), **Поворот экрана** (книжная / альбомная для всех приложений через невидимое системное окно, как Rotation Locker), **Скриншот** (весь экран через `fb2png` из Phoenix, в `Pictures/Screenshots`), **Без обновления** (запускает приложение NoRefresh, которое переключает A2-режим ядра Phoenix: экран перестаёт перерисовываться) и **Перезагрузка** (root). Кнопка *Сети* подключает к сохранённой сети Wi-Fi, *Система* открывает системные настройки.
- Wi-Fi: после включения сохранённые сети, которые Android 2.x оставил отключёнными, снова включаются и запрашивается переподключение; подключение из списка теперь сохраняет выбор.
- Без root или `fb2png` скриншот снимает только экран самого NookPoint.

## [0.11] - 2026-11-18
### English
- **A modern look made for E Ink:** flat design, rounded cards, pill buttons that turn black when pressed, line icons, a back chevron in every page header, thin separators and slim rounded progress bars.
- **New home screen:** a card for the book you are reading (cover, progress, annotation and a *Continue* button), recent books on a shelf, your shelves, and a dock with icons (Library, Apps, Wi-Fi, Online, Stats, Settings). No clock or battery on it.
- **Library toolbar** with icons (Search, Sort, Filter and the current view).
- **Fullscreen everywhere:** the system status bar (clock, battery, Wi-Fi icons) is hidden. The reader's own status line can still show a battery indicator (*Settings → Battery indicator*).
### Русский
- **Современный вид, сделанный под E Ink:** плоский дизайн, скруглённые карточки, кнопки-«таблетки», которые чернеют при нажатии, линейные иконки, кнопка «назад» в заголовке каждого экрана, тонкие разделители и узкие скруглённые индикаторы прогресса.
- **Новый главный экран:** карточка книги, которую вы читаете (обложка, прогресс, аннотация и кнопка «Продолжить»), последние книги на полке, ваши полки и нижняя док-панель с иконками (Библиотека, Приложения, Wi-Fi, Онлайн, Статистика, Настройки). Без часов и батареи.
- **Панель библиотеки** с иконками (Поиск, Сортировка, Фильтр и текущий вид).
- **Полный экран везде:** системная строка состояния (часы, батарея, значки Wi-Fi) скрыта. Собственная строка состояния читалки по-прежнему может показывать батарею (*Настройки → Индикатор батареи*).

## [0.10] - 2026-10-23
### English
- **Launcher.** NookPoint can now be the home screen of the device: the Home button opens it. A new **Apps** screen starts every installed app (plus shortcuts to Wi-Fi and system settings; apps can be hidden from the list). The main screen shows the time and battery. Set it up or switch back in *Settings → Home screen*.
- **Safety net:** after three crashes within three minutes NookPoint removes itself as the home screen so that you can pick another launcher.
- The main screen buttons are now two rows of three (Library, Stats, Apps / Wi-Fi, Online, Settings).
- Fixed: the *What's new* window could show a placeholder instead of text when the interface language was English.
### Русский
- **Лаунчер.** NookPoint теперь можно сделать главным экраном устройства: кнопка Home открывает его. Новый экран **«Приложения»** запускает все установленные программы (плюс быстрые ссылки на настройки Wi-Fi и системные настройки; приложения можно скрывать из списка). На главном экране показаны время и заряд батареи. Настроить или вернуть обратно: *Настройки → Главный экран (лаунчер)*.
- **Страховка:** после трёх сбоев за три минуты NookPoint сам перестаёт быть главным экраном, чтобы можно было выбрать другой лаунчер.
- Кнопки главного экрана теперь в два ряда по три (Библиотека, Статистика, Приложения / Wi-Fi, Онлайн, Настройки).
- Исправлено: окно «Что нового» при английском языке интерфейса могло показывать служебный текст вместо описания.

## [0.9] - 2026-10-21
### English
- **Visual shelves.** Covers stand on wooden boards. New *Shelves* screen with tiles (a fan of covers, name, number of books) for your own shelves, automatic shelves (Reading / New / Finished) and every series. Tap a tile to open the bookcase; long-press your own shelf to rename or delete it.
- New **bookcase view** in the library (List → Grid → Shelf), with reading progress on every cover.
- **Home screen:** recent books stand on a board, and a *Shelves* row with your shelves.
- *What's new* window after an update; release notes with install steps and a checksum are published automatically.
- Documentation (English and Russian), license and third-party notices.
### Русский
- **Наглядные полки.** Обложки стоят на деревянных досках. Новый экран «Полки» с плитками (веер обложек, название, число книг): свои полки, автоматические (Читаю / Новые / Прочитанные) и все серии. Касание плитки открывает книжный шкаф, долгое нажатие на свою полку: переименовать или удалить.
- Новый вид **«Полка»** в библиотеке (список → сетка → полка) с прогрессом чтения на каждой обложке.
- **Главный экран:** последние книги стоят на доске, добавлена строка «Полки».
- Окно «Что нового» после обновления; описание релиза с инструкцией по установке и контрольной суммой публикуется автоматически.
- Документация (русская и английская), лицензия и список сторонних компонентов.

## [0.8] - 2026-10-15
### English
- Error log, backups (manual and weekly automatic), permanent signing key and GitHub releases.
- FB2 support, pictures in books (zoom and rotate), full-text search, highlights and notes with export, saved-word list.
- Time left in the status bar, text weight, series, shelves (as lists), OPDS online catalogs, real TeX hyphenation patterns.
### Русский
- Журнал ошибок, резервные копии (ручные и еженедельные автоматические), постоянный ключ подписи и релизы на GitHub.
- FB2, картинки в книгах (масштаб и поворот), поиск по тексту, выделения и заметки с экспортом, список сохранённых слов.
- Время до конца в строке состояния, насыщенность текста, серии, полки (списком), онлайн-каталоги OPDS, переносы по настоящим шаблонам TeX.

## [0.7] - 2026-10-12
- Fast dictionaries (sampled index, sort-order detection, progress with Cancel), book annotation on the home screen and *Book info*.
- Быстрые словари (разреженный индекс, определение порядка сортировки, прогресс с отменой), аннотация книги на главном экране и «О книге».

## [0.6] - 2026-10-10
- Tolerant dictionary discovery (any folder name, archives, dictd, `.idx.gz`) and a diagnostics screen.
- Терпимый поиск словарей (любое имя папки, архивы, dictd, `.idx.gz`) и экран диагностики.

## [0.5] - 2026-10-08
- Flat library with search, sorting, filters and list/grid views; own day and month names (fixes digits instead of weekdays).
- Плоская библиотека с поиском, сортировкой, фильтрами, видами «список/сетка»; свои названия дней и месяцев.

## [0.4] - 2026-10-06
- Built-in fonts, dictionaries (StarDict), interface in Russian, French and Spanish, bookmarks, cleaner status bar.
- Встроенные шрифты, словари (StarDict), интерфейс на русском, французском и испанском, закладки, чистая строка состояния.

## [0.3] - 2026-10-03
- Links and footnotes, better typesetting (hyphenation, justification, styles, CSS), reading goals.
- Ссылки и сноски, улучшенная вёрстка (переносы, выравнивание, стили, CSS), цели по чтению.

## [0.2] - 2026-10-01
- Covers, statistics, new look.
- Обложки, статистика, новое оформление.

## [0.1] - 2026-09-28
- First version: EPUB/TXT reader, library, Wi-Fi book transfer.
- Первая версия: читалка EPUB/TXT, библиотека, передача книг по Wi-Fi.
