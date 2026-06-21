import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.ParsedLine;
import org.jline.reader.impl.DefaultParser;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

public class Main {
    private static final Set<String> BUILTINS = Set.of("echo", "exit", "type", "pwd", "cd", "jobs");
    private static String currentDirectory = System.getProperty("user.dir");
    private static int nextJobId = 1;

    public static void main(String[] args) throws Exception {
        Terminal terminal;
        try {
            terminal = TerminalBuilder.builder().system(true).build();
        } catch (Exception e) {
            try {
                terminal = TerminalBuilder.builder().dumb(true).build();
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        }

        DefaultParser parser = new DefaultParser();
        parser.setEscapeChars(new char[0]);
        parser.setQuoteChars(new char[0]);

        Completer completer = new MyCompleter();

        LineReader reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .parser(parser)
                .completer(completer)
                .option(LineReader.Option.LIST_AMBIGUOUS, false)
                .option(LineReader.Option.AUTO_MENU, false)
                .build();

        while (true) {
            String input;
            try {
                input = reader.readLine("$ ");
            } catch (org.jline.reader.UserInterruptException e) {
                continue;
            } catch (org.jline.reader.EndOfFileException e) {
                break;
            }
            List<String> parsedArgs = parseCommandLine(input);
            if (parsedArgs.isEmpty()) {
                continue;
            }

            // Extract redirection
            String redirectOutFile = null;
            boolean hasRedirectOut = false;
            boolean appendRedirectOut = false;
            String redirectErrFile = null;
            boolean hasRedirectErr = false;
            boolean appendRedirectErr = false;

            List<String> finalArgs = new ArrayList<>();
            for (int i = 0; i < parsedArgs.size(); i++) {
                String arg = parsedArgs.get(i);
                if (arg.equals(">") || arg.equals("1>")) {
                    if (i + 1 < parsedArgs.size()) {
                        redirectOutFile = parsedArgs.get(i + 1);
                        hasRedirectOut = true;
                        appendRedirectOut = false;
                        i++;
                    }
                } else if (arg.equals(">>") || arg.equals("1>>")) {
                    if (i + 1 < parsedArgs.size()) {
                        redirectOutFile = parsedArgs.get(i + 1);
                        hasRedirectOut = true;
                        appendRedirectOut = true;
                        i++;
                    }
                } else if (arg.equals("2>")) {
                    if (i + 1 < parsedArgs.size()) {
                        redirectErrFile = parsedArgs.get(i + 1);
                        hasRedirectErr = true;
                        appendRedirectErr = false;
                        i++;
                    }
                } else if (arg.equals("2>>")) {
                    if (i + 1 < parsedArgs.size()) {
                        redirectErrFile = parsedArgs.get(i + 1);
                        hasRedirectErr = true;
                        appendRedirectErr = true;
                        i++;
                    }
                } else {
                    finalArgs.add(arg);
                }
            }

            boolean isBackground = false;
            if (!finalArgs.isEmpty() && finalArgs.get(finalArgs.size() - 1).equals("&")) {
                isBackground = true;
                finalArgs.remove(finalArgs.size() - 1);
            }

            if (finalArgs.isEmpty()) {
                continue;
            }

            String command = finalArgs.get(0);
            List<String> commandArgs = finalArgs.subList(1, finalArgs.size());

            boolean isBuiltin = BUILTINS.contains(command);
            PrintStream originalOut = System.out;
            PrintStream originalErr = System.err;
            PrintStream fileOut = null;
            PrintStream fileErr = null;

            if (hasRedirectOut && isBuiltin) {
                try {
                    File file = new File(redirectOutFile);
                    File parent = file.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    if (appendRedirectOut) {
                        fileOut = new PrintStream(new FileOutputStream(file, true));
                    } else {
                        fileOut = new PrintStream(file);
                    }
                    System.setOut(fileOut);
                } catch (Exception e) {
                    System.err.println("Failed to open output redirection file: " + e.getMessage());
                    continue;
                }
            }

            if (hasRedirectErr && isBuiltin) {
                try {
                    File file = new File(redirectErrFile);
                    File parent = file.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    if (appendRedirectErr) {
                        fileErr = new PrintStream(new FileOutputStream(file, true));
                    } else {
                        fileErr = new PrintStream(file);
                    }
                    System.setErr(fileErr);
                } catch (Exception e) {
                    System.err.println("Failed to open error redirection file: " + e.getMessage());
                    continue;
                }
            }

            try {
                if (command.equals("exit")) {
                    int exitCode = 0;
                    if (!commandArgs.isEmpty()) {
                        try {
                            exitCode = Integer.parseInt(commandArgs.get(0));
                        } catch (NumberFormatException e) {
                            // ignore or default to 0
                        }
                    }
                    System.exit(exitCode);
                } else if (command.equals("echo")) {
                    System.out.println(String.join(" ", commandArgs));
                } else if (command.equals("pwd")) {
                    System.out.println(currentDirectory);
                } else if (command.equals("cd")) {
                    String targetPath = commandArgs.isEmpty() ? "~" : commandArgs.get(0);
                    if (targetPath.equals("~") || targetPath.startsWith("~/")) {
                        String home = System.getenv("HOME");
                        if (home == null) {
                            home = System.getProperty("user.home");
                        }
                        if (targetPath.equals("~")) {
                            targetPath = home;
                        } else {
                            targetPath = home + targetPath.substring(1);
                        }
                    }
                    File newDir = new File(targetPath);
                    if (!newDir.isAbsolute()) {
                        newDir = new File(currentDirectory, targetPath);
                    }
                    if (newDir.exists() && newDir.isDirectory()) {
                        try {
                            currentDirectory = newDir.getCanonicalPath();
                        } catch (Exception e) {
                            currentDirectory = newDir.getAbsolutePath();
                        }
                    } else {
                        System.out.println("cd: " + (commandArgs.isEmpty() ? "~" : commandArgs.get(0)) + ": No such file or directory");
                    }
                } else if (command.equals("type")) {
                    for (String target : commandArgs) {
                        if (target.isEmpty()) {
                            continue;
                        }
                        if (BUILTINS.contains(target)) {
                            System.out.println(target + " is a shell builtin");
                        } else {
                            String exePath = getExecutablePath(target);
                            if (exePath != null) {
                                System.out.println(target + " is " + exePath);
                            } else {
                                System.out.println(target + ": not found");
                            }
                        }
                    }
                } else if (command.equals("jobs")) {
                    // Empty implementation: no output, return to prompt
                } else {
                    String exePath = getExecutablePath(command);
                    if (exePath != null) {
                        try {
                            boolean isWindows = System.getProperty("os.name").toLowerCase().startsWith("windows");
                            List<String> cmdList = new ArrayList<>();
                            if (isWindows) {
                                cmdList.add(exePath);
                                cmdList.addAll(commandArgs);
                            } else {
                                cmdList.add("/bin/sh");
                                cmdList.add("-c");
                                cmdList.add("exec -a \"$0\" \"$@\"");
                                cmdList.add(command);
                                cmdList.add(exePath);
                                cmdList.addAll(commandArgs);
                            }
                            ProcessBuilder pb = new ProcessBuilder(cmdList);
                            pb.directory(new File(currentDirectory));
                            
                            // Redirect stdout
                            if (hasRedirectOut) {
                                File file = new File(redirectOutFile);
                                File parent = file.getParentFile();
                                if (parent != null && !parent.exists()) {
                                    parent.mkdirs();
                                }
                                if (appendRedirectOut) {
                                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(file));
                                } else {
                                    pb.redirectOutput(ProcessBuilder.Redirect.to(file));
                                }
                            } else {
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }

                            // Redirect stderr
                            if (hasRedirectErr) {
                                File file = new File(redirectErrFile);
                                File parent = file.getParentFile();
                                if (parent != null && !parent.exists()) {
                                    parent.mkdirs();
                                }
                                if (appendRedirectErr) {
                                    pb.redirectError(ProcessBuilder.Redirect.appendTo(file));
                                } else {
                                    pb.redirectError(ProcessBuilder.Redirect.to(file));
                                }
                            } else {
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }

                             pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                             
                             Process process = pb.start();
                             if (isBackground) {
                                 int jobId = nextJobId++;
                                 System.out.println("[" + jobId + "] " + process.pid());
                             } else {
                                 process.waitFor();
                             }
                        } catch (Exception e) {
                            System.out.println(command + ": command not found");
                        }
                    } else {
                        System.out.println(command + ": command not found");
                    }
                }
            } finally {
                if (fileOut != null) {
                    fileOut.close();
                    System.setOut(originalOut);
                }
                if (fileErr != null) {
                    fileErr.close();
                    System.setErr(originalErr);
                }
            }
        }
    }

