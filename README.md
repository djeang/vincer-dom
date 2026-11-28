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
- **No lock-in.** Two classes, `VDocument` and `VElement`, wrap their W3C counterparts. The W3C objects stay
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

Elements found by `children(..)`, `child(..)` and `xPath(..)` aren't part of a chain. They are typed
`VElement<Void>`, and their `__` is `null`. You can still chain *down* from them, as in
`el.add("x").text("..").__`, which returns `el`.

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
| `exists()`                       | `false`                                                        |
| `make()`                         | creates the element and its missing parents, then returns it |
| `text(..)`, `attr(..)`, `add(..)`, `remove()`... | `IllegalStateException`: call `make()` first   |

```java
String url = doc.root().get("distributionManagement/repository/url").text();    // null, no exception
VElement<Void> junit = doc.root().get("dependencies").child("dependency",
        dep -> "junit".equals(dep.get("artifactId").text()));                  // null if none matches
```

`get`, `child` and `children` all accept slash-separated paths, and match *direct* children only. `get` and `child`
both return the first matching element. They differ only when none exists: `get` returns a placeholder, `child`
returns `null`.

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

`xPath` takes optional `String.format` arguments, and returns only matching *elements*: attribute or text matches
are left out. On a `VDocument`, the expression starts from the document. On a `VElement`, relative expressions start
from that element, as in `build.xPath("plugins/plugin")`.

```java
List<VElement<Void>> testDeps = doc.xPath("/project/dependencies/dependency[scope='%s']", "test");
String artifactId = testDeps.get(0).get("artifactId").text();    // "junit"
```

`VXPath.compile(..)` compiles an expression once for reuse, without checked exceptions.

### API at a glance

| `VDocument`                                   | `VElement`                                                 |
|-----------------------------------------------|------------------------------------------------------------|
| `of(rootName)`, `of(namespaceUri, rootName)`, `of(w3cDocument)` | Navigate: `get(name)`, `child(name[, predicate])`, `children([name[, predicate]])`, `parent()`, `xPath(expression, args...)` |
| `parse(String \| InputStream \| Path [, builder])` | Add: `add(name)`, `add(name, index)`, `addFirst(name)`, `add(otherElement)`, `addSiblingBefore(name)`, `addSiblingAfter(name)`, `addComment(text)`, `addCData(data)` |
| `root()`, `bindNamespace(prefix, uri)`        | Remove: `remove()`, `removeChildren([name])` |
| `xPath(expression, args...)`, `secureDocumentBuilder(namespaceAware)` | Content: `text()`, `text(value)`, `tagName()`, `localName()`, `namespaceUri()` |
| `print(out \| writer)`, `printAsString()`, `save([path])`, `toString()` | Attributes: `attr(name)`, `attr(name, value)`, `attrs()`, `hasAttr(name)`, `removeAttr(name)` |
| `getW3cDocument()`                            | Other: `exists()`, `make()`, `apply(consumer)`, `getW3cElement()`, `__` |

`save()` without a path writes back to the file the document was parsed from. `print` and `printAsString` take an
optional `Consumer<Transformer>` to change the output settings, which default to UTF-8 with 4-space indentation.
A parsed document is re-indented consistently rather than having indentation stacked on its existing indentation. Set
`OutputKeys.INDENT` to `no` to keep the original formatting.
`add(otherElement)` moves an element within its document, or copies it from another document. In `add(name, index)`,
the index counts child elements only, ignoring texts and comments.

### Namespaces

By default, documents are parsed without namespace support, so XPath expressions like `/project/dependencies`
match even documents declaring a default namespace, such as a `pom.xml`.

To query namespaces, parse with `VDocument.secureDocumentBuilder(true)`, which keeps the protections of the default
parser. Then bind prefixes with `bindNamespace`; prefixes declared on the root element are bound automatically.
XPath has no syntax for the default namespace, so bind it to a prefix of your choice:

```java
VDocument doc = VDocument.parse(pomFile, VDocument.secureDocumentBuilder(true))
        .bindNamespace("pom", "http://maven.apache.org/POM/4.0.0");
List<VElement<Void>> deps = doc.xPath("/pom:project/pom:dependencies/pom:dependency");
doc.root().get("dependencies").add("dependency");    // created in the POM namespace
```

In a namespace-aware document:
- Unprefixed XPath names only match elements without namespace, as XPath 1.0 defines.
- New elements take the namespace in scope: the default one for `add("dependency")`, the bound one for
  `add("x:item")`. An unbound prefix throws an `IllegalArgumentException`.
- `attr("xsi:schemaLocation", ..)` creates the attribute in the namespace of its prefix, so XPath matches it.
  Unprefixed attributes have no namespace. `attr("xmlns:x", uri)` declares a namespace for elements added afterward.
- `get`, `child` and `children` still match names as written in the document, prefix included.
- `namespaceUri()` and `localName()` return an element's namespace and its name without prefix.

