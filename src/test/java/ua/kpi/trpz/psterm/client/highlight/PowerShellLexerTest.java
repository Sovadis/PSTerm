package ua.kpi.trpz.psterm.client.highlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PowerShellLexerTest {

    private static String describe(String line) {
        return PowerShellLexer.tokenize(line).stream()
                .map(t -> t.kind() + "[" + line.substring(t.start(), t.end()) + "]")
                .collect(Collectors.joining());
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> cases() {
        return Stream.of(
                arguments("Get-Process", "COMMAND[Get-Process]"),
                arguments("ls", "COMMAND[ls]"),
                arguments("Get-Process -Name chrome", "COMMAND[Get-Process]PARAMETER[-Name]PLAIN[chrome]"),
                arguments("ls -la", "COMMAND[ls]PARAMETER[-la]"),
                arguments("git --version", "COMMAND[git]PARAMETER[--version]"),
                arguments("dir -Recurse:$true", "COMMAND[dir]PARAMETER[-Recurse:]VARIABLE[$true]"),
                arguments("$x = 5", "VARIABLE[$x]OPERATOR[=]NUMBER[5]"),
                arguments("$a=1", "VARIABLE[$a]OPERATOR[=]NUMBER[1]"),
                arguments("$a=-1", "VARIABLE[$a]OPERATOR[=]NUMBER[-1]"),
                arguments("$x = Get-Date", "VARIABLE[$x]OPERATOR[=]COMMAND[Get-Date]"),
                arguments("Write-Host \"hello world\"", "COMMAND[Write-Host]STRING[\"hello world\"]"),
                arguments("Write-Host 'it''s'", "COMMAND[Write-Host]STRING['it''s']"),
                arguments("Write-Output \"say `\"hi`\"\"", "COMMAND[Write-Output]STRING[\"say `\"hi`\"\"]"),
                arguments("Write-Output \"привіт\"", "COMMAND[Write-Output]STRING[\"привіт\"]"),
                arguments("echo 'unterminated", "COMMAND[echo]STRING['unterminated]"),
                arguments("echo \"a;b\"", "COMMAND[echo]STRING[\"a;b\"]"),
                arguments("$s = \"a $x b\"", "VARIABLE[$s]OPERATOR[=]STRING[\"a $x b\"]"),
                arguments("# comment", "COMMENT[# comment]"),
                arguments("ls # list", "COMMAND[ls]COMMENT[# list]"),
                arguments("echo hi#not", "COMMAND[echo]PLAIN[hi#not]"),
                arguments("<# block #> ls", "COMMENT[<# block #>]COMMAND[ls]"),
                arguments("$env:PATH", "VARIABLE[$env:PATH]"),
                arguments("${my var}", "VARIABLE[${my var}]"),
                arguments("$_ $? $$", "VARIABLE[$_]VARIABLE[$?]VARIABLE[$$]"),
                arguments("$x.Length", "VARIABLE[$x]PLAIN[.Length]"),
                arguments("@args", "VARIABLE[@args]"),
                arguments("[int]$x = 5", "TYPE[[int]]VARIABLE[$x]OPERATOR[=]NUMBER[5]"),
                arguments("[string[]]$a", "TYPE[[string[]]]VARIABLE[$a]"),
                arguments("[System.Collections.Generic.List[string]]", "TYPE[[System.Collections.Generic.List[string]]]"),
                arguments("[Console]::WriteLine(\"x\")",
                        "TYPE[[Console]]PLAIN[::WriteLine]PLAIN[(]STRING[\"x\"]PLAIN[)]"),
                arguments("$x = [math]::Pi", "VARIABLE[$x]OPERATOR[=]TYPE[[math]]PLAIN[::Pi]"),
                arguments("$x -is [int]", "VARIABLE[$x]OPERATOR[-is]TYPE[[int]]"),
                arguments("$a[0]", "VARIABLE[$a]PLAIN[[]NUMBER[0]PLAIN[]]"),
                arguments("cd C:\\Windows", "COMMAND[cd]PATH[C:\\Windows]"),
                arguments("cd C:", "COMMAND[cd]PATH[C:]"),
                arguments("cd ..", "COMMAND[cd]PATH[..]"),
                arguments("cd ~", "COMMAND[cd]PATH[~]"),
                arguments("Get-Content ./a/b.txt", "COMMAND[Get-Content]PATH[./a/b.txt]"),
                arguments("Get-Item .\\a.txt", "COMMAND[Get-Item]PATH[.\\a.txt]"),
                arguments(".\\script.ps1", "COMMAND[.\\script.ps1]"),
                arguments("Get-Item $env:USERPROFILE\\Documents",
                        "COMMAND[Get-Item]VARIABLE[$env:USERPROFILE]PATH[\\Documents]"),
                arguments("cmd /c dir", "COMMAND[cmd]PLAIN[/c]PLAIN[dir]"),
                arguments("dir *.txt", "COMMAND[dir]PLAIN[*.txt]"),
                arguments("notepad.exe file.txt", "COMMAND[notepad.exe]PLAIN[file.txt]"),
                arguments("$a -eq $b", "VARIABLE[$a]OPERATOR[-eq]VARIABLE[$b]"),
                arguments("$a -AND $b", "VARIABLE[$a]OPERATOR[-AND]VARIABLE[$b]"),
                arguments("$a -ne $null", "VARIABLE[$a]OPERATOR[-ne]VARIABLE[$null]"),
                arguments("-not $a", "OPERATOR[-not]VARIABLE[$a]"),
                arguments("$y -replace 'a','b'",
                        "VARIABLE[$y]OPERATOR[-replace]STRING['a']OPERATOR[,]STRING['b']"),
                arguments("1 + 2", "NUMBER[1]OPERATOR[+]NUMBER[2]"),
                arguments("$a+$b", "VARIABLE[$a]OPERATOR[+]VARIABLE[$b]"),
                arguments("$i++", "VARIABLE[$i]OPERATOR[++]"),
                arguments("Get-Date > out.txt", "COMMAND[Get-Date]OPERATOR[>]PLAIN[out.txt]"),
                arguments("a && b", "COMMAND[a]OPERATOR[&&]COMMAND[b]"),
                arguments("Write-Output 0xFF 1.5 10mb 1e3", "COMMAND[Write-Output]NUMBER[0xFF]NUMBER[1.5]NUMBER[10mb]NUMBER[1e3]"),
                arguments("Write-Output -5", "COMMAND[Write-Output]NUMBER[-5]"),
                arguments("7zip a.zip", "COMMAND[7zip]PLAIN[a.zip]"),
                arguments("echo 1.2.3", "COMMAND[echo]PLAIN[1.2.3]"),
                arguments("& 'C:\\Program Files\\x.exe' /?", "OPERATOR[&]STRING['C:\\Program Files\\x.exe']PLAIN[/?]"),
                arguments("Write-Output $(Get-Date)", "COMMAND[Write-Output]OPERATOR[$(]COMMAND[Get-Date]PLAIN[)]"),
                arguments("$a = @(1,2)",
                        "VARIABLE[$a]OPERATOR[=]OPERATOR[@]PLAIN[(]NUMBER[1]OPERATOR[,]NUMBER[2]PLAIN[)]"),
                arguments("Write-Output \"a\"; Get-Date", "COMMAND[Write-Output]STRING[\"a\"]OPERATOR[;]COMMAND[Get-Date]"),
                arguments("echo a;b", "COMMAND[echo]PLAIN[a]OPERATOR[;]COMMAND[b]"),
                arguments("ls | % { $_ }", "COMMAND[ls]OPERATOR[|]COMMAND[%]PLAIN[{]VARIABLE[$_]PLAIN[}]"),
                arguments("Get-ChildItem | Where-Object { $_.Length -gt 1kb }",
                        "COMMAND[Get-ChildItem]OPERATOR[|]COMMAND[Where-Object]PLAIN[{]VARIABLE[$_]PLAIN[.Length]"
                                + "OPERATOR[-gt]NUMBER[1kb]PLAIN[}]"),
                arguments("if ($x -gt 3) { \"big\" } else { \"small\" }",
                        "KEYWORD[if]PLAIN[(]VARIABLE[$x]OPERATOR[-gt]NUMBER[3]PLAIN[)]PLAIN[{]STRING[\"big\"]PLAIN[}]"
                                + "KEYWORD[else]PLAIN[{]STRING[\"small\"]PLAIN[}]"),
                arguments("IF ($a) { 1 }", "KEYWORD[IF]PLAIN[(]VARIABLE[$a]PLAIN[)]PLAIN[{]NUMBER[1]PLAIN[}]"),
                arguments("foreach ($i in 1..3) { $i }",
                        "KEYWORD[foreach]PLAIN[(]VARIABLE[$i]KEYWORD[in]NUMBER[1]OPERATOR[..]NUMBER[3]PLAIN[)]"
                                + "PLAIN[{]VARIABLE[$i]PLAIN[}]"),
                arguments("echo in", "COMMAND[echo]PLAIN[in]"),
                arguments("function Get-Foo { param($x); return $x }",
                        "KEYWORD[function]PLAIN[Get-Foo]PLAIN[{]KEYWORD[param]PLAIN[(]VARIABLE[$x]PLAIN[)]OPERATOR[;]"
                                + "KEYWORD[return]VARIABLE[$x]PLAIN[}]"),
                arguments("try { 1 } catch { 2 }",
                        "KEYWORD[try]PLAIN[{]NUMBER[1]PLAIN[}]KEYWORD[catch]PLAIN[{]NUMBER[2]PLAIN[}]"),
                arguments("a\nb", "COMMAND[a]COMMAND[b]"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void classifiesTokens(String line, String expected) {
        assertEquals(expected, describe(line));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void onlyWhitespaceLiesBetweenTokens(String line, String ignored) {
        int previousEnd = 0;
        for (Token token : PowerShellLexer.tokenize(line)) {
            assertTrue(token.end() > token.start(), "порожня лексема у: " + line);
            assertTrue(line.substring(previousEnd, token.start()).isBlank(), "пропущено текст перед лексемою у: " + line);
            previousEnd = token.end();
        }
        assertTrue(line.substring(previousEnd).isBlank(), "пропущено текст після останньої лексеми у: " + line);
    }

    @Test
    void emptyAndBlankLinesHaveNoTokens() {
        assertTrue(PowerShellLexer.tokenize("").isEmpty());
        assertTrue(PowerShellLexer.tokenize("   \t ").isEmpty());
    }

    @Test
    void reportsOffsetsIntoOriginalLine() {
        assertEquals(List.of(new Token(TokenKind.COMMAND, 2, 4), new Token(TokenKind.NUMBER, 5, 7)),
                PowerShellLexer.tokenize("  ls 42"));
    }
}
