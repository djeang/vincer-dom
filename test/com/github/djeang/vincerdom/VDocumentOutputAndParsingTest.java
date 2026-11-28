package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Output encoding, re-indentation of parsed documents, and protection against external entities (XXE).
 */
class VDocumentOutputAndParsingTest {

    @TempDir
    Path tempDir;

    // ------------------------------------------------------------------ encoding

    @Test
    void print_customEncoding_bytesMatchDeclaration() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        VDocument.parse("<r>é</r>").print(out, t -> t.setOutputProperty(OutputKeys.ENCODING, "ISO-8859-1"));
        byte[] bytes = out.toByteArray();

        String latin1 = new String(bytes, Charset.forName("ISO-8859-1"));
        assertTrue(latin1.contains("encoding=\"ISO-8859-1\""), latin1);
        assertTrue(latin1.contains("<r>é</r>"), "é must be written as the single ISO-8859-1 byte: " + latin1);
        assertEquals("é", VDocument.parse(new ByteArrayInputStream(bytes)).root().text());
    }

    @Test
    void print_defaultEncoding_isUtf8() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        VDocument.parse("<r>é€</r>").print(out);
        String xml = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(xml.contains("encoding=\"UTF-8\""), xml);
        assertTrue(xml.contains("<r>é€</r>"), xml);
    }

    @Test
    void printAsString_customEncoding_keepsCharacters() {
        String xml = VDocument.parse("<r>é</r>")
                .printAsString(t -> t.setOutputProperty(OutputKeys.ENCODING, "ISO-8859-1"));
        assertTrue(xml.contains("encoding=\"ISO-8859-1\""), xml);
        assertTrue(xml.contains("<r>é</r>"), xml);
    }

    @Test
    void save_writesUtf8() throws IOException {
        Path file = tempDir.resolve("utf8.xml");
        VDocument.parse("<r>é</r>").save(file);
        byte[] bytes = Files.readAllBytes(file);
        assertEquals("é", VDocument.parse(file).root().text());
        assertTrue(new String(bytes, StandardCharsets.UTF_8).contains("<r>é</r>"));
    }

    // ------------------------------------------------------------------ indentation

    private static final String INDENTED =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n" +
            "<project>\n" +
            "    <!-- dependencies -->\n" +
            "    <dependencies>\n" +
            "        <dependency>\n" +
            "            <artifactId>junit</artifactId>\n" +
            "        </dependency>\n" +
            "    </dependencies>\n" +
            "</project>\n";

    @Test
    void printAsString_parsedIndentedDocument_isUnchanged() {
        assertEquals(INDENTED, normalize(VDocument.parse(INDENTED).printAsString()));
    }

    @Test
    void printAsString_isStableAcrossRoundTrips() {
        String once = VDocument.parse(INDENTED).printAsString();
        String twice = VDocument.parse(once).printAsString();
        String thrice = VDocument.parse(twice).printAsString();
        assertEquals(normalize(once), normalize(thrice));
    }

    @Test
    void save_editedFile_isIndentedConsistently() throws IOException {
        Path file = tempDir.resolve("pom.xml");
        Files.write(file, INDENTED.getBytes(StandardCharsets.UTF_8));
        VDocument doc = VDocument.parse(file);
        doc.root().get("dependencies").add("dependency").add("artifactId").text("vincer-dom");
        doc.save();

        String expected =
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n" +
                "<project>\n" +
                "    <!-- dependencies -->\n" +
                "    <dependencies>\n" +
                "        <dependency>\n" +
                "            <artifactId>junit</artifactId>\n" +
                "        </dependency>\n" +
                "        <dependency>\n" +
                "            <artifactId>vincer-dom</artifactId>\n" +
                "        </dependency>\n" +
                "    </dependencies>\n" +
                "</project>\n";
        assertEquals(expected, normalize(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
    }

    @Test
    void print_doesNotModifyTheDocument() {
        VDocument doc = VDocument.parse(INDENTED);
        int before = doc.root().getW3cElement().getChildNodes().getLength();
        doc.printAsString();
        assertEquals(before, doc.root().getW3cElement().getChildNodes().getLength());
    }

    @Test
    void print_keepsSignificantWhitespace() {
        VDocument doc = VDocument.parse("<p><b>bold</b> <i>italic</i><code>  a  b  </code></p>");
        String xml = doc.printAsString(t -> t.setOutputProperty(OutputKeys.INDENT, "no"));
        assertTrue(xml.contains("<b>bold</b> <i>italic</i>"), xml);
        assertTrue(xml.contains("<code>  a  b  </code>"), xml);

        String indented = doc.printAsString();
        assertTrue(indented.contains("<code>  a  b  </code>"), indented);
        assertEquals("bold italic  a  b  ", VDocument.parse(xml).root().text());
    }

    @Test
    void print_xmlSpacePreserve_isKept() {
        String source = "<r><pre xml:space=\"preserve\">\n    <line>1</line>\n</pre></r>";
        String xml = VDocument.parse(source).printAsString();
        assertTrue(xml.contains("<pre xml:space=\"preserve\">\n    <line>1</line>\n</pre>"), xml);
    }

    @Test
    void print_indentDisabled_keepsOriginalFormatting() {
        String source = "<r>\n  <a>1</a>\n</r>";
        String xml = VDocument.parse(source).printAsString(t -> {
            t.setOutputProperty(OutputKeys.INDENT, "no");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        });
        assertEquals(source, xml);
    }

    // ------------------------------------------------------------------ external entities (XXE)

    private Path secretFile() throws IOException {
        Path secret = tempDir.resolve("secret.txt");
        Files.write(secret, "SECRET".getBytes(StandardCharsets.UTF_8));
        return secret;
    }

    private String xxe(Path target) {
        return "<!DOCTYPE r [<!ENTITY x SYSTEM \"" + target.toUri() + "\">]><r>&x;</r>";
    }

    @Test
    void parseString_doesNotResolveExternalEntities() throws IOException {
        String text = VDocument.parse(xxe(secretFile())).root().text();
        assertFalse(text != null && text.contains("SECRET"), "External entity was resolved: " + text);
    }

    @Test
    void parseStream_doesNotResolveExternalEntities() throws IOException {
        byte[] xml = xxe(secretFile()).getBytes(StandardCharsets.UTF_8);
        String text = VDocument.parse(new ByteArrayInputStream(xml)).root().text();
        assertFalse(text != null && text.contains("SECRET"), "External entity was resolved: " + text);
    }

    @Test
    void parsePath_doesNotResolveExternalEntities() throws IOException {
        Path file = tempDir.resolve("xxe.xml");
        Files.write(file, xxe(secretFile()).getBytes(StandardCharsets.UTF_8));
        String text = VDocument.parse(file).root().text();
        assertFalse(text != null && text.contains("SECRET"), "External entity was resolved: " + text);
    }

    @Test
    void parse_doesNotResolveExternalParameterEntities() throws IOException {
        Path dtd = tempDir.resolve("evil.dtd");
        Files.write(dtd, ("<!ENTITY x \"FROM-EXTERNAL-DTD\">").getBytes(StandardCharsets.UTF_8));
        String xml = "<!DOCTYPE r [<!ENTITY % p SYSTEM \"" + dtd.toUri() + "\"> %p;]><r>&x;</r>";
        String text;
        try {
            text = VDocument.parse(xml).root().text();
        } catch (RuntimeException e) {
            return;  // refusing the document is acceptable too
        }
        assertFalse(text != null && text.contains("FROM-EXTERNAL-DTD"), "External DTD was loaded: " + text);
    }

    @Test
    void parse_documentWithExternalDtd_parsesWithoutLoadingIt() {
        // the DTD does not exist: loading it would fail
        String xml = "<!DOCTYPE project SYSTEM \"file:///does/not/exist/project.dtd\"><project><a>1</a></project>";
        assertEquals("1", VDocument.parse(xml).root().get("a").text());
    }

    @Test
    void parse_internalEntities_stillWork() {
        String xml = "<!DOCTYPE r [<!ENTITY greeting \"hello\">]><r>&greeting; world</r>";
        assertEquals("hello world", VDocument.parse(xml).root().text());
    }

    @Test
    void parse_customDocumentBuilder_canOptIntoExternalEntities() throws Exception {
        byte[] xml = xxe(secretFile()).getBytes(StandardCharsets.UTF_8);
        VDocument doc = VDocument.parse(new ByteArrayInputStream(xml),
                DocumentBuilderFactory.newInstance().newDocumentBuilder());
        assertEquals("SECRET", doc.root().text());
    }

    // Some JDKs omit the newline after the XML declaration.
    private static String normalize(String xml) {
        return xml.replace("\r\n", "\n").replace("?><", "?>\n<");
    }
}
