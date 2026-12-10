# PSTerminal — специфікація реалізації (курсовий проєкт ТРПЗ, тема 8 «Powershell terminal»)

Застосунок — графічний термінал для PowerShell у архітектурі клієнт-сервер. Мова Java 21, Swing (FlatLaf), SQLite, JUnit 5, Gradle (системний `gradle` 9.2, **без wrapper**, лише `mavenCentral()`; не читати `~/.gradle/gradle.properties`).
Корінь проєкту — корінь репозиторію. Кореневий пакет: `ua.kpi.trpz.psterm`.
Стиль: ідентифікатори англійською, короткий Javadoc **українською** (одне речення на клас/публічний метод, без шуму), тексти інтерфейсу українською, LF, UTF-8, без коментарів «що робить рядок». Жодних git-комітів.

Це дипломна-подібна робота: код має бути чистим, зрозумілим, без мертвих класів. Кожен патерн — лише там, де він розв'язує реальну задачу (див. розділ 7). Нічого не вигадувати «для галочки».

## 1. Вимоги (з них виводяться тести)

Функціональні (FR):
- FR1 Виконання команд PowerShell у **довгоживучому хості** на сесію (змінні/функції/поточний каталог зберігаються між командами).
- FR2 Запуск виконуваних файлів (.exe/.bat/.cmd/.com) з потоковим виводом (stdout/stderr окремо), скасування Ctrl+C (вбиває дерево процесів).
- FR3 Кілька сесій: **вкладки** та **розділення вікна** (горизонтальне/вертикальне, рекурсивно); кожна панель — своя сесія.
- FR4 Підсвічування синтаксису рядка введення PowerShell з **налаштовуваними кольорами для кожного виду конструкцій**: COMMAND, PARAMETER, VARIABLE, STRING, NUMBER, COMMENT, OPERATOR, KEYWORD, TYPE, PATH.
- FR5 Налаштування кольору фону, шрифту (родина, розмір), **розміру вікна** (ширина×висота), теми (набір узгоджених кольорів); зміни застосовуються миттєво, зберігаються в БД, відновлюються після перезапуску; скасування/повтор змін (Ctrl+Z/Ctrl+Y у діалозі налаштувань).
- FR6 Історія команд (стрілки ↑/↓ у панелі; збереження в БД по сесіях; команда `:history`).
- FR7 Службові команди терміналу з префіксом `:` — `:theme <name>`, `:color <kind> <#RRGGBB>`, `:background <#RRGGBB>`, `:font <size>`, `:size <w> <h>`, `:new`, `:split h|v`, `:close`, `:clear`, `:history`, `:help`, послідовності через `;` (наприклад `:theme solarized; :font 16`).
- FR8 Клієнт-сервер: сервер володіє сесіями й БД, клієнт — лише UI. Після закриття вікна автономний сервер зберігає сесії; нове вікно клієнта **приєднується** до живих сесій (відтворює буфер виводу) та відновлює розкладку вкладок/панелей з БД.
- FR9 Повідомлення про помилки: помилка команди, збій хоста, втрата зв'язку — показуються в панелі, застосунок не завершується.

