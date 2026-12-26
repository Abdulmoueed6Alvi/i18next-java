# i18next for Java

A Java port of [i18next](https://www.i18next.com), the JavaScript translation library. It reads the same
JSON translation files your React, Vue or Node app uses and gives the same answers as i18next 27.2.15:
keys and namespaces, fallback languages, CLDR plurals (`_one`, `_few`, `_ordinal_two`, ...), context,
`{{interpolation}}`, `$t()` nesting, formats and post-processors.

Spring, Quarkus, Micronaut and Ktor backends that share translations with an i18next frontend had no
library that reads today's i18next format; the only JVM port, i18next-android, dates from 2015 and the
old format. This one is plain Java 11 with no dependencies, so it works from Kotlin and other JVM
languages too.

Every behaviour is checked against i18next itself: the tests run hand-written and random scenarios through
i18next in Node and through this library and compare every answer (about 380,000 calls), and the plural
rules are checked against `Intl.PluralRules` for every CLDR locale.

## Install

From [JitPack](https://jitpack.io/#Abdulmoueed6Alvi/i18next-java) (no account needed). Maven:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.Abdulmoueed6Alvi</groupId>
  <artifactId>i18next-java</artifactId>
  <version>v0.1.2</version>
</dependency>
```

Gradle: add `maven { url = uri("https://jitpack.io") }` to `repositories`, then
`implementation("com.github.Abdulmoueed6Alvi:i18next-java:v0.1.2")`.

Maven Central (`io.github.abdulmoueed6alvi:i18next`) is planned.

Java 11 or newer.

## Quick start

```java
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
```

```text
Hallo Ada!
Du hast 1 Nachricht
Du hast 5 Nachrichten
Sign up
Hello &lt;b&gt;Ada&lt;/b&gt;!
```

`t` returns a `String`. `translate` returns what i18next returns: usually a `String`, a `Map` or `List`
with `returnObjects`, or a `Details` with `returnDetails`. Options are a `Map<String, ?>` with the same names
as in i18next's documentation; Java numbers of any type work as values and counts.

## Plurals, context and fixed translators

```java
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
```

```text
1 файл
3 файла
5 файлов
21 файл
A girlfriend
22nd place
```

`getFixedT(lng, ns, keyPrefix)` binds a language, a namespace and a key prefix, so a request handler can
keep its own language without changing the shared instance.

## Nesting and formats

```java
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
```

```text
Thanks for shopping with Example Store
ADA, your order is ready
```

i18next's built-in formats (`number`, `currency`, `datetime`, `relativetime`, `list`) use JavaScript's
`Intl` API. Register the formats you use with `addFormatter` (for example with `java.text.NumberFormat`), or
with `addCachedFormatter` when making the formatter is costly.

## Loading translation files

```java
I18next i18n = new I18next(Map.of("lng", "de", "fallbackLng", "en"));
// examples/locales/<lng>/<ns>.json, the layout of public/locales in a web app
i18n.loadDirectory(Path.of("examples", "locales"), null);
System.out.println(i18n.t("cart.items", Map.of("count", 2)));
```

```text
2 Artikel im Warenkorb
```

The pattern (second argument, `null` for the default `"{{lng}}/{{ns}}.json"`) can also be
`"{{lng}}.json"` (one namespace) or `"{{ns}}/{{lng}}.json"`. `I18next.readDirectory` returns the resources
without making an instance, and `Json.parse` reads JSON text with its key order kept. See
[examples/SharedLocales.java](examples/SharedLocales.java) for a full program
(`mvn -q compile && java -cp target/classes examples/SharedLocales.java`).

## Plural rules on their own

```java
System.out.println(PluralRules.select("ar", 11, "cardinal"));
System.out.println(PluralRules.categories("pl", "cardinal"));
```

```text
many
[one, few, many, other]
```

The rules are CLDR 48, picked the way Node's `Intl.PluralRules` picks them, including its locale fallbacks.
`LocaleTags.canonicalize` is `Intl.getCanonicalLocales`.

## What is supported

- `t` / `translate`, `exists`, `changeLanguage`, `getFixedT`, `dir`, `cloneInstance` (shared or forked store),
  events (`on`, `off`, `once`: `languageChanged`, `added`, `removed`, `missingKey`, `initialized`).
- Resources: `addResource`, `addResources`, `addResourceBundle` (deep merge, overwrite), `removeResourceBundle`,
  `getResource`, `hasResourceBundle`, `getResourceBundle`, `loadDirectory`.
- Options: `lng`, `fallbackLng` (string, list, per-language map or a `FallbackFunction`), `supportedLngs`,
  `nonExplicitSupportedLngs`, `load`, `lowerCaseLng`, `cleanCode`, `ns`, `defaultNS`, `fallbackNS`,
  `keySeparator`, `nsSeparator`, `pluralSeparator`, `contextSeparator`, `returnNull`, `returnEmptyString`,
  `returnObjects`, `returnDetails`, `joinArrays`, `postProcess`, `saveMissing` with `missingKeyHandler`,
  `parseMissingKeyHandler`, `missingInterpolationHandler`, `returnedObjectHandler`,
  `appendNamespaceToMissingKey`, cimode, `logger` and `debug`, and the `interpolation` options (`escapeValue`,
  `escape`, `prefix`, `suffix`, `unescapePrefix`, `nestingPrefix`, `nestingSuffix`, `skipOnVariables`,
  `defaultVariables`, `alwaysFormat`, `maxReplaces`).
- Function options take the interfaces `FallbackFunction`, `MissingKeyHandler`, `ParseMissingKeyHandler`,
  `MissingInterpolationHandler`, `ReturnedObjectHandler`, `EscapeFunction`, `FormatFunction`, `PostProcessor`
  and `LogFunction`; a lambda in a `Map.of(...)` needs a cast to one of them.

## Differences from i18next

- There are no backends, language detectors or `i18nFormat` plugins: add translations with the resource
  methods or `loadDirectory`. Everything is synchronous.
- Selector functions as keys (`t($ => $.a.b)`) are not supported; use string keys.
- Values follow JavaScript: objects are `LinkedHashMap`, arrays `ArrayList`, numbers `Double`, and a missing
  value is `Undefined.INSTANCE` (distinct from `null`).
- `dir` uses i18next's list of right-to-left languages, not ICU's text direction data.
- `LocaleTags.canonicalize` applies the common language and region aliases; a few dozen rare composite
  aliases (about 1.5% of the tags in the test) are not applied.
- `$t()` nesting deeper than 100 levels throws a `NestingException` (i18next runs out of stack).
- An instance is not safe for several threads while you change it. `t` keeps small caches, so give each
  thread its own instance (`cloneInstance` shares the translations) or guard it with a lock.

## Tests

```sh
mvn test
```

The compatibility tests need Node 22 and i18next: `cd src/test/js && npm install`. Without them those tests
are skipped (set `I18NEXT_REQUIRE_JS=1` to make them fail instead). `I18NEXT_SEEDS=1-50` runs more random
scenarios. `node src/test/js/generate_plural_data.mjs` regenerates the plural data from CLDR.

## License

MIT. This project is a port of i18next (MIT, Copyright (c) 2011-present i18next) and is not affiliated with
or endorsed by the i18next project. The bundled `plurals.json` holds CLDR data under the Unicode License v3;
see [NOTICE](NOTICE).
