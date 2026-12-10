package ua.kpi.trpz.psterm.client.ui;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import ua.kpi.trpz.psterm.client.net.ServerLauncher;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

/**
 * Точка входу клієнта. Без параметрів знаходить запущений сервер або запускає вбудований;
 * {@code --server host:port --token T} підключає до автономного сервера, {@code --data-dir PATH} задає каталог даних.
 */
public final class PsTermApp {

    private static final long PROFILE_TIMEOUT_SECONDS = 15;

    private PsTermApp() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(() -> {
            FlatLightLaf.setup();
            JDialog splash = createSplash();
            splash.setVisible(true);
            Thread.ofPlatform().name("connect").start(() -> connect(args, splash));
        });
    }

    private static void connect(String[] args, JDialog splash) {
        try {
            ServerLauncher.Connection connection = ServerLauncher.connect(args);
            TerminalClient client = connection.client();
            ProfileDto profile = client.getProfile(null).get(PROFILE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            SwingUtilities.invokeLater(() -> {
                splash.dispose();
                MainWindow window = new MainWindow(client, connection.hello(), ProfileMapper.toSettings(profile));
                window.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        System.exit(0);
                    }
                });
                window.setVisible(true);
                window.restoreWorkspace();
            });
        } catch (IOException | IllegalArgumentException | ExecutionException | TimeoutException e) {
            fail(splash, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail(splash, "Підключення перервано");
        }
    }

    private static void fail(JDialog splash, String reason) {
        SwingUtilities.invokeLater(() -> {
            splash.dispose();
            JOptionPane.showMessageDialog(null, "Не вдалося підключитися до сервера терміналу:\n" + reason,
                    "PSTerminal", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        });
    }

    private static JDialog createSplash() {
        JDialog splash = new JDialog((Frame) null, "PSTerminal");
        JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        JLabel label = new JLabel("Підключення до сервера терміналу…");
        label.setBorder(new EmptyBorder(16, 24, 8, 24));
        splash.add(label, BorderLayout.CENTER);
        splash.add(progress, BorderLayout.SOUTH);
        splash.setResizable(false);
        splash.pack();
        splash.setLocationRelativeTo(null);
        return splash;
    }
}