Нефункціональні (NFR) — кожна має бути **перевірювана** (тест або вимірювання, яке можна навести у звіті числами):
- NFR1 Продуктивність: медіанний час «команда → перший вивід» для `Write-Output 1` в уже запущеній сесії ≤ 150 мс (через TCP localhost); старт нової сесії ≤ 3 с. Забезпечити утиліту вимірювання `ua.kpi.trpz.psterm.tools.LatencyBenchmark` (друкує n, медіану, p95, max для TCP).
- NFR2 Надійність: падіння/вбивство процесу PowerShell-хоста → сесія автоматично піднімає новий хост із тим самим каталогом, клієнт отримує `event.hostRestarted`; відключення клієнта не завершує сервер (автономний режим); некоректний запит → відповідь `ok=false` з кодом помилки, з'єднання живе.
- NFR3 Безпека: сервер слухає лише `127.0.0.1` за замовчуванням; обов'язковий токен у `hello` (випадковий 128-біт, пишеться у файл `server.json` у каталозі даних з правами лише власника, де це можливо); невірний токен → закриття з'єднання; ліміт розміру рядка протоколу 1 МБ.
- NFR4 Обмеження ресурсів: буфер виводу сесії обмежений (ring buffer: ≤ 5000 фрагментів і ≤ 2 МБ тексту); історія в БД обмежена 5000 записів на сесію; пул потоків обмежений.
- NFR5 Розширюваність: нова тема = один клас-фабрика + рядок реєстрації; нова стратегія виконання = один клас + рядок реєстрації; нова службова команда = один клас виразу + рядок у парсері. Це має бути видно з коду (реєстри — `ThemeRegistry`, `ExecutionStrategyRegistry`, `UiCommandParser`).
- NFR6 Тестованість: ядро (протокол, класифікатор, лексер, парсер службових команд, теми, команди зі скасуванням, репозиторії) тестується без UI і без PowerShell; інтеграційні тести з реальним PowerShell пропускаються (`Assumptions`), якщо `powershell.exe` недоступний. Підключити JaCoCo, звіт покриття по пакетах без UI.
- NFR7 Переносимість: Windows 10/11, Windows PowerShell 5.1 або PowerShell 7+ (`pwsh`), автовизначення (спершу `pwsh`, потім `powershell`), шлях можна задати в профілі.
- NFR8 Зручність: гарячі клавіші (Ctrl+Shift+T нова вкладка, Ctrl+Shift+W закрити, Ctrl+Shift+D/E розділити, Ctrl+Tab перемикання, Ctrl+C скасувати, Ctrl+L очистити, ↑/↓ історія, Ctrl+, налаштування), контекстне меню копіювання/вставки.
- NFR9 Підтримка Unicode (UTF-8 наскрізно, кирилиця у виводі).

## 2. Структура коду (пакети — за компонентами системи, не за патернами)

```
ua.kpi.trpz.psterm
├── protocol          спільний контракт клієнт↔сервер (JSON-рядки)
│     Message, MessageKind, MessageTypes (константи типів), JsonCodec,
│     dto: ProfileDto, SyntaxColorDto?(або Map<String,Integer>), SessionInfo, OutputChunk, HistoryEntry, WorkspaceDto, ErrorCode
├── transport         канал передачі рядків
│     Transport (interface: send(String), setReceiver(Consumer<String>), setCloseListener(Runnable), close()),
│     TcpTransport, PipeTransport (пара in-memory з'єднаних транспортів для тестів/вбудованого режиму: PipeTransport.pair()),
│     TcpServerSocketAcceptor? (або у server.net)
├── server
│   ├── app           ServerMain (CLI: --port N (0=випадковий) --data-dir PATH --token T --exit-when-idle --host 127.0.0.1), ServerConfig, DataDirectory, ServerInfoFile (server.json)
│   ├── net           TerminalServer (accept loop, ліміт підключень), ClientConnection (читання, диспетчеризація, відправка подій), RequestRouter (Map<String, RequestHandler>), RequestHandler (interface), handlers/* (по одному на тип запиту), AuthGuard
│   ├── session       SessionManager, TerminalSession, SessionListener (Observer), ScrollbackBuffer (ring buffer), OutputSink
│   ├── exec          CommandClassifier, ParsedCommand (sealed: EmptyCommand, PowerShellCommand, ExecutableCommand), ExecutionStrategy (interface), PowerShellStrategy, ExecutableStrategy, ExecutionStrategyRegistry, ExecutionContext, ExecutionResult,
│   │                 PowerShellHost (довгоживучий процес: запуск, framing, restart), ShellLocator (pwsh→powershell), ProcessTreeKiller
│   └── store         Database (підключення, міграції, WAL), ProfileRepository, SessionRecordRepository, HistoryRepository, WorkspaceRepository (+ JDBC-реалізації прямо в цих класах, інтерфейси не обов'язкові)
├── client
│   ├── net           TerminalClient (abstraction; типізовані виклики: hello, createSession, attach, execute, cancel, closeSession, listSessions, history, profile*, workspace*; корелятор запит→CompletableFuture; підписка на події), ClientEvent (sealed), ServerLauncher (знайти server.json → підключитись, або запустити вбудований сервер дочірнім процесом того ж java з тим самим classpath), ConnectionState
│   ├── model         Workspace, TabModel, PaneNode (sealed: LeafNode, SplitNode), ProfileSettings (змінюваний), SyntaxKind (enum = TokenKind)
│   ├── highlight     PowerShellLexer, Token, TokenKind
│   ├── theme         ThemeFactory (abstract factory), LightThemeFactory, DarkThemeFactory, SolarizedLightThemeFactory, HighContrastThemeFactory, ThemeRegistry; продукти: SyntaxPalette, SurfaceStyle, PromptStyle
│   ├── command       UndoableCommand, CommandHistory, SetTokenColorCommand, SetBackgroundCommand, SetFontCommand, ApplyThemeCommand, SetWindowSizeCommand
│   ├── interpreter   UiExpression (interface: interpret(UiContext)), UiContext (interface), UiCommandParser, ParseException; вирази: ThemeExpression, ColorExpression, BackgroundExpression, FontExpression, SizeExpression, NewTabExpression, SplitExpression, CloseExpression, ClearExpression, HistoryExpression, HelpExpression, SequenceExpression
│   └── ui            PsTermApp (main), MainWindow, TerminalTabs, PaneContainer/SplitView, TerminalPanel (JTextPane), InputLineController, SettingsDialog, StatusBar, ShortcutBinder, UiContextImpl
└── tools             LatencyBenchmark, ScreenshotMaker (у test-джерелах)
```

