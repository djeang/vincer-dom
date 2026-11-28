# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Vincer-Dom is a small, dependency-free Java library (published as `com.github.djeang:vincer-dom` on Maven Central) that wraps `org.w3c.dom` with a fluent API based on the [Parent-Chaining pattern](https://github.com/djeang/parent-chaining/blob/master/readme.md). The library targets **Java 8** and must stay free of runtime dependencies. Test-only dependencies (JUnit 5) are in `jeka.project.deps`.

## Build commands

The build uses [JeKa](https://jeka-dev.github.io/jeka/). The `./jeka` wrapper downloads JeKa and the JDKs it needs, so nothing needs to be installed.

```shell
./jeka project: test pack                                   # compile, run tests, build jars into jeka-output/
./jeka project: test.includePatterns='.*VElementTest' test  # run a single test class (regex on class name)
./jeka maven: publishLocal                                  # publish locally to inspect artifacts / POM
./jeka build                                                # full build, as run by CI
./jeka intellij: iml                                        # regenerate IntelliJ module files
```

All build configuration lives in `jeka.properties`:
- `jeka.java.version` is the JDK running JeKa; `@project.javaVersion=8` is the library target. JeKa compiles with a JDK 8, or with `--release 8` where none exists (e.g. macOS on Apple silicon).
- `@project.test.fork=false`: tests run inside the JeKa JVM.
- `@project.layout.style=SIMPLE` with `mixSourcesAndResources=true`: sources in `src/`, tests in `test/`, and resources (e.g. `test/.../sample-pom.xml`) sit next to the Java files.
- `@project.gitVersioning.enable=true`: the version comes from the Git tag, otherwise it is a SNAPSHOT.
- `@moduleName=on` activates `jeka-src/ModuleNameKBean.java`, which adds `Automatic-Module-Name` to the jar manifest through `project.pack.manifestCustomizer` (`getManifest()` returns a fresh copy, so changes to it are lost). `jeka-src/Script.java` and `key.txt` are local, gitignored files: CI only sees `ModuleNameKBean`.

Tests that pass in JeKa only prove Java 25: JeKa runs them in its own JVM, and the JDK's XML parser, XPath and transformer behave differently on 8. CI's `test-java-8` job reruns the compiled tests on Java 8 with the JUnit console launcher (command in CONTRIBUTING.md); do the same, or use IntelliJ's "All in vincer-dom" run configuration (module JDK 8), after changing XML handling.

## Release

CI (`.github/workflows/main.yml`) runs `./jeka build centralportal: publish` on every push. It only actually publishes when the commit is tagged (SNAPSHOTs are skipped), so a release = creating a GitHub release/tag. Credentials come from GitHub secrets via `JEKA_CENTRAL_PORTAL_*` env vars.

`jeka-src/Script.java` and `jeka-src/key.txt` are gitignored, local-only files holding publishing credentials and a signing key. Never commit them, copy their contents elsewhere, or reproduce their values.

The top-level `workflows/` directory is untracked and not used by CI (it looks copied from the JeKa project itself); the real workflow is under `.github/`.

## Architecture

The whole API is four classes in `com.github.djeang.vincerdom`:

- **`VDocument`** wraps `org.w3c.dom.Document`: factories (`of`, `parse` from String/InputStream/Path), `root()`, printing/saving (with an optional `Transformer` configurer), and `xPath(...)`. A document parsed from a `Path` remembers it, so `save()` with no path writes back to it.
- **`VElement<P>`** wraps `org.w3c.dom.Element`. The type parameter `P` is the parent in the fluent chain, and the public final field `__` returns to it. This is how a single chained statement can mirror the XML tree (`.add("x").text("..").__`). Methods that go down the tree (`add`, `get`) return `VElement<VElement<P>>`. Methods that act on the current element return `VElement<P>`. Elements obtained by `children()`, `child()` or `xPath()` are `VElement<Void>`, because they are not part of a chain.
- **`VXPath`** compiles XPath expressions, with `String.format`-style arguments.
- **`VDomException`** is thrown for any XML processing failure (parse, XPath, transformer). I/O failures throw `UncheckedIOException`; API misuse (writing to a missing element, sibling of the root, `save()` without a source file) throws `IllegalStateException`. Keep that split when adding code.

Important semantics in `VElement`:
- **Proxy elements**: `get(name)` never returns null and never modifies the document. If the child is missing, it returns a `VElement` with no underlying w3c element, backed by a private `ElementProxy` (parent + name). Read methods (`text()`, `tagName()`, `children()`) return null or empty on such an element. Write methods (`text(String)`, `attr(String,String)`, `add`, `remove`, `apply`…) throw `IllegalStateException` until `make()` is called. `make()` creates the element and any missing ancestors, reusing an element that another proxy created in the meantime.
- `get("a/b/c")` takes slash-separated paths and resolves them one segment at a time. The result is re-parented so that `__` returns the calling element, not the intermediate one.
- `get`, `child` and `children` all accept slash paths and match direct children only. `child` returns `null` when there is no match; `get` returns a placeholder.
- `add(VElement)` moves the source within the same document, or copies it (`importNode`) from another document. The result's `__` is always the calling element.
- `xPath(...)` ignores matching nodes that are not elements (attributes, texts).
- `VElement#xPath` evaluates relative to the element; `VDocument#xPath` from the document.
- The `parse` methods without a `DocumentBuilder` argument use a hardened builder (no external entities or DTDs). The overloads taking a builder use it as is.
- Namespaces are opt-in: default parsing is not namespace-aware, so unprefixed XPath keeps matching documents with a default namespace (real POMs). `VDocument.secureDocumentBuilder(true)` gives a namespace-aware hardened builder. "Namespace-aware" is detected per document by `root.getLocalName() != null` (DOM level 1 nodes have none); `VElement#createElement` uses it to create elements with `createElementNS` in the namespace in scope, or plain `createElement` otherwise. Prefix bindings for XPath live in the W3C document's user data (`VDocument#bindNamespace`), so `VElement#xPath` finds them through the owner document.
- `VXPath`: never set a `NamespaceContext` on a reused `XPath` instance. The JDK keeps resolving the old prefixes even after `reset()`; namespaced compilations use a fresh `XPath`.
- Deprecated aliases kept for compatibility: `exist()` (use `exists()`), `addSibling()` (use `addSiblingBefore()`).

Coverage: the JaCoCo plugin only instruments forked tests, and JeKa refuses to fork tests on a Java 8 target. Override the target to 21 for the coverage run only (report in `jeka-output/jacoco/`):
```shell
./jeka -cp=dev.jeka:jacoco-plugin jacoco: project: javaVersion=21 test.fork=true test
```

`README.md` is for library users; build, coverage and release instructions for contributors live in `CONTRIBUTING.md`. Every code sample in `README.md` is copied verbatim from `ReadmeExamplesTest`, between `// README: begin <name>` / `end` markers, with its output asserted. When changing the README or the API, update both. Unreleased changes go in the README's "Changes since <last tag>" section.
