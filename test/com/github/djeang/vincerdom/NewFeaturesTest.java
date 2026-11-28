package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;

import javax.xml.transform.OutputKeys;
import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Attributes listing, positional insertion, removing children, parent(), comments, CDATA, print(Writer).
 */
class NewFeaturesTest {

    private static String compact(VDocument doc) {
        return doc.printAsString(t -> {
            t.setOutputProperty(OutputKeys.INDENT, "no");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        });
    }

    // ------------------------------------------------------------------ attributes

    @Test
    void attrs_returnsAllAttributes() {
        VElement<VDocument> root = VDocument.parse("<r b='2' a='1' c=''/>").root();
        Map<String, String> attrs = root.attrs();
        assertEquals(3, attrs.size());
        assertEquals("1", attrs.get("a"));
        assertEquals("2", attrs.get("b"));
        assertEquals("", attrs.get("c"));
        assertThrows(UnsupportedOperationException.class, () -> attrs.put("d", "4"));
    }

    @Test
    void attrs_isASnapshot() {
        VElement<VDocument> root = VDocument.parse("<r a='1'/>").root();
        Map<String, String> attrs = root.attrs();
        root.attr("b", "2");
        assertEquals(1, attrs.size());
        assertEquals(2, root.attrs().size());
    }

    @Test
    void attrs_onMissingElement_isEmpty() {
        assertTrue(VDocument.parse("<r/>").root().get("missing").attrs().isEmpty());
    }

    @Test
    void hasAttr() {
        VElement<VDocument> root = VDocument.parse("<r a='' />").root();
        assertTrue(root.hasAttr("a"));
        assertFalse(root.hasAttr("b"));
        assertFalse(root.get("missing").hasAttr("a"));
    }

    // ------------------------------------------------------------------ text

    @Test
    void text_concatenatesDescendantTextAndCData_butNotComments() {
        VElement<VDocument> root = VDocument.parse("<r>a<b>b<c>c</c></b><!--no--><![CDATA[d]]></r>").root();
        assertEquals("abcd", root.text());
    }

    // ------------------------------------------------------------------ positional insertion

    @Test
    void add_atIndex_countsElementsOnly() {
        VDocument doc = VDocument.parse("<r><!-- c --><a/>text<c/></r>");
        VElement<VElement<VDocument>> b = doc.root().add("b", 1);
        assertSame(doc.root().getW3cElement(), b.__.getW3cElement());
        assertEquals("<r><!-- c --><a/>text<b/><c/></r>", compact(doc));
    }

