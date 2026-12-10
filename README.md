# PSTerminal

Графічний термінал для PowerShell у архітектурі клієнт-сервер (курсовий проєкт ТРПЗ, тема 8).
Java 21, Swing (FlatLaf), SQLite, JUnit 5, Gradle. Повна специфікація — `docs/SPEC.md`.

## Збірка і перевірка

```
gradle test                  # усі тести + звіт покриття JaCoCo (build/reports/jacoco)
gradle latencyBenchmark      # затримка «команда → перший вивід» через TCP (n, медіана, p95, max)
gradle screenshots           # знімки екрана для звіту в docs/screenshots (справжній PowerShell, каталог C:\Demo)
gradle packageApp            # build/dist/PSTerminal (PSTerminal.exe, PSTerminalServer.exe) і PSTerminal-1.0-win64.zip
```

Інтеграційні тести з реальним PowerShell пропускаються, якщо `powershell.exe`/`pwsh.exe` недоступні.

## Запуск

```
gradle run                   # клієнт; сервер знаходиться або запускається автоматично
gradle runServer -Pargs="--port 5050 --token my-secret"   # автономний сервер
```

Параметри сервера: `--host` (за замовчуванням `127.0.0.1`), `--port` (0 — вільний порт), `--data-dir`,
`--token`, `--exit-when-idle`. Каталог даних за замовчуванням — `%LOCALAPPDATA%\PSTerminal`
(`psterm.db`, `server.json`).

Режими:

- **автономний** — сервер запущено окремо; сесії живуть після закриття вікна клієнта, новий клієнт приєднується
  до них і отримує буфер виводу;
- **вбудований** — клієнт без `server.json` запускає сервер дочірнім процесом з `--exit-when-idle`
  (завершується через 5 с після відключення останнього клієнта);
- **явний** — `--server host:port --token T`.

Клієнт приймає також `--server host:port --token T` і `--data-dir PATH`.
Запакований застосунок не потребує встановленої Java: `PSTerminal.exe` (клієнт; за потреби сам запускає сервер)
і `PSTerminalServer.exe` (автономний сервер із консоллю).

## Гарячі клавіші

| Клавіші | Дія |
|---|---|
| Ctrl+Shift+T / Ctrl+Shift+W | нова вкладка / закрити панель (остання панель — вкладку) |
| Ctrl+Shift+D / Ctrl+Shift+E | розділити панель: одна під одною / поруч |
| Ctrl+Tab / Ctrl+Shift+Tab | наступна / попередня вкладка |
| Ctrl+C | копіювати виділене, інакше скасувати команду (або очистити введений рядок) |
| Ctrl+L | очистити вивід |
| ↑ / ↓, Home, Esc | історія введення, початок введення, очистити введення |
| Ctrl+, | налаштування (у діалозі: Ctrl+Z / Ctrl+Y — скасувати / повторити зміну) |

Службові команди `:theme`, `:color`, `:background`, `:font`, `:size`, `:new`, `:split h|v`, `:close`, `:clear`,
`:history`, `:help` (кілька через `;`) виконуються на клієнті й на сервер не надсилаються.

## Безпека

Сервер слухає лише `127.0.0.1`. Перший запит `hello` мусить містити токен (128-бітний, випадковий) із
`server.json`, файл доступний лише власнику. Рядок протоколу обмежено 1 МБ.

## Бекенд (пакети)

| Пакет | Призначення |
|---|---|
| `protocol`, `protocol.dto` | повідомлення (JSON-рядок на повідомлення), типи запитів і подій, DTO |
| `transport` | `Transport`: `TcpTransport`, `PipeTransport` (in-memory для тестів і вбудованого режиму) |
| `server.app` | `ServerMain`, `ServerConfig`, `DataDirectory`, `ServerInfoFile` |
| `server.net` | `TerminalServer`, `ClientConnection`, `RequestRouter`, `handlers/*` |
| `server.session` | `SessionManager`, `TerminalSession`, `ScrollbackBuffer`, `SessionListener` |
| `server.exec` | `CommandClassifier`, стратегії виконання, `PowerShellHost`, `ShellLocator` |
| `server.store` | SQLite: `Database`, репозиторії профілів, сесій, історії, розкладок |
| `client.net` | `TerminalClient`, `ClientEvent`, `ConnectionState`, `ServerLauncher` |
| `client.ui` | Swing-інтерфейс: `PsTermApp`, `MainWindow`, `TerminalTabs`, `PaneContainer`, `TerminalPanel`, `InputLineController`, `SettingsDialog` |
