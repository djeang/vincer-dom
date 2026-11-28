package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Relative xPath, paths in child/children, siblings, exists(), exceptions and parse overloads.
 */
class ApiConsistencyTest {

    private static final String POM =
            "<project>" +
            "<build><plugins>" +
            "<plugin><artifactId>compiler</artifactId><version>3</version></plugin>" +
            "<plugin><artifactId>jar</artifactId></plugin>" +
            "</plugins></build>" +
            "</project>";

    @TempDir
    Path tempDir;

    // ------------------------------------------------------------------ 6. relative xPath

    @Test
    void xPath_isRelativeToElement() {
        VElement<VElement<VDocument>> build = VDocument.parse(POM).root().get("build");
        List<VElement<Void>> plugins = build.xPath("plugins/plugin");
        assertEquals(2, plugins.size());
        assertTrue(build.xPath("plugin").isEmpty(), "plugin is not a direct child of build");
    }

    @Test
    void xPath_withFormatArguments() {
        VElement<VDocument> root = VDocument.parse(POM).root();
        List<VElement<Void>> jar = root.xPath("build/plugins/plugin[artifactId='%s']", "jar");
        assertEquals(1, jar.size());
        assertNull(jar.get(0).get("version").text());
    }

    @Test
    void xPath_percentWithoutArguments_isNotFormatted() {
        VElement<VDocument> root = VDocument.parse("<r><a>50%</a></r>").root();
        assertEquals(1, root.xPath("a[text()='50%']").size());
    }

    // ------------------------------------------------------------------ 7. paths in child / children

    @Test
    void children_acceptPath() {
        VElement<VDocument> root = VDocument.parse(POM).root();
        assertEquals(2, root.children("build/plugins/plugin").size());
        assertEquals(1, root.children("build/plugins/plugin", p -> p.get("version").exists()).size());
        assertTrue(root.children("build/missing/plugin").isEmpty());
    }

    @Test
    void child_acceptsPath() {
        VElement<VDocument> root = VDocument.parse(POM).root();
        assertEquals("compiler", root.child("build/plugins/plugin").get("artifactId").text());
        assertEquals("jar", root.child("build/plugins/plugin",
                p -> "jar".equals(p.get("artifactId").text())).get("artifactId").text());
        assertNull(root.child("build/missing/plugin"));
    }

    @Test
    void childAndGet_agreeOnExistingElements() {
        VElement<VDocument> root = VDocument.parse(POM).root();
        assertSame(root.get("build/plugins/plugin").getW3cElement(),
                root.child("build/plugins/plugin").getW3cElement());
        assertNull(root.child("missing"));
        assertNotNull(root.get("missing"));
    }

    @Test
    void pathLookups_doNotModifyDocument() {
        VDocument doc = VDocument.parse("<r/>");
        doc.root().children("a/b/c");
        doc.root().child("a/b");
        assertTrue(doc.root().children().isEmpty());
    }

    // ------------------------------------------------------------------ 8. siblings

    @Test
    void addSiblingAfter_insertsAfter() {
        VDocument doc = VDocument.parse("<r><a/><c/></r>");
        VElement<VDocument> root = doc.root();
        VElement<VElement<VDocument>> b = root.get("a").addSiblingAfter("b");
        assertSame(root, b.__);
        assertEquals("<r><a/><b/><c/></r>", compact(doc));
    }

    @Test
    void addSiblingAfter_lastChild_appends() {
        VDocument doc = VDocument.parse("<r><a/></r>");
        doc.root().get("a").addSiblingAfter("b").addSiblingAfter("c");
        assertEquals("<r><a/><b/><c/></r>", compact(doc));
    }

    @Test
    void addSiblingBefore_chainsBackToParent() {
        VDocument doc = VDocument.parse("<r><b/></r>");
        VDocument back = doc.root().get("b").addSiblingBefore("a").text("1").__.__;
        assertSame(doc, back);
        assertEquals("<r><a>1</a><b/></r>", compact(doc));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedAddSibling_insertsBefore() {
        VDocument doc = VDocument.parse("<r><b/></r>");
        doc.root().get("b").addSibling("a");
        assertEquals("<r><a/><b/></r>", compact(doc));
    }

    @Test
    void siblings_ofRootElement_throwIllegalState() {
        VElement<VDocument> root = VDocument.parse("<r/>").root();
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> root.addSiblingAfter("x"));
        assertTrue(e.getMessage().contains("no parent element"), e.getMessage());
        assertThrows(IllegalStateException.class, () -> root.addSiblingBefore("x"));
    }