Класи, не названі тут, можна додавати, якщо потрібно, але **не вигадувати зайвих шарів**. Назви з переліку — обов'язкові (на них посилатиметься звіт).

## 3. Протокол

Транспорт: TCP, кодування UTF-8, **один JSON-об'єкт на рядок** (`\n`). Бібліотека `com.google.code.gson:gson` (підібрати актуальну версію, що резолвиться з mavenCentral).
Обгортка: `{"id":<long|null>,"kind":"request|response|event","type":"<тип>","ok":true|false,"error":{"code":"...","message":"..."}|null,"payload":{...}}`.
Запити: `id` обов'язковий; відповідь має той самий `id`, `kind=response`, `type` запиту. Події: `kind=event`, `id=null`.

Типи запитів (payload → відповідь.payload):
- `hello` {token, clientName, protocol:1} → {serverVersion, shell:{path, version}, dataDir}. Перший запит; без нього інші → `ok=false, code=UNAUTHENTICATED` і закриття.
- `session.create` {profileId?, cwd?} → {sessionId, cwd, title}
- `session.attach` {sessionId} → {cwd, running:boolean, replay:[OutputChunk]} (після відповіді клієнт отримує нові події цієї сесії)
- `session.list` {} → {sessions:[SessionInfo{id,title,cwd,running,lastActivity}]}
- `session.execute` {sessionId, line} → {commandId, kind:"POWERSHELL|EXECUTABLE|EMPTY"} (відповідь одразу, вивід — подіями)
- `session.cancel` {sessionId}
- `session.close` {sessionId}
- `session.history` {sessionId, limit} → {entries:[HistoryEntry{line, exitCode, startedAt, durationMs}]}
- `profile.list` → {profiles:[ProfileDto]}; `profile.get` {id?} (без id — профіль за замовчуванням) → ProfileDto; `profile.save` {profile} → ProfileDto (валідація: розмір шрифту 8–48, вікно 400×300…7680×4320, кольори 0..0xFFFFFF, відомі TokenKind; інакше `INVALID_ARGUMENT`)
- `workspace.load` {name} → {layoutJson|null}; `workspace.save` {name, layoutJson}
- `server.ping` → {time}; `server.shutdown` → ok (сервер завершується після відповіді)
Події (server→client, `kind=event`):
- `output` {sessionId, seq, stream:"stdout|stderr|info", text}
- `commandFinished` {sessionId, commandId, exitCode, cwd, durationMs}
- `sessionClosed` {sessionId, reason}
- `hostRestarted` {sessionId, cwd, reason}
Коди помилок (`ErrorCode`): UNAUTHENTICATED, INVALID_ARGUMENT, NOT_FOUND, BUSY (команда вже виконується), INTERNAL, TOO_LARGE.