    private static List<String> parseCommandLine(String input) {
        List<String> args = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inWord = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (inSingleQuote) {
                if (c == '\'') {
                    inSingleQuote = false;
                    inWord = true;
                } else {
                    // Treat every character literally inside single quotes, including backslashes
                    currentArg.append(c);
                }
            } else if (inDoubleQuote) {
                if (c == '"') {
                    inDoubleQuote = false;
                    inWord = true;
                } else if (c == '\\') {
                    if (i + 1 < input.length()) {
                        char next = input.charAt(i + 1);
                        if (next == '"' || next == '\\' || next == '$' || next == '`' || next == '\n') {
                            currentArg.append(next);
                            i++;
                        } else {
                            currentArg.append(c);
                        }
                    } else {
                        currentArg.append(c);
                    }
                } else {
                    currentArg.append(c);
                }
            } else {
                if (c == '\\') {
                    if (i + 1 < input.length()) {
                        currentArg.append(input.charAt(i + 1));
                        i++;
                        inWord = true;
                    } else {
                        currentArg.append(c);
                        inWord = true;
                    }
                } else if (c == '\'') {
                    inSingleQuote = true;
                    inWord = true;
                } else if (c == '"') {
                    inDoubleQuote = true;
                    inWord = true;
                } else if (c == ' ' || c == '\t') {
                    if (inWord) {
                        args.add(currentArg.toString());
                        currentArg.setLength(0);
                        inWord = false;
                    }
                } else {
                    currentArg.append(c);
                    inWord = true;
                }
            }
        }
        if (inWord) {
            args.add(currentArg.toString());
        }
        return args;
    }

    private static String getExecutablePath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) {
            return null;
        }
        
        boolean isWindows = System.getProperty("os.name").toLowerCase().startsWith("windows");
        String[] extensions = new String[]{""};
        if (isWindows) {
            String pathExt = System.getenv("PATHEXT");
            if (pathExt != null) {
                String[] extParts = pathExt.split(";");
                extensions = new String[extParts.length + 1];
                extensions[0] = ""; // Try exact name first
                for (int i = 0; i < extParts.length; i++) {
                    extensions[i + 1] = extParts[i].toLowerCase();
                }
            } else {
                extensions = new String[]{"", ".exe", ".bat", ".cmd", ".com"};
            }
        }

        String[] dirs = pathEnv.split(File.pathSeparator);
        for (String dir : dirs) {
            for (String ext : extensions) {
                File file = new File(dir, command + ext);
                if (file.isFile() && file.canExecute()) {
                    return file.getAbsolutePath();
                }
            }
        }
        return null;
    }

    static class MyCompleter implements Completer {
        private String lastWord = "";
        private int tabCount = 0;

        private String getLongestCommonPrefix(java.util.Collection<String> strs) {
            if (strs == null || strs.isEmpty()) {
                return "";
            }
            String prefix = null;
            for (String s : strs) {
                if (prefix == null) {
                    prefix = s;
                } else {
                    int j = 0;
                    while (j < prefix.length() && j < s.length() && prefix.charAt(j) == s.charAt(j)) {
                        j++;
                    }
                    prefix = prefix.substring(0, j);
                }
            }
            return prefix;
        }

        @Override
        public void complete(LineReader reader, ParsedLine line, List<Candidate> candidates) {
            String word = line.word();
            if (line.wordIndex() == 0) {
                java.util.Set<String> matches = new java.util.TreeSet<>();
                
                // 1. Match builtins
                for (String builtin : BUILTINS) {
                    if (builtin.startsWith(word)) {
                        matches.add(builtin);
                    }
                }
                
                // 2. Match executables in PATH
                String pathEnv = System.getenv("PATH");
                if (pathEnv != null) {
                    boolean isWindows = System.getProperty("os.name").toLowerCase().startsWith("windows");
                    String[] extensions = new String[]{""};
                    if (isWindows) {
                        String pathExt = System.getenv("PATHEXT");
                        if (pathExt != null) {
                            String[] extParts = pathExt.split(";");
                            extensions = new String[extParts.length + 1];
                            extensions[0] = "";
                            for (int i = 0; i < extParts.length; i++) {
                                extensions[i + 1] = extParts[i].toLowerCase();
                            }
                        } else {
                            extensions = new String[]{"", ".exe", ".bat", ".cmd", ".com"};
                        }
                    }

                    String[] dirs = pathEnv.split(File.pathSeparator);
                    for (String dir : dirs) {
                        File dirFile = new File(dir);
                        if (dirFile.exists() && dirFile.isDirectory()) {
                            File[] files = dirFile.listFiles();
                            if (files != null) {
                                for (File f : files) {
                                    if (f.isFile() && f.canExecute()) {
                                        String name = f.getName();
                                        if (isWindows) {
                                            for (String ext : extensions) {
                                                if (!ext.isEmpty() && name.toLowerCase().endsWith(ext)) {
                                                    name = name.substring(0, name.length() - ext.length());
                                                    break;
                                                }
                                            }
                                        }
                                        
                                        if (name.startsWith(word)) {
                                            matches.add(name);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                
                if (matches.size() > 1) {
                    String longestCommonPrefix = getLongestCommonPrefix(matches);
                    if (word.equals(longestCommonPrefix)) {
                        if (!word.equals(lastWord)) {
                            lastWord = word;
                            tabCount = 1;
                        } else {
                            tabCount++;
                        }

                        if (tabCount == 1) {
                            System.out.print("\u0007");
                            System.out.flush();
                        } else if (tabCount >= 2) {
                            String message = String.join("  ", matches);
                            reader.printAbove(message);
                            tabCount = 0;
                            lastWord = "";
                        }
                        return; // Do not add candidates so JLine doesn't display them itself
                    }
                }

                // If progress can be made or there's a unique match, add them
                for (String match : matches) {
                    candidates.add(new Candidate(match));
                }
            }
        }
    }
}