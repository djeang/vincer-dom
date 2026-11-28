[![Build](https://github.com/djeang/vincer-dom/actions/workflows/main.yml/badge.svg)](https://github.com/djeang/vincer-dom/actions/workflows/main.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.github.djeang/vincer-dom.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/com.github.djeang/vincer-dom)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)

# Vincer-Dom: a cure for DOM/XML manipulation &nbsp; <img src="media/syringe.svg" alt="" height="40"/>

Editing XML with the JDK's `org.w3c.dom` API is verbose. The Java code ends up looking nothing like the tree it
edits, and every lookup needs a null check.

Vincer-Dom is a thin wrapper over `org.w3c.dom` that fixes both problems:

- **Code shaped like the XML.** Thanks to the [Parent-Chaining pattern](https://github.com/djeang/parent-chaining/blob/master/readme.md),
  a whole edit fits in one chained statement, indented like the document itself.
- **No null checks.** Looking up a missing element returns a placeholder. Reading it returns `null` or an empty
  list, and `make()` creates it along with any missing parents.
- **No lock-in.** Only two classes, `VDocument` and `VElement`, wrap their W3C counterparts. The W3C objects stay
  reachable with `getW3cDocument()` and `getW3cElement()`.
- **No dependencies.** It runs on Java 8 or later.

```java
VDocument doc = VDocument.parse(Paths.get("pom.xml"))
    .root()
        .get("dependencies")
            .add("dependency")
                .add("groupId").text("com.github.djeang").__
                .add("artifactId").text("vincer-dom").__
                .add("version").text("1.7.1").__.__
            .apply(this::removeTestDependencies).__
        .get("distributionManagement")          // absent: returns a placeholder
            .get("repository")
                .get("id").make().text("my-repo").__   // make() creates it and its missing parents
                .get("url").make().text("https://repo.example.com").__.__.__.__;
doc.save();
```

```java
private void removeTestDependencies(VElement<?> dependencies) {
    dependencies.children("dependency").stream()
            .filter(dependency -> "test".equals(dependency.get("scope").text()))
            .forEach(VElement::remove);
}
```

This statement adds a dependency, removes the test-scoped ones, creates a `<distributionManagement>` section, and
saves the file in place.

## Installation

Maven:
```xml
<dependency>
    <groupId>com.github.djeang</groupId>
    <artifactId>vincer-dom</artifactId>
    <version>1.7.1</version>
</dependency>
```

Gradle:
```groovy
implementation 'com.github.djeang:vincer-dom:1.7.1'
```

JeKa, in `jeka.project.deps`:
```ini
[compile]
com.github.djeang:vincer-dom:1.7.1
```

## How it works

### Parent-chaining: `__` goes back up

Methods that go down the tree, `add(name)` and `get(name)`, return the child element. Methods that change the
current element, such as `text(..)`, `attr(..)` and `apply(..)`, return the element itself. The public field `__`
returns the parent, so a chain can climb back up and continue elsewhere in the tree.

The type parameter of `VElement<P>` records the parent's type. That way the compiler knows that `.__` on a root
element returns the `VDocument`.

> Tip: in IntelliJ, `Tab` and `Shift+Tab` shift selected lines right and left, which helps keep the indentation of
> a chain matching the tree.

### Missing elements

`get(name)` never returns `null` and never modifies the document. When the element doesn't exist, it returns a
placeholder:

| On a missing element             | Result                                                         |
|----------------------------------|----------------------------------------------------------------|
| `text()`, `attr(name)`, `tagName()` | `null`                                                      |
| `children(..)`, `xPath(..)`      | empty list                                                     |
| `get(name)`                      | another placeholder, so a lookup can go as deep as needed      |
| `exist()`                        | `false`                                                        |
| `make()`                         | creates the element and its missing parents, then returns it |
| `text(..)`, `attr(..)`, `add(..)`, `remove()`... | `IllegalStateException`: call `make()` first   |

```java
String url = doc.root().get("distributionManagement/repository/url").text();    // null, no exception
VElement<Void> junit = doc.root().get("dependencies").child("dependency",
        dep -> "junit".equals(dep.get("artifactId").text()));                  // null if none matches
```

`get` accepts slash-separated paths, and returns the first *direct* child with that name. Use `child(name)` instead
when you want `null` for a missing element.

## Usage

### Read

```java
VDocument doc = VDocument.parse(pomFile);
for (VElement<Void> dep : doc.root().get("dependencies").children("dependency")) {
    lines.add(dep.get("groupId").text() + ":" + dep.get("artifactId").text() + ":" + dep.get("version").text());
}
```
On a POM declaring `junit` with a version and `slf4j-api` without one, this gives:
```
junit:junit:3.8.1
org.slf4j:slf4j-api:null
```

### Create

```java
String xml = VDocument.of("accounts")
    .root()
        .add("account").attr("id", "1")
            .add("owner").text("Jane Doe").__.__
        .add("account").attr("id", "2").__.__
    .printAsString();
```
```xml
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<accounts>
    <account id="1">
        <owner>Jane Doe</owner>
    </account>
    <account id="2"/>
</accounts>
```

### Query with XPath

`VDocument#xPath` takes optional `String.format` arguments, and returns only matching *elements*: attribute or text
matches are left out.

```java
List<VElement<Void>> testDeps = doc.xPath("/project/dependencies/dependency[scope='%s']", "test");
String artifactId = testDeps.get(0).get("artifactId").text();    // "junit"
```

`VXPath.compile(..)` compiles an expression once for reuse, without checked exceptions.

### API at a glance

| `VDocument`                                   | `VElement`                                                 |
|-----------------------------------------------|------------------------------------------------------------|
| `of(rootName)`, `of(w3cDocument)`             | `get(name)`, `child(name[, predicate])`, `children([name[, predicate]])` |
| `parse(String \| InputStream \| Path)`         | `add(name)`, `add(otherElement)`, `addSibling(name)`, `remove()` |
| `root()`                                      | `text()`, `text(value)`, `attr(name)`, `attr(name, value)`, `removeAttr(name)` |
| `xPath(expression, args...)`                  | `exist()`, `make()`, `apply(consumer)`, `tagName()`        |
| `print(out)`, `printAsString()`, `save([path])` | `getW3cElement()`, `__`                                  |

`save()` without a path writes back to the file the document was parsed from. `print` and `printAsString` take an
optional `Consumer<Transformer>` to change the output settings, which default to UTF-8 with 4-space indentation.
`add(otherElement)` moves an element within its document, or copies it from another document.

## Changes since 1.7.1

These changes are not released yet.

- **Behavior change**: `get(name)` on a missing element no longer creates elements as a side effect. Code relying on
  that, such as `root.get("missing").add("x")`, must now call `make()` first: `root.get("missing").make().add("x")`.
- `__` now returns the right element after `get("a/b")` and `add(otherElement)`.
- `attr(name)` returns `null` for a missing attribute, instead of `""`.
- `remove()` works on the root element.
- `save(path)` closes the file it writes.
- `xPath(..)` ignores matches that aren't elements, instead of throwing.
- `VXPath` is thread-safe, and accepts expressions containing `%` when no arguments are given.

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

Test dependencies are declared in [jeka.project.deps](jeka.project.deps).

## Release

Create a release on the project's GitHub page. The [GitHub action](.github/workflows/main.yml) runs
`./jeka build centralportal: publish` on each push. It only publishes tagged commits: an untagged commit gets a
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

## Roadmap

- Namespace support

## License

[Apache License 2.0](LICENSE). Icon by [Stockio](https://www.stockio.com/free-icon/medical-icons-syringe).
