package ua.kpi.trpz.psterm.tools;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.client.ui.UiDriver;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.net.TerminalServer;

/**
 * Знімки екрана для звіту: вбудований сервер на тимчасовому каталозі, справжній PowerShell, вікно клієнта
 * малюється в зображення без показу на екрані. Усі знімки — у світлих темах. Запуск: {@code gradle screenshots}.
 */
public final class ScreenshotMaker {

    private static final Path DEMO = Path.of("C:\\Demo");

    private final Path outputDir;

    private ScreenshotMaker(Path outputDir) {
        this.outputDir = outputDir;
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeAndWait(FlatLightLaf::setup);
        Path output = Path.of(args.length > 0 ? args[0] : "docs/screenshots").toAbsolutePath();
        Files.createDirectories(output);
        createDemoFiles();
        ScreenshotMaker maker = new ScreenshotMaker(output);
        try {
            maker.main01();
            maker.tabs02();
            maker.split03();
            maker.settings04();
            maker.solarized05();
            maker.customColors06();
            maker.uiCommand07();
            maker.errors08();
            maker.reconnect09();
        } finally {
            System.exit(0);
        }
    }

    private void main01() throws Exception {
        try (Session s = new Session()) {
            s.window.run("Get-ChildItem | Select-Object -First 3 Name, Length");
            s.window.run("Get-Item C:\\nonexistent");
            s.window.run("$x = 42; $x * 2");
            s.window.type("Get-ChildItem *.txt | Where-Object { $_.Length -gt 100 } # великі");
            s.window.fit(2);
            s.save("01-main.png", s.window.windowImage());
        }
    }

    private void tabs02() throws Exception {
        try (Session s = new Session()) {
            s.window.run("Get-Content -Encoding UTF8 notes.txt");
            s.window.run("Get-ChildItem *.txt | Select-Object Name, Length");
            s.window.run(":new");
            s.window.run("Set-Location docs");
            s.window.run("Get-ChildItem | Select-Object Name, Length");
            s.window.run(":new");
            s.window.run("Set-Location ..\\logs");
            s.window.run("ping.exe 127.0.0.1 -n 2");
            s.window.selectTab(0);
            s.window.fit(2);
            s.save("02-tabs.png", s.window.windowImage());
        }
    }

    private void split03() throws Exception {
        try (Session s = new Session()) {
            s.window.run(":split v");
            s.window.run(":split h");
            s.window.runIn(0, "dir -Name");
            s.window.runIn(1, "gc -Encoding UTF8 todo.txt");
            s.window.runIn(2, "cmd.exe /c ver");
            s.window.setHeight(430);
            s.save("03-split.png", s.window.windowImage());
        }
    }

    private void settings04() throws Exception {
        try (Session s = new Session()) {
            s.window.run(":color keyword #CC0000");
            s.save("04-settings.png", s.window.settingsImage());
        }
    }

    private void solarized05() throws Exception {
        try (Session s = new Session()) {
            s.window.run(":theme solarized");
            s.window.run("Get-ChildItem | Select-Object -First 3 Name, Length");
            s.window.run("Get-Item C:\\nonexistent");
            s.window.type("foreach ($f in dir *.txt) { $f.Name } # Solarized");
            s.window.fit(2);
            s.save("05-theme-solarized.png", s.window.windowImage());
        }
    }

    private void customColors06() throws Exception {
        try (Session s = new Session()) {
            s.window.run(":color keyword #CC0000; :color command #006400");
            s.window.run(":color string #7B1FA2; :color variable #E65100");
            s.window.run(":background #FFFBEA");
            s.window.run("Get-ChildItem | Select-Object -First 3 Name, Length");
            s.window.run("foreach ($f in dir *.txt) { if ($f.Length -gt 100) { \"big: $($f.Name)\" } }");
            s.window.type("Get-Process | Select-Object -First 1 Id # нові кольори");
            s.window.fit(2);
            s.save("06-custom-colors.png", s.window.windowImage());
        }
    }

    private void uiCommand07() throws Exception {
        try (Session s = new Session()) {
            s.window.run(":color keyword #CC0000");
            s.window.run(":font 16");
            s.window.run(":help");
            s.window.type("if ($true) { \"ключове слово тепер червоне\" }");
            s.window.fit(2);
            s.save("07-ui-command.png", s.window.windowImage());
        }
    }