`VDocument.of(namespaceUri, "project")` creates a namespace-aware document whose root declares the namespace.

### Errors

All exceptions are unchecked:

| Exception              | Thrown when                                                                          |
|------------------------|--------------------------------------------------------------------------------------|
| `VDomException`        | XML can't be processed: malformed document, invalid XPath expression, or a parser, XPath or transformer failure. The JAXP exception is the cause. |
| `UncheckedIOException` | A file or stream can't be read or written.                                           |
| `IllegalStateException`| The API is misused: modifying a missing element without `make()`, adding a sibling to the root element, `save()` on a document not parsed from a file, or `bindNamespace` on a document that isn't namespace-aware. |
| `IllegalArgumentException` | A new element's or attribute's prefix isn't bound to a namespace, in a namespace-aware document. |

### Parsing untrusted XML

The `parse` methods don't load external entities or external DTDs, which protects against
[XXE attacks](https://owasp.org/www-community/vulnerabilities/XML_External_Entity_(XXE)_Processing). Internal
entities still work. To parse a trusted document that needs external entities, pass your own builder to
`parse(InputStream, DocumentBuilder)`, which uses it as is.

## Changes since 1.7.1

These changes are not released yet.

- **Behavior change**: the `parse` methods no longer load external entities or external DTDs (see
  [Parsing untrusted XML](#parsing-untrusted-xml)). Documents that need them must be parsed with
  `parse(InputStream, DocumentBuilder)`.
- **Behavior change**: `get(name)` on a missing element no longer creates elements as a side effect. Code relying on
  that, such as `root.get("missing").add("x")`, must now call `make()` first: `root.get("missing").make().add("x")`.
- `__` now returns the right element after `get("a/b")` and `add(otherElement)`.
- `__` is `null` on elements found by `children(..)`, `child(..)` and `xPath(..)`, as their `VElement<Void>` type
  says. Before, it held an element or the document, and reading it threw a `ClassCastException`.
- New `VDomException`, thrown when XML can't be processed. Before, parse and transformer failures threw a bare
  `RuntimeException`, and XPath failures threw an `IllegalStateException`. Code catching `RuntimeException` still
  works, but code catching `IllegalStateException` around `xPath(..)` or `VXPath.compile(..)` must catch
  `VDomException` instead.
- `VElement#xPath` is no longer deprecated, since it's the only way to run a relative query from an element. It
  now takes `String.format` arguments too.
- `child(..)` and `children(..)` accept slash-separated paths, as `get(..)` does.
- New `addSiblingBefore(name)` and `addSiblingAfter(name)`. `addSibling(name)` is deprecated, as its name doesn't say
  where the sibling goes (before). Adding a sibling to the root element throws an `IllegalStateException`.
- New `exists()`. `exist()` is deprecated.
- New `parse(String, DocumentBuilder)` and `parse(Path, DocumentBuilder)`, so a custom builder works with every
  source.
- New methods:
  - `attrs()` returns all attributes as a map, without namespace declarations (`xmlns`, `xmlns:*`), and
    `hasAttr(name)` tells whether one exists, even if empty.
  - `add(name, index)` and `addFirst(name)` insert a child element at a given position.
  - `removeChildren()` empties an element, and `removeChildren(name)` removes the child elements of that name.
  - `parent()` returns the parent element. Unlike `__`, it works on elements found by `children(..)` or `xPath(..)`.
  - `addComment(text)` and `addCData(data)` append a comment or a CDATA section.
  - `VDocument#print(Writer)`, and `VDocument#toString()`, which returns the XML.
- Namespace support, opt-in: see [Namespaces](#namespaces). Default parsing is unchanged.
- The jar declares `Automatic-Module-Name: com.github.djeang.vincerdom` for module-path users.
- No more raw types in the API:
  - `VElement.of(parent, element)` returns a `VElement<P>`.
  - `apply(..)` passes the element with its type, so `__` is usable inside the consumer.
  - The predicates of `child(..)` and `children(..)` accept supertypes, such as `Predicate<VElement<?>>`.
  - `VElement#xPath` returns a `List<VElement<Void>>`. Code that stores the result in a raw
    `List<VElement>` must change that declaration.
- `attr(name)` returns `null` for a missing attribute, instead of `""`.
- `remove()` works on the root element.
- `save(path)` closes the file it writes.
- Saving a parsed document no longer adds blank lines and extra indentation each time.
- `print` and `printAsString` write in the encoding set with `OutputKeys.ENCODING`. Before, the declaration said that
  encoding but the bytes were still UTF-8.
- `xPath(..)` ignores matches that aren't elements, instead of throwing.
- `VXPath` is thread-safe, and accepts expressions containing `%` when no arguments are given.

## Contributing

Bug reports and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) to build and test the project.

## License

[Apache License 2.0](LICENSE). Icon by [Stockio](https://www.stockio.com/free-icon/medical-icons-syringe).
