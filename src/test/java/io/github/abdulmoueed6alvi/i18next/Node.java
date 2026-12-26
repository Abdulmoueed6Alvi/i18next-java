package io.github.abdulmoueed6alvi.i18next;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Runs the scripts in src/test/js with Node (skipped without node and npm install, unless I18NEXT_REQUIRE_JS=1). */
final class Node {
    static final Path JS_DIR = Paths.get("src", "test", "js");

    private Node() {
    }

    static String node() {
        String path = System.getenv("PATH");
        boolean haveModules = Files.isDirectory(JS_DIR.resolve("node_modules").resolve("i18next"));
        if (path != null && haveModules) {
            for (String dir : path.split(File.pathSeparator)) {
                for (String name : new String[] {"node", "node.exe"}) {
                    File f = new File(dir, name);
                    if (f.isFile() && f.canExecute()) {
                        return f.getAbsolutePath();
                    }
                }
            }
        }
        if ("1".equals(System.getenv("I18NEXT_REQUIRE_JS"))) {
            fail("node and src/test/js/node_modules are needed: cd src/test/js && npm install");
        }
        assumeTrue(false, "needs node and `npm install` in src/test/js");
        return null;
    }

    static String run(String script, String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(node());
        cmd.add(JS_DIR.resolve(script).toString());
        for (String a : args) {
            cmd.add(a);
        }
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String out;
        try (InputStream in = p.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            in.transferTo(b);
            out = b.toString(StandardCharsets.UTF_8);
        }
        if (p.waitFor() != 0) {
            fail(script + " failed");
        }
        return out;
    }
}
