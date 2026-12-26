package io.github.abdulmoueed6alvi.i18next;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The Java code in README.md is the body of the example methods here; this
 * runs each one and checks its output against the text block after it.
 */
class ExamplesTest {
    static void quickStart() {
        I18next i18n = new I18next(Map.of(
            "lng", "de",
            "fallbackLng", "en",
            "resources", Map.of(
                "en", Map.of("translation", Map.of(
                    "hello", "Hello {{name}}!",
                    "inbox_one", "You have {{count}} message",
                    "inbox_other", "You have {{count}} messages",
                    "signup", "Sign up")),
                "de", Map.of("translation", Map.of(
                    "hello", "Hallo {{name}}!",
                    "inbox_one", "Du hast {{count}} Nachricht",
                    "inbox_other", "Du hast {{count}} Nachrichten")))));

        System.out.println(i18n.t("hello", Map.of("name", "Ada")));
        System.out.println(i18n.t("inbox", Map.of("count", 1)));
        System.out.println(i18n.t("inbox", Map.of("count", 5)));
        System.out.println(i18n.t("signup")); // not in German: falls back to English
        System.out.println(i18n.t("hello", Map.of("name", "<b>Ada</b>", "lng", "en")));
    }

    static void pluralsAndContext() {
        I18next i18n = new I18next(Map.of(
            "lng", "ru",
            "resources", Map.of(
                "ru", Map.of("translation", Map.of(
                    "file_one", "{{count}} файл",
                    "file_few", "{{count}} файла",
                    "file_many", "{{count}} файлов")),
                "en", Map.of("translation", Map.of(
                    "friend_male", "A boyfriend",
                    "friend_female", "A girlfriend",
                    "place_ordinal_one", "{{count}}st place",
                    "place_ordinal_two", "{{count}}nd place",
                    "place_ordinal_few", "{{count}}rd place",
                    "place_ordinal_other", "{{count}}th place")))));

        for (int n : new int[] {1, 3, 5, 21}) {
            System.out.println(i18n.t("file", Map.of("count", n)));
        }
        I18next.FixedT en = i18n.getFixedT("en");
        System.out.println(en.t("friend", Map.of("context", "female")));
        System.out.println(en.t("place", Map.of("count", 22, "ordinal", true)));
    }

    static void nestingAndFormats() {
        I18next i18n = new I18next(Map.of(
            "lng", "en",
            "resources", Map.of("en", Map.of("translation", Map.of(
                "brand", "Example Store",
                "footer", "Thanks for shopping with $t(brand)",
                "shouted", "{{name, uppercase}}, your order is ready")))));
        // i18next's built-in formats use JavaScript's Intl API: register your own.
        i18n.addFormatter("uppercase", (value, lng, options) -> String.valueOf(value).toUpperCase(Locale.ROOT));

        System.out.println(i18n.t("footer"));
        System.out.println(i18n.t("shouted", Map.of("name", "Ada")));
    }

    static void loadDirectory() throws Exception {
        I18next i18n = new I18next(Map.of("lng", "de", "fallbackLng", "en"));
        // examples/locales/<lng>/<ns>.json, the layout of public/locales in a web app
        i18n.loadDirectory(Path.of("examples", "locales"), null);
        System.out.println(i18n.t("cart.items", Map.of("count", 2)));
    }

    static void pluralRules() {
        System.out.println(PluralRules.select("ar", 11, "cardinal"));
        System.out.println(PluralRules.categories("pl", "cardinal"));
    }

    interface Example {
        void run() throws Exception;
    }

    private static String capture(Example e) throws Exception {
        PrintStream old = System.out;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        System.setOut(new PrintStream(b, true, StandardCharsets.UTF_8));
        try {
            e.run();
        } finally {
            System.setOut(old);
        }
        return b.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void readmeExamplesRunAndPrintWhatTheReadmeSays() throws Exception {
        String readme = new String(Files.readAllBytes(Paths.get("README.md")), StandardCharsets.UTF_8);
        String source = new String(Files.readAllBytes(
            Paths.get("src/test/java/io/github/abdulmoueed6alvi/i18next/ExamplesTest.java")), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("```java\n(.*?)```\n\n```text\n(.*?)```", Pattern.DOTALL).matcher(readme);
        List<Example> examples = List.of(ExamplesTest::quickStart, ExamplesTest::pluralsAndContext,
            ExamplesTest::nestingAndFormats, ExamplesTest::loadDirectory, ExamplesTest::pluralRules);
        List<String> outputs = new ArrayList<>();
        for (Example e : examples) {
            outputs.add(capture(e));
        }
        int found = 0;
        while (m.find()) {
            found++;
            String indented = m.group(1).replaceAll("(?m)^(?=.)", "        ");
            assertTrue(source.contains(indented), "README block is not in ExamplesTest:\n" + m.group(1));
            assertTrue(outputs.contains(m.group(2)), "README output does not match any example:\n" + m.group(2));
        }
        assertEquals(examples.size(), found, "README java+text block pairs");
    }

    @Test
    void outputsMatchI18next() throws Exception {
        assertEquals("Hallo Ada!\nDu hast 1 Nachricht\nDu hast 5 Nachrichten\nSign up\nHello &lt;b&gt;Ada&lt;/b&gt;!\n",
            capture(ExamplesTest::quickStart));
        assertEquals("1 файл\n3 файла\n5 файлов\n21 файл\nA girlfriend\n22nd place\n", capture(ExamplesTest::pluralsAndContext));
        assertEquals("Thanks for shopping with Example Store\nADA, your order is ready\n", capture(ExamplesTest::nestingAndFormats));
        assertEquals("2 Artikel im Warenkorb\n", capture(ExamplesTest::loadDirectory));
        assertEquals("many\n[one, few, many, other]\n", capture(ExamplesTest::pluralRules));
    }
}