## 4. Сервер: виконання команд

- `CommandClassifier.classify(String line, Path cwd)` → `ParsedCommand`:
  - порожній/пробіли → `EmptyCommand`;
  - перший токен (з урахуванням лапок) має розширення `.exe|.com|.bat|.cmd` **і** рядок не містить метасимволів `| ; & > < ` ` $( ` поза лапками → `ExecutableCommand(path, args)` (шлях: абсолютний, відносний до cwd або знайдений у PATH);
  - інакше → `PowerShellCommand(text)`.
  Усе це має юніт-тести (таблиця вхід→клас).
- `ExecutionStrategy` { `boolean supports(ParsedCommand)`; `ExecutionResult execute(ExecutionContext ctx, ParsedCommand cmd, OutputSink sink)`; `void cancel()` }. `ExecutionStrategyRegistry` тримає впорядкований список, вибирає першу, що `supports`.
- `PowerShellHost`: процес `<shell> -NoLogo -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command -`, stdin/stdout/stderr — pipe, читання stdout і stderr окремими потоками. Ініціалізація: `[Console]::OutputEncoding=[Text.Encoding]::UTF8; $OutputEncoding=[Text.Encoding]::UTF8; Set-Location -LiteralPath '<cwd>'`.
  Команда відправляється **одним рядком**: `Invoke-Expression ([Text.Encoding]::Unicode.GetString([Convert]::FromBase64String('<base64 UTF-16LE тексту>'))); $global:__psterm_ok=$?; [Console]::Out.WriteLine('<<PSTERM-END:<id>:'+[int](-not $global:__psterm_ok)+':'+(Get-Location).Path+'>>'); [Console]::Error.WriteLine('<<PSTERM-END:<id>>>')`.
  Команда завершена, коли отримано **обидва** маркери (stdout і stderr) — так порядок stdout/stderr не губиться. Рядки між маркерами → `sink.accept(stdout|stderr, text)`. Маркер ніколи не потрапляє в вивід. Логіка вже перевірена вручну: працює, стан між командами зберігається, UTF-8 коректний, помилки йдуть у stderr. Помилки парсингу/виконання PowerShell — у stderr (текст помилки як є).
  Скасування: вбити дерево процесів хоста (`ProcessHandle.descendants()` + `destroyForcibly`), піднімити новий хост у тому ж cwd, надіслати `info`-вивід «[хост перезапущено, змінні скинуто]» і `hostRestarted`. Те саме при несподіваному завершенні хоста.
  Один виконуваний запит за раз у сесії (інакше `BUSY`).
- `ExecutableStrategy`: `ProcessBuilder` у cwd сесії, читання stdout/stderr потоково (буферизація за рядками або за 8 КБ/50 мс), `exitCode`; cancel = `ProcessTreeKiller`.
- Після кожної команди сесія оновлює `cwd` (з маркера PowerShell; для `ExecutableCommand` cwd не змінюється) і пише `HistoryEntry` у БД (обмеження 5000/сесію).
- `TerminalSession`: id (UUID), `ScrollbackBuffer`, список `SessionListener`, `execute`, `cancel`, `close`, `attach(listener) → replay`. Подія `output` має зростаючий `seq` у межах сесії. `SessionManager`: створення/пошук/закриття; закриття вбиває хост; `exitWhenIdle` — сервер завершується через 5 с після відключення останнього клієнта, **якщо** запущено з `--exit-when-idle` (вбудований режим); автономний — працює далі.
- `ShellLocator`: з профілю `shell_path`, інакше `pwsh.exe` у PATH, інакше `powershell.exe` (System32\WindowsPowerShell\v1.0). Версію отримати один раз (`$PSVersionTable.PSVersion.ToString()`).