    @Test
    void add_atIndex_boundaries() {
        VDocument doc = VDocument.parse("<r><b/></r>");
        doc.root().add("a", 0).__.add("c", 2);
        assertEquals("<r><a/><b/><c/></r>", compact(doc));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.root().add("x", 4));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.root().add("x", -1));
    }

    @Test
    void addFirst() {
        VDocument doc = VDocument.parse("<r><b/></r>");
        doc.root().addFirst("a").text("1");
        assertEquals("<r><a>1</a><b/></r>", compact(doc));
        VDocument empty = VDocument.parse("<r/>");
        empty.root().addFirst("a");
        assertEquals("<r><a/></r>", compact(empty));
    }

    @Test
    void positionalInsertion_onMissingElement_throwsIllegalState() {
        VElement<?> missing = VDocument.parse("<r/>").root().get("missing");
        assertThrows(IllegalStateException.class, () -> missing.addFirst("a"));
        assertThrows(IllegalStateException.class, () -> missing.add("a", 0));
    }

    // ------------------------------------------------------------------ removing children

    @Test
    void removeChildren_removesAllContent() {
        VDocument doc = VDocument.parse("<r>t<!-- c --><a/><![CDATA[x]]><b/></r>");
        VElement<VDocument> root = doc.root();
        assertSame(root, root.removeChildren());
        assertEquals("<r/>", compact(doc));
    }

    @Test
    void removeChildren_byName() {
        VDocument doc = VDocument.parse("<r><a/><b/><a><x/></a>t</r>");
        doc.root().removeChildren("a");
        assertEquals("<r><b/>t</r>", compact(doc));
    }

    @Test
    void removeChildren_onMissingElement_throwsIllegalState() {
        VElement<?> missing = VDocument.parse("<r/>").root().get("missing");
        assertThrows(IllegalStateException.class, missing::removeChildren);
        assertThrows(IllegalStateException.class, () -> missing.removeChildren("a"));
    }

    // ------------------------------------------------------------------ parent

    @Test
    void parent_ofElementOutOfChain() {
        VDocument doc = VDocument.parse("<r><a><b/></a></r>");
        VElement<Void> b = doc.xPath("//b").get(0);
        VElement<Void> a = b.parent();
        assertEquals("a", a.tagName());
        assertNull(a.__);
        assertEquals("r", a.parent().tagName());
        assertNull(a.parent().parent(), "the root element has no parent element");
    }

    @Test
    void parent_ofChainedElement() {
        VElement<VElement<VDocument>> a = VDocument.parse("<r><a/></r>").root().get("a");
        assertSame(a.__.getW3cElement(), a.parent().getW3cElement());
    }

    @Test
    void parent_ofMissingOrDetachedElement_isNull() {
        VDocument doc = VDocument.parse("<r><a/></r>");
        assertNull(doc.root().get("missing").parent());
        VElement<?> a = doc.root().get("a").remove();
        assertNull(a.parent());
    }

    // ------------------------------------------------------------------ comments and CDATA

    @Test
    void addComment_andAddCData() {
        VDocument doc = VDocument.of("r")
            .root()
                .addComment(" generated ")
                .add("script").addCData("if (a < b && c) {}").__
                .add("a").text("x").addComment("after").__.__;
        assertEquals("<r><!-- generated --><script><![CDATA[if (a < b && c) {}]]></script><a>x<!--after--></a></r>",
                compact(doc));
        assertEquals("if (a < b && c) {}", VDocument.parse(doc.printAsString()).root().get("script").text());
    }

    @Test
    void comment_andCData_onMissingElement_throwIllegalState() {
        VElement<?> missing = VDocument.parse("<r/>").root().get("missing");
        assertThrows(IllegalStateException.class, () -> missing.addComment("c"));
        assertThrows(IllegalStateException.class, () -> missing.addCData("c"));
    }

    // ------------------------------------------------------------------ print(Writer), toString

    @Test
    void print_toWriter() {
        StringWriter writer = new StringWriter();
        VDocument.parse("<r><a>é</a></r>").print(writer);
        assertTrue(writer.toString().contains("<a>é</a>"), writer.toString());
        assertTrue(writer.toString().contains("    <a>"), "indented: " + writer);
    }

    @Test
    void print_toWriter_withConfigurer_doesNotCloseWriter() {
        boolean[] closed = {false};
        StringWriter target = new StringWriter();
        Writer writer = new Writer() {
            @Override public void write(char[] buf, int off, int len) { target.write(buf, off, len); }
            @Override public void flush() { }
            @Override public void close() throws IOException { closed[0] = true; }
        };
        VDocument.parse("<r/>").print(writer, t -> t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes"));
        assertFalse(closed[0]);
        assertEquals("<r/>", target.toString().trim());
    }

    @Test
    void toString_printsTheDocument() {
        VDocument doc = VDocument.parse("<r><a>1</a></r>");
        assertEquals(doc.printAsString(), doc.toString());
    }

    // ------------------------------------------------------------------ chaining

    @Test
    void newMethods_keepChainTypes() {
        VDocument doc = VDocument.of("project");
        VDocument back = doc.root()
                .addComment("deps")
                .add("dependencies")
                    .add("dependency").__
                    .addFirst("dependency").attr("first", "true").__
                    .add("dependency", 1).attr("second", "true").__
                    .removeChildren("nothing").__
                .__;
        assertSame(doc, back);
        assertEquals(Arrays.asList("true", null, null),
                Arrays.asList(
                        doc.root().get("dependencies").children("dependency").get(0).attr("first"),
                        doc.root().get("dependencies").children("dependency").get(1).attr("first"),
                        doc.root().get("dependencies").children("dependency").get(2).attr("first")));
        assertEquals("true", doc.root().get("dependencies").children("dependency").get(1).attr("second"));
    }
}
