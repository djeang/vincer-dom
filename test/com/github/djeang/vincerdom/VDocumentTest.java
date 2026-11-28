package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class VDocumentTest {

    @TempDir
    Path tempDir;

    @Test
    void of_rootName() {
        VDocument doc = VDocument.of("root");
        assertEquals("root", doc.root().tagName());
        assertSame(doc, doc.root().__);
    }

    @Test
    void of_w3cDocument() throws Exception {
        org.w3c.dom.Document w3c = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        w3c.appendChild(w3c.createElement("r"));
        VDocument doc = VDocument.of(w3c);
        assertSame(w3c, doc.getW3cDocument());
        assertEquals("r", doc.root().tagName());
    }

    @Test
    void parse_string_keepsNonAsciiCharacters() {
        VDocument doc = VDocument.parse("<root>héllo €</root>");
        assertEquals("héllo €", doc.root().text());
    }

    @Test
    void parse_inputStreamWithBuilder() throws Exception {
        InputStream in = new ByteArrayInputStream("<root><a/></root>".getBytes(StandardCharsets.UTF_8));
        VDocument doc = VDocument.parse(in, DocumentBuilderFactory.newInstance().newDocumentBuilder());
        assertTrue(doc.root().get("a").exists());
    }

    @Test
    void parse_malformedXml_throwsVDomException() {
        assertThrows(VDomException.class, () -> VDocument.parse("<root>"));
    }

    @Test
    void parse_failingStream_throwsUncheckedIOException() {
        InputStream failing = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("boom");
            }
        };
        assertThrows(UncheckedIOException.class, () -> VDocument.parse(failing));
    }

    @Test
    void parse_path() throws IOException {
        Path file = tempDir.resolve("in.xml");
        Files.write(file, "<root><a>1</a></root>".getBytes(StandardCharsets.UTF_8));
        assertEquals("1", VDocument.parse(file).root().get("a").text());
    }

    @Test
    void parse_missingPath_throwsUncheckedIOException() {
        assertThrows(UncheckedIOException.class, () -> VDocument.parse(tempDir.resolve("nope.xml")));
    }

    @Test
    void parse_malformedFile_throwsVDomException() throws IOException {
        Path file = tempDir.resolve("bad.xml");
        Files.write(file, "<root>".getBytes(StandardCharsets.UTF_8));
        VDomException e = assertThrows(VDomException.class, () -> VDocument.parse(file));
        assertTrue(e.getMessage().contains(file.toString()), e.getMessage());
    }

    @Test
    void printAsString_indentsAndDeclaresUtf8() {
        String xml = VDocument.of("root").root().add("child").text("é").__.__.printAsString();
        assertTrue(xml.startsWith("<?xml"), xml);
        assertTrue(xml.contains("UTF-8"), xml);
        assertTrue(xml.contains("\n    <child>é</child>"), xml);
    }

    @Test
    void printAsString_withTransformerConfigurer() {
        String xml = VDocument.of("root").printAsString(
                t -> t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes"));
        assertFalse(xml.startsWith("<?xml"), xml);
        assertTrue(xml.contains("<root/>"), xml);
    }

    @Test
    void print_writesFullContentToStream() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        VDocument.parse("<root><a>x</a></root>").print(out);
        String xml = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(xml.contains("<a>x</a>"), xml);
        assertTrue(xml.trim().endsWith("</root>"), xml);
    }

    @Test
    void print_badTransformerConfig_throwsVDomException() {
        VDocument doc = VDocument.of("root");
        assertThrows(VDomException.class, () -> doc.print(new ByteArrayOutputStream(),
                t -> t.setOutputProperty(OutputKeys.METHOD, "not-a-method")));
    }

    @Test
    void save_toPath_writesCompleteFile() throws IOException {
        Path file = tempDir.resolve("out.xml");
        VDocument.of("root").root().add("a").text("1").__.__.save(file);
        assertEquals("1", VDocument.parse(file).root().get("a").text());
    }

    @Test
    void save_toPath_canBeOverwrittenRepeatedly() throws IOException {
        Path file = tempDir.resolve("out.xml");
        for (int i = 0; i < 3; i++) {
            VDocument.of("root").root().attr("i", String.valueOf(i)).__.save(file);
        }
        assertEquals("2", VDocument.parse(file).root().attr("i"));
    }

    @Test
    void save_toUnwritablePath_throwsUncheckedIOException() {
        Path file = tempDir.resolve("missing-dir").resolve("out.xml");
        assertThrows(UncheckedIOException.class, () -> VDocument.of("root").save(file));
    }

    @Test
    void save_backToSourceFile() throws IOException {
        Path file = tempDir.resolve("pom.xml");
        Files.write(file, "<project><version>1</version></project>".getBytes(StandardCharsets.UTF_8));
        VDocument doc = VDocument.parse(file);
        doc.root().get("version").text("2");
        doc.save();
        assertEquals("2", VDocument.parse(file).root().get("version").text());
    }

    @Test
    void save_withoutSourceFile_throwsIllegalState() {
        assertThrows(IllegalStateException.class, () -> VDocument.of("root").save());
    }

    @Test
    void xPath_withFormatArguments() {
        VDocument doc = VDocument.parse("<root><a id='1'>x</a><a id='2'>y</a></root>");
        List<VElement<Void>> result = doc.xPath("/root/a[@id='%s']", "2");
        assertEquals(1, result.size());
        assertEquals("y", result.get(0).text());
    }

    @Test
    void xPath_nonElementNodes_areIgnored() {
        VDocument doc = VDocument.parse("<root><a id='1'>x</a></root>");
        assertTrue(doc.xPath("/root/a/@id").isEmpty());
        assertTrue(doc.xPath("/root/a/text()").isEmpty());
        assertEquals(1, doc.xPath("/root/a | /root/a/@id").size());
    }

    @Test
    void xPath_resultIsUnmodifiable() {
        List<VElement<Void>> result = VDocument.parse("<root/>").xPath("/root");
        assertThrows(UnsupportedOperationException.class, result::clear);
    }

    @Test
    void xPath_nonNodeSetExpression_throwsVDomException() {
        VDocument doc = VDocument.parse("<root/>");
        assertThrows(VDomException.class, () -> doc.xPath("count(/root)"));
    }

    @Test
    void vxPath_invalidExpression_throwsVDomException() {
        VDomException e = assertThrows(VDomException.class, () -> VXPath.compile("/root["));
        assertTrue(e.getMessage().contains("/root["));
    }

    @Test
    void vxPath_percentWithoutArguments_isNotFormatted() {
        VDocument doc = VDocument.parse("<root><a>50%</a></root>");
        assertEquals(1, doc.xPath("/root/a[text()='50%']").size());
    }

    @Test
    void vxPath_concurrentCompilation() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                final int n = i;
                futures.add(executor.submit(() ->
                        VDocument.parse("<root><a id='" + n + "'/></root>").xPath("/root/a[@id='%d']", n).size()));
            }
            for (Future<Integer> future : futures) {
                assertEquals(1, future.get(10, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