## 5. База даних (SQLite, файл `psterm.db` у каталозі даних; за замовчуванням `%LOCALAPPDATA%\PSTerminal`)

`Database`: одне з'єднання з синхронізацією або пул ≤ 4; `PRAGMA journal_mode=WAL; foreign_keys=ON`; міграції за `schema_version` (V1 нижче). DDL — у ресурсі `db/V1__init.sql`.
```
profile(id INTEGER PK AUTOINCREMENT, name TEXT NOT NULL UNIQUE, theme TEXT NOT NULL, font_family TEXT NOT NULL, font_size INTEGER NOT NULL,
        background_rgb INTEGER NOT NULL, window_width INTEGER NOT NULL, window_height INTEGER NOT NULL, shell_path TEXT, start_dir TEXT, is_default INTEGER NOT NULL DEFAULT 0)
syntax_color(profile_id INTEGER NOT NULL REFERENCES profile(id) ON DELETE CASCADE, token_kind TEXT NOT NULL, rgb INTEGER NOT NULL, PRIMARY KEY(profile_id, token_kind))
session_record(id TEXT PK, profile_id INTEGER NOT NULL REFERENCES profile(id), title TEXT NOT NULL, cwd TEXT NOT NULL, created_at TEXT NOT NULL, closed_at TEXT)
command_history(id INTEGER PK AUTOINCREMENT, session_id TEXT NOT NULL REFERENCES session_record(id) ON DELETE CASCADE, line TEXT NOT NULL, exit_code INTEGER, started_at TEXT NOT NULL, duration_ms INTEGER)
workspace(name TEXT PK, layout_json TEXT NOT NULL, updated_at TEXT NOT NULL)
```
Індекси: `command_history(session_id, id)`, `session_record(closed_at)`. Профіль за замовчуванням «Default» (тема `light`, Consolas 14, фон білий, 1100×700) створюється міграцією/першим запуском разом з кольорами теми.
Репозиторії — прості JDBC без ORM; усі SQL параметризовані.

## 6. Клієнт: UI та поведінка

