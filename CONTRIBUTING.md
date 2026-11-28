# Contributing to Vincer-Dom

Bug reports and pull requests are welcome. Please open an [issue](https://github.com/djeang/vincer-dom/issues)
before starting on a large change.

Vincer-Dom must stay free of runtime dependencies and compatible with Java 8.

## Build

Vincer-Dom is built with [JeKa](https://jeka-dev.github.io/jeka/). The `./jeka` script downloads JeKa and the JDKs
it needs, so there is nothing to install.

```shell
./jeka project: test pack                                   # run the tests, create the jars in jeka-output/
./jeka project: test.includePatterns='.*VElementTest' test  # run one test class
./jeka maven: publishLocal                                  # check the published artifacts and POM
```

Coverage report, in `jeka-output/jacoco/`:
```shell
./jeka -cp=dev.jeka:jacoco-plugin jacoco: project: javaVersion=21 test.fork=true test
```
The JaCoCo plugin needs tests running in a separate JVM, which JeKa can't do on a Java 8 target. This command raises
the target to Java 21 for that run only.

IDE setup, if you don't use the [JeKa plugin for IntelliJ](https://plugins.jetbrains.com/plugin/13489-jeka):
`./jeka intellij: iml` for IntelliJ, or `./jeka eclipse: files` for Eclipse.

[jeka.properties](jeka.properties) holds the whole configuration:
- `jeka.java.version` is the JDK running JeKa, while `@project.javaVersion=8` is the library's target. JeKa compiles
  with a JDK 8, which it downloads. On platforms with no JDK 8 (such as macOS on Apple silicon), it compiles with its
  own JDK and `--release 8`. Either way, the classes are Java 8.
- `@project.test.fork=false`: tests run in the JeKa JVM, as JeKa can't fork them on Java 8.
- `@project.layout.style=SIMPLE`: sources in `src`, tests in `test`, and resources next to the sources.
- `@project.gitVersioning.enable=true`: the version comes from the Git tag, or is a SNAPSHOT.
- `jeka.classpath=dev.jeka:centralportal-plugin` and `@maven.pub.metadata.*`: the Maven Central publication.
- `@moduleName=on`: activates [ModuleNameKBean](jeka-src/ModuleNameKBean.java), which adds an `Automatic-Module-Name`
  to the jar manifest. The library targets Java 8, so it can't have a `module-info`.

Test dependencies are declared in [jeka.project.deps](jeka.project.deps).

### Testing on Java 8

JeKa runs the tests in its own JVM, on Java 25, while the library targets Java 8. XML parsing, XPath and output
behave differently between JDKs, so CI also runs the compiled tests on Java 8 (the `test-java-8` job of the
[workflow](.github/workflows/main.yml)). To do the same locally, with a JDK 8 and the JUnit console launcher:
```shell
./jeka project: test
java -jar junit-platform-console-standalone-1.14.4.jar execute --fail-if-no-tests \
  --class-path jeka-output/classes:jeka-output/test-classes --scan-class-path
```
Keep the launcher version in line with the JUnit BOM of `jeka.project.deps`, in the workflow as well.

## Release (maintainers)

Create a release on the project's GitHub page. The [GitHub action](.github/workflows/main.yml) runs
`./jeka build centralportal: publish` on each push, once the tests pass on Java 8. It only publishes tagged commits: an untagged commit gets a
SNAPSHOT version, which the plugin skips.

The action reads the credentials from repository secrets:
```yaml
env:
    JEKA_CENTRAL_PORTAL_USERNAME: ${{ secrets.CENTRAL_PORTAL_USERNAME }}
    JEKA_CENTRAL_PORTAL_PASSWORD: ${{ secrets.CENTRAL_PORTAL_PASSWORD }}
    JEKA_CENTRAL_PORTAL_SIGN_KEY: ${{ secrets.GPG_SECRET_KEY }}
    JEKA_CENTRAL_PORTAL_SIGN_KEY_PASSPHRASE: ${{ secrets.GPG_PASSPHRASE }}
```
`GPG_SECRET_KEY` holds the output of `gpg --export-secret-key --armor my-key-name`.

Learn more: [maven KBean](https://jeka-dev.github.io/jeka/reference/kbeans-maven/),
[git KBean](https://jeka-dev.github.io/jeka/reference/kbeans-git/),
[project KBean](https://jeka-dev.github.io/jeka/reference/kbeans-project/).

## Keeping the README accurate

Every code sample in [README.md](README.md) is copied word for word from
[ReadmeExamplesTest](test/com/github/djeang/vincerdom/ReadmeExamplesTest.java), between
`// README: begin <name>` and `// README: end <name>` markers, and the test asserts its output. When you change a
sample or the API, update both.

Changes that are not released yet go in the README's "Changes since <last version>" section.
