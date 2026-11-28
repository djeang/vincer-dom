package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.transform.OutputKeys;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Namespace support: opt-in namespace-aware parsing, prefix bindings for XPath, element creation in namespaces.
 */
class NamespaceTest {

    private static final String POM_NS = "http://maven.apache.org/POM/4.0.0";

    private static final String POM =
            "<project xmlns=\"" + POM_NS + "\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            "<dependencies>" +
            "<dependency><artifactId>junit</artifactId><scope>test</scope></dependency>" +
            "<dependency><artifactId>slf4j</artifactId></dependency>" +
            "</dependencies>" +
            "</project>";

    private static final String PREFIXED =
            "<r xmlns:x=\"urn:x\" xmlns:y=\"urn:y\"><x:a><x:b>1</x:b></x:a><y:a>2</y:a><c/></r>";

    @TempDir
    Path tempDir;

    private static VDocument nsParse(String xml) {
        return VDocument.parse(xml, VDocument.secureDocumentBuilder(true));
    }

    private static String compact(VDocument doc) {
        return doc.printAsString(t -> {
            t.setOutputProperty(OutputKeys.INDENT, "no");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        });
    }

    // ------------------------------------------------------------------ default parsing is unchanged

    @Test
    void defaultParsing_unprefixedXPath_stillMatchesNamespacedDocument() {
        VDocument doc = VDocument.parse(POM);
        assertEquals(2, doc.xPath("/project/dependencies/dependency").size());
        assertNull(doc.root().namespaceUri(), "not namespace-aware: no namespace URI");
    }

    @Test
    void defaultParsing_addedElements_serializeWithoutNamespaceDeclaration() {
        VDocument doc = VDocument.parse(POM);
        doc.root().get("dependencies").add("dependency").add("artifactId").text("new");
        String xml = compact(doc);
        assertTrue(xml.contains("<dependency><artifactId>new</artifactId></dependency>"), xml);
        assertFalse(xml.contains("xmlns=\"\""), xml);
    }