    private void errors08() throws Exception {
        try (Session s = new Session()) {
            s.window.run("$x = 42");
            s.window.run("cmd.exe /c type C:\\Demo\\missing.txt");
            s.window.run("missing-tool.exe --version");
            s.window.start("Start-Sleep 30");
            Thread.sleep(1000);
            s.window.cancel();
            s.window.run("\"x = [$x]\"");
            s.window.fit(2);
            s.save("08-error-host.png", s.window.windowImage());
        }
    }

    private void reconnect09() throws Exception {
        try (Session s = new Session()) {
            s.window.run("Get-Location");
            s.window.run("$x = 42");
            s.window.run("Get-ChildItem | Select-Object -First 3 Name, Length");
            s.reopen();
            s.window.run("$x * 2");
            s.window.run(":history");
            s.window.fit(2);
            s.save("09-reconnect.png", s.window.windowImage());
        }
    }

    /** Один сервер на тимчасовому каталозі даних і вікно клієнта, підключене до нього. */
    private final class Session implements AutoCloseable {

        private final Path dataDir;
        private final TerminalServer server;
        private final String token = ServerConfig.randomToken();
        private TerminalClient client;
        private UiDriver window;

        Session() throws Exception {
            dataDir = Files.createTempDirectory("psterm-shot").toRealPath();
            server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dataDir, token, false));
            server.start();
            Responses.Hello hello = connect();
            ProfileDto profile = client.getProfile(null).get(10, TimeUnit.SECONDS);
            profile = client.saveProfile(new ProfileDto(profile.id(), profile.name(), profile.theme(),
                    profile.fontFamily(), profile.fontSize(), profile.backgroundRgb(), 740, 700, profile.shellPath(),
                    DEMO.toString(), profile.isDefault(), profile.syntaxColors())).get(10, TimeUnit.SECONDS);
            window = new UiDriver(client, hello, profile);
        }

        /** Закриває вікно й відкриває нове з новим підключенням: сесії живуть на сервері. */
        void reopen() throws Exception {
            window.close();
            Responses.Hello hello = connect();
            ProfileDto profile = client.getProfile(null).get(10, TimeUnit.SECONDS);
            window = new UiDriver(client, hello, profile);
        }

        private Responses.Hello connect() throws Exception {
            client = TerminalClient.connect("127.0.0.1", server.port());
            return client.hello(token, "ScreenshotMaker").get(30, TimeUnit.SECONDS);
        }

        void save(String name, BufferedImage image) throws IOException {
            Path file = outputDir.resolve(name);
            ImageIO.write(image, "png", file.toFile());
            System.out.println("Saved " + file + " (" + image.getWidth() + "×" + image.getHeight() + ")");
        }

        @Override
        public void close() throws Exception {
            try {
                window.close();
            } finally {
                server.stop();
                deleteQuietly(dataDir);
            }
        }
    }

    private static void deleteQuietly(Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // тимчасовий каталог буде прибрано системою
        }
    }

    /** Каталог C:\Demo з кількома файлами, щоб у знімках не з'являлися імена користувача й комп'ютера. */
    private static void createDemoFiles() throws IOException {
        Files.createDirectories(DEMO.resolve("docs"));
        Files.createDirectories(DEMO.resolve("logs"));
        write("notes.txt", "Нотатки до курсового проєкту PSTerminal.\n"
                + "Термінал працює за схемою клієнт-сервер: сесії живуть на сервері.\n"
                + "Підсвічування рядка введення налаштовується для кожного виду конструкцій.\n");
        write("report.txt", "Звіт про виконання лабораторних робіт.\n".repeat(8));
        write("todo.txt", "1. Перевірити тести\n2. Зібрати застосунок\n3. Підготувати знімки екрана\n");
        write("data.csv", "id;name;score\n1;Олена;92\n2;Тарас;87\n3;Марія;95\n");
        write("script.ps1", "param([string]$Name = 'світ')\nWrite-Output \"Привіт, $Name!\"\n");
        write("build.log", "[INFO] Збірка розпочата\n[INFO] Компіляція: 120 класів\n[INFO] Тести: 499 пройдено\n"
                + "[INFO] Збірка завершена\n");
        write("docs\\guide.md", "# Посібник\nЗапуск: PSTerminal.exe\n");
        write("docs\\design.md", "# Проєктування\nПатерни: Strategy, Interpreter, Command, Abstract Factory.\n");
        write("logs\\build.log", "[INFO] Збірка розпочата\n[INFO] Тести: 499 пройдено\n[INFO] Збірка завершена\n");
    }

    private static void write(String relative, String text) throws IOException {
        Files.writeString(DEMO.resolve(relative), text, StandardCharsets.UTF_8);
    }
}