- `TerminalClient` працює поверх `Transport`: окремий потік читання, `ConcurrentHashMap<Long,CompletableFuture>` для відповідей, слухачі подій викликаються **не в EDT** — UI сам робить `SwingUtilities.invokeLater`.
- `ServerLauncher.connect(args)`: `--server host:port --token T` → підключитись до явного сервера; інакше прочитати `server.json` (port, token, pid) із каталогу даних, перевірити `server.ping`; якщо недоступний — запустити вбудований сервер (`java -cp <java.class.path> ua.kpi.trpz.psterm.server.app.ServerMain --port 0 --exit-when-idle --data-dir …`), дочекатись `server.json`, підключитись. Токен/порт не передавати у командному рядку, що видно в списку процесів, крім випадку явного `--token` від користувача (вбудований: токен у `server.json`, сервер сам генерує).
- `MainWindow`: меню (Файл: нова вкладка, закрити; Вигляд: розділити; Параметри…, Довідка), `TerminalTabs` (JTabbedPane з кнопкою «+», закриття вкладки), `StatusBar` (стан з'єднання, версія PowerShell, cwd активної панелі, тема). Розмір вікна з профілю; при закритті — зберегти розмір у профіль і розкладку у `workspace`.
- `TerminalPanel` (JTextPane + StyledDocument): шрифт/фон/колір з профілю й теми; вивід додається стилізованими фрагментами (stdout — колір тексту, stderr — колір помилки, info — приглушений); рядок введення — останній редагований рядок після підказки `PS <cwd>> `; редагований регіон — тільки після підказки; Enter відправляє; ↑/↓ історія; **підсвічування вводу**: після кожної зміни перебудувати стилі токенів `PowerShellLexer` у регіоні введення кольорами `SyntaxPalette`; Ctrl+C: якщо є виділення — копіювати, інакше `session.cancel`; Ctrl+L очистити; під час виконання команди введення заблоковане, підказка не показується до `commandFinished`. Обмеження розміру документа (~ 20000 рядків) — обрізати зверху.
  Рядок, що починається з `:`, не йде на сервер: `UiCommandParser.parse(line).interpret(uiContext)`; помилка розбору → `info`-вивід червоним.
- `SettingsDialog` (модальний немодальний, не більше одного): вибір теми (ComboBox із `ThemeRegistry`), таблиця «вид конструкції — колір» із кнопкою вибору (JColorChooser), колір фону, шрифт (ComboBox родин моноширинних шрифтів + Spinner розміру), ширина/висота вікна, шлях до shell; кнопки «Скасувати зміну»/«Повторити» (CommandHistory), «Скинути до теми», «Закрити». Кожна зміна = `UndoableCommand` + `profile.save`.
- `PowerShellLexer`: токенізація рядка: коментар `#…`, рядки `'…'` і `"…"` (з екрануванням `` ` `` та `''`), змінні `$name`, `${…}`, `$env:X`, числа, параметри `-Name`, оператори (`-eq -ne -and -or -not -like -match …` та `| ; = + * / % < > & ,`), ключові слова (`if else elseif foreach for while do switch function param return break continue try catch finally throw begin process end in`), типи `[System.String]`, шляхи (токен з `\` або `/` або починається `.\`, `~`, `C:`), перше слово команди → COMMAND. Без залежностей. Багато юніт-тестів.
- Теми (абстрактна фабрика): `ThemeFactory { String id(); String displayName(); SyntaxPalette createPalette(); SurfaceStyle createSurface(); PromptStyle createPrompt(); }`. Світлі теми мають **білий/світлий фон** (Light — білий; SolarizedLight — #FDF6E3), DarkTheme і HighContrast — темні. Продукти — незмінні record'и з кольорами.
- Розкладка робочого простору (JSON у `workspace`): `{tabs:[{title, root:{type:"leaf",sessionId,cwd}|{type:"split",orientation:"h|v",ratio,first,second}}], active:int}`; при старті клієнта: `session.list` → для кожного листа: живий `sessionId` → `attach` (replay), інакше `session.create{cwd}`.

## 7. Патерни — що саме вирішують (використати саме так, не інакше)

| Патерн | Де | Яку задачу вирішує |
|---|---|---|
| Strategy | `ExecutionStrategy` + реєстр | різні способи виконання (PowerShell-хост / виконуваний файл) обираються за видом команди; новий спосіб — додати клас |
| Interpreter | `client.interpreter` (`UiExpression`) | граматика службових команд `:…` з послідовностями `;`; кожне правило — клас-вираз над `UiContext`; AST будується парсером |
| Command | `client.command` (`UndoableCommand`, `CommandHistory`) | скасування/повтор змін налаштувань, єдина точка збереження в профіль; вирази Interpreter виконують ті самі команди |
| Abstract Factory | `ThemeFactory` | теми — узгоджені сімейства (палітра + поверхня + підказка), клієнт не залежить від конкретних тем |
| Bridge | `TerminalClient` (абстракція) ↔ `Transport` (реалізація: `TcpTransport`, `PipeTransport`) | однакова логіка клієнта над TCP у промислі та над in-memory каналом у тестах/вбудованому режимі |
| Observer | `SessionListener`, слухачі подій клієнта, `ProfileSettings` listeners | розсилка виводу сесії кільком підписникам (приєднання/перепідключення), оновлення UI при зміні налаштувань |
| Client-Server | уся система | сесії й БД живуть незалежно від вікна; повторне приєднання; автономний сервер |

## 8. Тести (мінімум; усі мають проходити, `gradle test`)

Юніт (без PowerShell): `CommandClassifierTest` (≥ 25 рядків), `PowerShellLexerTest` (≥ 30), `UiCommandParserTest` + інтерпретація на фейковому `UiContext` (≥ 20), `ThemeFactoryTest`/`ThemeRegistryTest`, `CommandHistoryTest` (undo/redo/ліміт), `JsonCodecTest`, `ScrollbackBufferTest` (ліміти), репозиторії на тимчасовому каталозі (CRUD, валідація, каскад, ліміт історії), `RequestRouterTest` (INVALID_ARGUMENT/UNAUTHENTICATED/NOT_FOUND, TOO_LARGE).
Інтеграційні (реальний PowerShell, `Assumptions.assumeTrue(shellAvailable)`): виконання `Write-Output`, збереження змінних між командами, `cd` змінює cwd, stderr для помилки, UTF-8 кирилиця, скасування `Start-Sleep 30` ≤ 3 с і відновлення сесії, `ExecutableCommand` (`cmd.exe /c echo` через `.exe`), вбивство процесу хоста → автовідновлення + `hostRestarted`, TCP-сценарій (хелло з невірним токеном закривається; вірним — create/execute/events), приєднання другого клієнта до живої сесії з replay, відключення клієнта не вбиває сервер, `--exit-when-idle` завершує сервер.
Покриття: JaCoCo (`gradle test jacocoTestReport`), звіт без UI-пакета у `build/reports/jacoco`.
UI-тести — лише дим-тест (створення `MainWindow` у headless-несумісному середовищі пропустити через `Assumptions.assumeFalse(GraphicsEnvironment.isHeadless())`) і `ScreenshotMaker` (див. нижче).

## 9. Збірка і поставка

- `build.gradle`: `application` (mainClass `ua.kpi.trpz.psterm.client.ui.PsTermApp`), завдання `runServer` (ServerMain), `jacoco`, `test` (useJUnitPlatform, `-Dfile.encoding=UTF-8`, heap достатній), завдання `latencyBenchmark` (JavaExec, запускає `LatencyBenchmark`).
- Завдання `packageApp`: `jpackage --type app-image --name PSTerminal --input build/dist-libs --main-jar psterm.jar --main-class … --dest build/dist --java-options "-Dfile.encoding=UTF-8"` (без `--type exe/msi`: WiX не встановлено), потім zip `build/dist/PSTerminal-1.0-win64.zip`. Додати також другий лаунчер для автономного сервера (`PSTerminalServer.exe`) — через `--add-launcher` з файлом властивостей (main-class ServerMain, `win-console=true`).
- `README.md` короткий (збірка, запуск, режими).

## 10. Скріншоти для звіту (`ScreenshotMaker`, test-джерела, завдання `gradle screenshots`)

Малює компоненти в `BufferedImage` без потреби у видимому вікні; **лише світлі теми, білий/світлий фон** (друк!). Реальні дані: запускати вбудований сервер на тимчасовому каталозі даних і справжній PowerShell. Файли у `docs/screenshots/`: `01-main.png` (одна вкладка, кілька команд, у т.ч. помилка червоним і підсвічений рядок введення), `02-tabs.png` (3 вкладки), `03-split.png` (вікно розділене на 3 панелі, різні команди), `04-settings.png` (діалог налаштувань), `05-theme-solarized.png` (після `:theme solarized`), `06-custom-colors.png` (змінений колір кількох конструкцій і світлий фон), `07-ui-command.png` (`:help` або `:color …` у дії), `08-error-host.png` (повідомлення про помилку виконуваного файлу/збій), `09-reconnect.png` (після нового підключення клієнта відтворено буфер сесії; можна комбінувати з 01). Розмір кадру ~ 1100×700, шрифт ≥ 14 pt. Кожен знімок має бути перевірений на читабельність.

## 11. Принцип приймання

`gradle test` зелений; `gradle runServer` і `gradle run` працюють; `gradle packageApp` дає запускний `PSTerminal.exe`; статистика: кількість тестів, покриття, LOC (розрахую окремо). Усі числа у звіті брати з реальних запусків.