    @Test
    void bindNamespace_onNonNamespaceAwareDocument_throwsIllegalState() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> VDocument.parse(POM).bindNamespace("pom", POM_NS));
        assertTrue(e.getMessage().contains("secureDocumentBuilder(true)"), e.getMessage());
    }

    // ------------------------------------------------------------------ namespace-aware parsing

    @Test
    void namespaceAware_nameLookups_workAsBefore() {
        VElement<VDocument> root = nsParse(POM).root();
        assertEquals(2, root.children("dependencies/dependency").size());
        assertEquals("junit", root.get("dependencies/dependency/artifactId").text());
        assertEquals("slf4j", root.child("dependencies").children("dependency").get(1).get("artifactId").text());
        assertEquals(POM_NS, root.namespaceUri());
        assertEquals(POM_NS, root.get("dependencies").namespaceUri());
    }

    @Test
    void namespaceAware_xPath_withBoundPrefix() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        List<VElement<Void>> deps = doc.xPath("/pom:project/pom:dependencies/pom:dependency");
        assertEquals(2, deps.size());
        assertEquals(1, doc.xPath("//pom:dependency[pom:scope='%s']", "test").size());
        assertTrue(doc.xPath("/project/dependencies/dependency").isEmpty(),
                "unprefixed XPath names have no namespace");
    }

    @Test
    void namespaceAware_relativeXPath_onElement() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        VElement<VElement<VDocument>> deps = doc.root().get("dependencies");
        assertEquals(2, deps.xPath("pom:dependency").size());
        assertEquals("slf4j", deps.xPath("pom:dependency[2]/pom:artifactId").get(0).text());
    }

    @Test
    void namespaceAware_rootDeclaredPrefixes_areBoundAutomatically() {
        VDocument doc = nsParse(PREFIXED);
        assertEquals("1", doc.xPath("/r/x:a/x:b").get(0).text());
        assertEquals("2", doc.xPath("/r/y:a").get(0).text());
        assertEquals(1, doc.root().xPath("x:a").size());
    }

    @Test
    void namespaceAware_explicitBinding_overridesRootPrefix() {
        VDocument doc = nsParse(PREFIXED).bindNamespace("x", "urn:y");
        assertEquals("2", doc.xPath("/r/x:a").get(0).text());
    }

    @Test
    void namespaceAware_unboundPrefix_throwsVDomException() {
        VDocument doc = nsParse(POM);
        assertThrows(VDomException.class, () -> doc.xPath("/nope:project"));
    }

    @Test
    void namespaceAware_parsePath() throws IOException {
        Path file = tempDir.resolve("pom.xml");
        Files.write(file, POM.getBytes(StandardCharsets.UTF_8));
        VDocument doc = VDocument.parse(file, VDocument.secureDocumentBuilder(true)).bindNamespace("pom", POM_NS);
        assertEquals(2, doc.xPath("//pom:dependency").size());
    }

    @Test
    void secureDocumentBuilder_namespaceAware_isStillSecure() throws IOException {
        Path secret = tempDir.resolve("secret.txt");
        Files.write(secret, "SECRET".getBytes(StandardCharsets.UTF_8));
        String xxe = "<!DOCTYPE r [<!ENTITY x SYSTEM \"" + secret.toUri() + "\">]><r>&x;</r>";
        String text = nsParse(xxe).root().text();
        assertFalse(text != null && text.contains("SECRET"), text);
    }

    // ------------------------------------------------------------------ creating elements

    @Test
    void add_inDefaultNamespace_inheritsIt() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        VElement<?> added = doc.root().get("dependencies").add("dependency").add("artifactId").text("new").__;
        assertEquals(POM_NS, added.namespaceUri());
        assertEquals(3, doc.xPath("//pom:dependency").size(), "found without re-parsing");

        String xml = compact(doc);
        assertTrue(xml.contains("<dependency><artifactId>new</artifactId></dependency>"), xml);
        assertFalse(xml.contains("xmlns=\"\""), xml);
        assertEquals(3, VDocument.parse(xml, VDocument.secureDocumentBuilder(true))
                .bindNamespace("pom", POM_NS).xPath("//pom:dependency").size());
    }

    @Test
    void make_inNamespacedDocument_createsNamespacedElements() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        doc.root().get("build/plugins").make().add("plugin");
        assertEquals(1, doc.xPath("/pom:project/pom:build/pom:plugins/pom:plugin").size());
    }

    @Test
    void siblingsAndPositionalInsertion_inheritNamespace() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        VElement<?> deps = doc.root().get("dependencies");
        deps.get("dependency").addSiblingAfter("dependency");
        deps.addFirst("dependency");
        deps.add("dependency", 2);
        assertEquals(5, doc.xPath("//pom:dependency").size());
    }

    @Test
    void add_prefixedName_resolvesPrefix() {
        VDocument doc = nsParse(PREFIXED);
        VElement<?> added = doc.root().add("y:new");
        assertEquals("urn:y", added.namespaceUri());
        assertEquals("new", added.localName());
        assertEquals("y:new", added.tagName());
        assertEquals(1, doc.xPath("/r/y:new").size());
        String xml = compact(doc);
        assertTrue(xml.contains("<y:new/>"), xml);
        assertEquals(1, xml.split("xmlns:y=", -1).length - 1, "no redundant declaration: " + xml);
    }

    @Test
    void add_unprefixedChildOfPrefixedElement_usesDefaultNamespace() {
        VDocument doc = nsParse(PREFIXED);
        VElement<?> child = doc.root().get("x:a").add("plain");
        assertNull(child.namespaceUri(), "no default namespace in scope");
        assertTrue(compact(doc).contains("<plain/>"), compact(doc));
    }

    @Test
    void add_unboundPrefix_throwsIllegalArgument() {
        VDocument doc = nsParse(PREFIXED);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> doc.root().add("z:a"));
        assertTrue(e.getMessage().contains("'z'"), e.getMessage());
    }

    @Test
    void add_prefixedName_inNonNamespaceAwareDocument_isKeptAsIs() {
        VDocument doc = VDocument.parse(PREFIXED);
        doc.root().add("z:a");
        assertTrue(compact(doc).contains("<z:a/>"), compact(doc));
    }

    @Test
    void of_withNamespace() {
        VDocument doc = VDocument.of(POM_NS, "project")
            .root()
                .add("dependencies")
                    .add("dependency").__.__.__;
        assertEquals(POM_NS, doc.root().namespaceUri());
        assertEquals("<project xmlns=\"" + POM_NS + "\"><dependencies><dependency/></dependencies></project>",
                compact(doc));
        assertEquals(1, doc.bindNamespace("pom", POM_NS).xPath("//pom:dependency").size());
    }

    @Test
    void of_withPrefixedRoot() {
        VDocument doc = VDocument.of("urn:x", "x:root");
        doc.root().add("x:child").__.add("plain");
        assertEquals("<x:root xmlns:x=\"urn:x\"><x:child/><plain/></x:root>", compact(doc));
        assertEquals(1, doc.xPath("/x:root/x:child").size(), "root prefix bound automatically");
    }

    // ------------------------------------------------------------------ attributes

    private static final String XSI = "http://www.w3.org/2001/XMLSchema-instance";

    @Test
    void attr_prefixed_isCreatedInItsNamespace() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        doc.root().attr("xsi:schemaLocation", POM_NS + " https://maven.apache.org/xsd/maven-4.0.0.xsd");
        assertNotNull(doc.root().getW3cElement().getAttributeNodeNS(XSI, "schemaLocation"));
        assertEquals(1, doc.xPath("/pom:project[@xsi:schemaLocation]").size(), "found without re-parsing");
        assertTrue(doc.root().attr("xsi:schemaLocation").endsWith("maven-4.0.0.xsd"));
        assertTrue(doc.root().hasAttr("xsi:schemaLocation"));
    }

    @Test
    void attr_unprefixed_hasNoNamespace() {
        VDocument doc = nsParse(POM).bindNamespace("pom", POM_NS);
        doc.root().get("dependencies").attr("id", "1");
        assertNotNull(doc.root().get("dependencies").getW3cElement().getAttributeNodeNS(null, "id"));
        assertEquals(1, doc.xPath("//pom:dependencies[@id='1']").size());
    }

    @Test
    void attr_overwritesExistingNamespacedAttribute() {
        VDocument doc = nsParse("<r xmlns:x=\"urn:x\" x:a=\"1\"/>");
        doc.root().attr("x:a", "2");
        assertEquals("2", doc.root().attr("x:a"));
        assertEquals(1, doc.root().attrs().size());
    }

    @Test
    void attr_namespaceDeclaration_bindsPrefixForNewElements() {
        VDocument doc = nsParse("<r/>");
        doc.root().attr("xmlns:z", "urn:z").add("z:item");
        assertEquals("urn:z", doc.root().get("z:item").namespaceUri());
        assertTrue(compact(doc).contains("<r xmlns:z=\"urn:z\"><z:item/></r>"), compact(doc));
    }

    @Test
    void attr_unboundPrefix_throwsIllegalArgument() {
        VElement<VDocument> root = nsParse("<r/>").root();
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> root.attr("q:a", "1"));
        assertTrue(e.getMessage().contains("'q'"), e.getMessage());
    }

    @Test
    void attr_prefixed_inNonNamespaceAwareDocument_isKeptAsIs() {
        VDocument doc = VDocument.parse("<r xmlns:q=\"urn:q\"/>");
        doc.root().attr("q:a", "1");
        assertEquals("1", doc.root().attr("q:a"));
        assertTrue(compact(doc).contains("q:a=\"1\""), compact(doc));
    }

    @Test
    void attr_undeclaredPrefix_inNonNamespaceAwareDocument_cantBePrinted() {
        // JDK limitation: the transformer refuses attributes whose prefix is declared nowhere.
        VDocument doc = VDocument.parse("<r/>");
        doc.root().attr("q:a", "1");
        assertEquals("1", doc.root().attr("q:a"));
        assertThrows(VDomException.class, doc::printAsString);
    }

    @Test
    void attrs_excludeNamespaceDeclarations() {
        String xml = "<r xmlns=\"urn:d\" xmlns:x=\"urn:x\" id=\"1\" x:a=\"2\"/>";
        for (VDocument doc : new VDocument[] {VDocument.parse(xml), nsParse(xml)}) {
            java.util.Map<String, String> attrs = doc.root().attrs();
            assertEquals(2, attrs.size(), attrs.toString());
            assertEquals("1", attrs.get("id"));
            assertEquals("2", attrs.get("x:a"));
            assertEquals("urn:x", doc.root().attr("xmlns:x"), "declarations stay readable with attr(name)");
        }
    }

    // ------------------------------------------------------------------ names

    @Test
    void localName_andNamespaceUri() {
        VElement<VDocument> nsRoot = nsParse(PREFIXED).root();
        assertEquals("a", nsRoot.get("x:a").localName());
        assertEquals("urn:x", nsRoot.get("x:a").namespaceUri());

        VElement<VDocument> plainRoot = VDocument.parse(PREFIXED).root();
        assertEquals("a", plainRoot.get("x:a").localName(), "prefix stripped from the tag name");
        assertNull(plainRoot.get("x:a").namespaceUri());

        VElement<?> missing = nsRoot.get("missing");
        assertNull(missing.localName());
        assertNull(missing.namespaceUri());
    }

    // ------------------------------------------------------------------ namespace context

    @Test
    void namespaceContext_resolution() {
        VDocument doc = nsParse(PREFIXED).bindNamespace("pom", POM_NS);
        javax.xml.namespace.NamespaceContext context = VDocument.namespaceContext(doc.getW3cDocument());
        assertEquals(POM_NS, context.getNamespaceURI("pom"));
        assertEquals("urn:x", context.getNamespaceURI("x"));
        assertEquals(javax.xml.XMLConstants.XML_NS_URI, context.getNamespaceURI("xml"));
        assertEquals("", context.getNamespaceURI(""));
        assertEquals("", context.getNamespaceURI("unbound"));
        assertThrows(IllegalArgumentException.class, () -> context.getNamespaceURI(null));

        assertEquals("pom", context.getPrefix(POM_NS));
        assertEquals("y", context.getPrefix("urn:y"));
        assertNull(context.getPrefix("urn:unknown"));
        assertEquals("pom", context.getPrefixes(POM_NS).next());
        assertFalse(context.getPrefixes("urn:unknown").hasNext());
    }

    @Test
    void namespaceContext_withoutBindings() {
        javax.xml.namespace.NamespaceContext context = VDocument.namespaceContext(nsParse(PREFIXED).getW3cDocument());
        assertEquals("x", context.getPrefix("urn:x"));
        assertNull(VDocument.namespaceContext(VDocument.parse(PREFIXED).getW3cDocument()),
                "no context for a document that is not namespace-aware");
    }

    @Test
    void xPath_onMissingElement_ofNamespacedDocument_isEmpty() {
        assertTrue(nsParse(PREFIXED).root().get("missing").xPath("x:a").isEmpty());
    }

    // ------------------------------------------------------------------ XPath namespace context is not leaked

    @Test
    void vxPath_namespaceContext_doesNotLeakToLaterCompilations() {
        VDocument doc = nsParse(PREFIXED);
        assertEquals(1, doc.xPath("/r/x:a").size());     // compiled with the document's prefixes

        // compiled on the same thread without context: 'x' must not resolve any more
        javax.xml.xpath.XPathExpression plain;
        try {
            plain = VXPath.compile("/r/x:a");
        } catch (VDomException e) {
            return;    // rejected at compile time
        }
        List<VElement<Void>> result;
        try {
            result = doc.xPath(plain);
        } catch (VDomException e) {
            return;    // rejected at evaluation time
        }
        assertTrue(result.isEmpty(), "the namespace context leaked");
    }
}