    @Test
    void siblings_ofMissingElement_throwIllegalState() {
        VElement<?> missing = VDocument.parse("<r/>").root().get("missing");
        assertThrows(IllegalStateException.class, () -> missing.addSiblingAfter("x"));
        assertThrows(IllegalStateException.class, () -> missing.addSiblingBefore("x"));
    }

    // ------------------------------------------------------------------ 9. exists

    @Test
    @SuppressWarnings("deprecation")
    void exists_andDeprecatedExist_agree() {
        VElement<VDocument> root = VDocument.parse("<r><a/></r>").root();
        assertTrue(root.get("a").exists());
        assertTrue(root.get("a").exist());
        assertFalse(root.get("b").exists());
        assertFalse(root.get("b").exist());
    }

    // ------------------------------------------------------------------ 11. exceptions

    @Test
    void xmlProcessingFailures_throwVDomException() {
        VDomException parse = assertThrows(VDomException.class, () -> VDocument.parse("<r>"));
        assertNotNull(parse.getCause());
        assertThrows(VDomException.class, () -> VXPath.compile("/r["));
        assertThrows(VDomException.class, () -> VDocument.parse("<r/>").xPath("count(/r)"));
        assertThrows(VDomException.class, () -> VDocument.parse("<r/>").root().xPath("/r["));
    }

    @Test
    void vDomException_isARuntimeException() {
        // code catching RuntimeException around parse() keeps working
        assertThrows(RuntimeException.class, () -> VDocument.parse("<r>"));
    }

    // ------------------------------------------------------------------ 12. parse overloads

    @Test
    void parseString_withBuilder() throws Exception {
        VDocument doc = VDocument.parse("<r><a>1</a></r>", DocumentBuilderFactory.newInstance().newDocumentBuilder());
        assertEquals("1", doc.root().get("a").text());
    }

    @Test
    void parsePath_withBuilder_canBeSavedBack() throws Exception {
        Path file = tempDir.resolve("in.xml");
        Files.write(file, "<r><a>1</a></r>".getBytes(StandardCharsets.UTF_8));
        VDocument doc = VDocument.parse(file, DocumentBuilderFactory.newInstance().newDocumentBuilder());
        doc.root().get("a").text("2");
        doc.save();
        assertEquals("2", VDocument.parse(file).root().get("a").text());
    }

    @Test
    void parsePath_withBuilder_errors() throws Exception {
        Path bad = tempDir.resolve("bad.xml");
        Files.write(bad, "<r>".getBytes(StandardCharsets.UTF_8));
        javax.xml.parsers.DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        builder.setErrorHandler(null);
        assertThrows(VDomException.class, () -> VDocument.parse(bad, builder));
        assertThrows(UncheckedIOException.class, () -> VDocument.parse(tempDir.resolve("nope.xml"), builder));
    }

    @Test
    void parsePath_withBuilder_canOptIntoExternalEntities() throws IOException, Exception {
        Path secret = tempDir.resolve("value.txt");
        Files.write(secret, "VALUE".getBytes(StandardCharsets.UTF_8));
        Path file = tempDir.resolve("trusted.xml");
        Files.write(file, ("<!DOCTYPE r [<!ENTITY x SYSTEM \"" + secret.toUri() + "\">]><r>&x;</r>")
                .getBytes(StandardCharsets.UTF_8));
        assertEquals("VALUE", VDocument.parse(file, DocumentBuilderFactory.newInstance().newDocumentBuilder())
                .root().text());
        assertNotEquals("VALUE", VDocument.parse(file).root().text());
    }

    private static String compact(VDocument doc) {
        return doc.printAsString(t -> {
            t.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "no");
            t.setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "yes");
        });
    }
}
