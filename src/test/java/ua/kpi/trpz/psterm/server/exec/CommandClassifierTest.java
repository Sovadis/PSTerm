package ua.kpi.trpz.psterm.server.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CommandClassifierTest {

    @TempDir
    Path root;

    private Path pathDir;
    private Path cwd;
    private CommandClassifier classifier;

    @BeforeEach
    void setUp() throws IOException {
        pathDir = Files.createDirectories(root.resolve("bin"));
        cwd = Files.createDirectories(root.resolve("work"));
        for (String name : List.of("tool.exe", "run.bat", "script.cmd", "dos.com")) {
            Files.createFile(pathDir.resolve(name));
        }
        Files.createFile(cwd.resolve("local.exe"));
        Files.createDirectories(cwd.resolve("sub"));
        Files.createFile(cwd.resolve("sub").resolve("inner.exe"));
        Files.createDirectories(root.resolve("Program Files"));
        Files.createFile(root.resolve("Program Files").resolve("spaced.exe"));
        classifier = new CommandClassifier(new PathResolver(List.of(pathDir)));
    }

    static Stream<Arguments> powerShellLines() {
        return Stream.of(
                Arguments.of("Write-Output 1"),
                Arguments.of("Get-ChildItem | Sort-Object Name"),
                Arguments.of("$x = 5"),
                Arguments.of("tool"),
                Arguments.of("notexe.txt"),
                Arguments.of("tool.exe.txt"),
                Arguments.of("echo tool.exe"),
                Arguments.of("missing.exe"),
                Arguments.of(".\\missing.exe"),
                Arguments.of("tool.exe | more"),
                Arguments.of("tool.exe; Write-Output 1"),
                Arguments.of("tool.exe && other"),
                Arguments.of("tool.exe > out.txt"),
                Arguments.of("tool.exe < in.txt"),
                Arguments.of("tool.exe `n"),
                Arguments.of("tool.exe $(Get-Date)"),
                Arguments.of("tool.exe $env:PATH"),
                Arguments.of("tool.exe \"value $x\""),
                Arguments.of("tool.exe 'unterminated"),
                Arguments.of("& tool.exe"));
    }

    @ParameterizedTest
    @MethodSource("powerShellLines")
    void goesToPowerShell(String line) {
        ParsedCommand command = classifier.classify(line, cwd);

        PowerShellCommand powerShell = assertInstanceOf(PowerShellCommand.class, command);
        assertEquals(line, powerShell.text());
    }

    @ParameterizedTest
    @MethodSource("blankLines")
    void blankIsEmpty(String line) {
        assertInstanceOf(EmptyCommand.class, classifier.classify(line, cwd));
    }

    static Stream<String> blankLines() {
        return Stream.of("", " ", "   ", "\t", " \t ");
    }

    @Test
    void nullIsEmpty() {
        assertInstanceOf(EmptyCommand.class, classifier.classify(null, cwd));
    }

    private ExecutableCommand executable(String line) {
        return assertInstanceOf(ExecutableCommand.class, classifier.classify(line, cwd));
    }

    @Test
    void bareNameIsFoundOnPath() {
        ExecutableCommand command = executable("tool.exe");

        assertEquals(pathDir.resolve("tool.exe"), command.executable());
        assertEquals(List.of(), command.args());
    }

    @Test
    void argumentsAreSplitOnWhitespace() {
        assertEquals(List.of("a", "b", "c"), executable("tool.exe a  b\tc").args());
    }

    @Test
    void extensionIsCaseInsensitive() {
        assertEquals(pathDir.resolve("tool.exe").toString().toLowerCase(),
                executable("TOOL.EXE").executable().toString().toLowerCase());
    }

    @ParameterizedTest
    @MethodSource("supportedExtensions")
    void supportedExtensionsAreExecutable(String name) {
        assertEquals(pathDir.resolve(name), executable(name + " /x").executable());
    }

    static Stream<String> supportedExtensions() {
        return Stream.of("tool.exe", "run.bat", "script.cmd", "dos.com");
    }

    @Test
    void singleQuotedArgumentKeepsMetacharactersLiteral() {
        assertEquals(List.of("a | b; c"), executable("tool.exe 'a | b; c'").args());
    }

    @Test
    void doubleQuotedArgumentWithoutExpansionIsOneArgument() {
        assertEquals(List.of("a b", "c"), executable("tool.exe \"a b\" c").args());
    }

    @Test
    void relativeExecutableIsResolvedAgainstCwd() {
        assertEquals(cwd.resolve("local.exe"), executable(".\\local.exe").executable());
    }

    @Test
    void relativeSubdirectoryPathIsResolved() {
        assertEquals(cwd.resolve("sub").resolve("inner.exe"), executable("sub\\inner.exe x").executable());
    }

    @Test
    void absolutePathIsUsedAsIs() {
        Path absolute = pathDir.resolve("tool.exe");

        assertEquals(absolute, executable(absolute + " --flag").executable());
    }

    @Test
    void quotedPathWithSpacesIsOneToken() {
        Path spaced = root.resolve("Program Files").resolve("spaced.exe");

        ExecutableCommand command = executable("\"" + spaced + "\" go");

        assertEquals(spaced, command.executable());
        assertEquals(List.of("go"), command.args());
    }

    @Test
    void bareNameInCwdIsNotRunWithoutPath() {
        assertInstanceOf(PowerShellCommand.class, classifier.classify("local.exe", cwd));
    }

    @Test
    void executableCommandReportsItsKind() {
        assertEquals(ua.kpi.trpz.psterm.protocol.dto.CommandKind.EXECUTABLE, executable("tool.exe").kind());
        assertEquals(ua.kpi.trpz.psterm.protocol.dto.CommandKind.POWERSHELL, new PowerShellCommand("x").kind());
        assertEquals(ua.kpi.trpz.psterm.protocol.dto.CommandKind.EMPTY, new EmptyCommand().kind());
    }
}
