// The same locales/<lng>/translation.json files a React or Vue app loads with
// i18next, read on the Java side (for example in a Spring controller, a mail
// job or a CLI).
//
//   mvn -q compile && java -cp target/classes examples/SharedLocales.java

import io.github.abdulmoueed6alvi.i18next.I18next;
import java.nio.file.Path;
import java.util.Map;

public class SharedLocales {
    public static void main(String[] args) throws Exception {
        I18next i18n = new I18next(Map.of("lng", "en", "fallbackLng", "en"));
        i18n.loadDirectory(Path.of("examples", "locales"), null);

        System.out.println(i18n.t("welcome", Map.of("name", "Ada")));
        System.out.println(i18n.t("cart.items", Map.of("count", 0)));
        System.out.println(i18n.t("cart.items", Map.of("count", 3)));
        System.out.println(i18n.t("order.shipped", Map.of("id", 1042, "context", "express")));
        System.out.println(i18n.t("footer"));

        // One translator per request keeps the language out of shared state.
        I18next.FixedT de = i18n.getFixedT("de");
        System.out.println(de.t("welcome", Map.of("name", "Jonas")));
        System.out.println(de.t("cart.items", Map.of("count", 1)));
        System.out.println(de.t("footer")); // falls back to English

        I18next.FixedT ur = i18n.getFixedT("ur");
        System.out.println(ur.t("cart.items", Map.of("count", 2)) + " (" + i18n.dir("ur") + ")");
    }
}
