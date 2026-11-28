package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VElementBehaviorTest {

    private static VDocument doc(String xml) {
        return VDocument.parse(xml);
    }

    // ---------------------------------------------------------------- get / proxy

    @Test
    void get_missingElement_doesNotModifyDocument() {
        VDocument doc = doc("<root/>");
        VElement<?> missing = doc.root().get("a").get("b").get("c");

        assertFalse(missing.exist());
        assertNull(missing.text());
        assertNull(missing.tagName());
        assertNull(missing.getW3cElement());
        assertTrue(missing.children().isEmpty());
        assertNull(missing.child("x"));
        assertEquals(0, doc.root().children().size());
    }

    @Test
    void get_missingPath_doesNotModifyDocument() {
        VDocument doc = doc("<root/>");
        assertFalse(doc.root().get("a/b/c").exist());
        assertEquals(0, doc.root().children().size());
    }

    @Test
    void get_returnsFirstDirectChildOnly() {
        VDocument doc = doc("<root><x><name>nested</name></x><name>first</name><name>second</name></root>");
        assertEquals("first", doc.root().get("name").text());
    }

    @Test
    void get_multiSegment_parentIsCallingElement() {
        VDocument doc = doc("<root><a><b>text</b></a></root>");
        VElement<VElement<VDocument>> b = doc.root().get("a/b");
        assertEquals("text", b.text());
        assertSame(doc, b.__.__);
    }

    @Test
    void get_multiSegmentMissing_parentIsCallingElement() {
        VDocument doc = doc("<root/>");
        VDocument back = doc.root().get("a/b").make().text("t").__.__;
        assertSame(doc, back);
        assertEquals("t", doc.root().get("a").get("b").text());
    }

    @Test
    void make_createsMissingAncestors() {
        VDocument doc = doc("<root/>");
        doc.root().get("a").get("b").get("c").make().text("deep");
        assertEquals("deep", doc.root().get("a/b/c").text());
        assertEquals(1, doc.root().children().size());
    }

    @Test
    void make_onExistingElement_doesNothing() {
        VDocument doc = doc("<root><a>x</a></root>");
        VElement<?> a = doc.root().get("a");
        assertSame(a, a.make());
        assertEquals(1, doc.root().children("a").size());
    }

    @Test
    void make_twoProxiesOfSameElement_createOnlyOneElement() {
        VDocument doc = doc("<root/>");
        VElement<?> first = doc.root().get("a");
        VElement<?> second = doc.root().get("a");
        first.make().text("1");
        second.make();
        assertEquals(1, doc.root().children("a").size());
        assertEquals("1", second.text());
    }

    @Test
    void make_rootOfEmptyDocument_throwsIllegalState() throws Exception {
        org.w3c.dom.Document empty = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .newDocumentBuilder().newDocument();
        VElement<VDocument> root = VDocument.of(empty).root();
        assertFalse(root.exist());
        assertThrows(IllegalStateException.class, root::make);
    }

    @Test
    void writeMethods_onMissingElement_throwIllegalState() {
        VElement<?> missing = doc("<root/>").root().get("missing");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> missing.text("x"));
        assertTrue(e.getMessage().contains("root/missing"), e.getMessage());
        assertThrows(IllegalStateException.class, () -> missing.attr("a", "b"));
        assertThrows(IllegalStateException.class, () -> missing.removeAttr("a"));
        assertThrows(IllegalStateException.class, () -> missing.add("child"));
        assertThrows(IllegalStateException.class, () -> missing.addSibling("sibling"));
        assertThrows(IllegalStateException.class, missing::remove);
        assertThrows(IllegalStateException.class, () -> missing.apply(el -> {}));
    }

    // ---------------------------------------------------------------- attributes

    @Test
    void attr_setReadRemove() {
        VElement<VDocument> root = doc("<root/>").root();
        root.attr("id", "42");
        assertEquals("42", root.attr("id"));
        root.removeAttr("id");
        assertNull(root.attr("id"));
    }

    @Test
    void attr_missingAttribute_returnsNull() {
        assertNull(doc("<root/>").root().attr("nope"));
    }

    @Test
    void attr_emptyAttribute_returnsEmptyString() {
        assertEquals("", doc("<root a=''/>").root().attr("a"));
    }

    @Test
    void attr_onMissingElement_returnsNull() {
        assertNull(doc("<root/>").root().get("missing").attr("id"));
    }

    // ---------------------------------------------------------------- add / sibling / remove

    @Test
    void add_sameDocument_movesElementAndReturnsChainedElement() {
        VDocument doc = doc("<root><from><item>x</item></from><to/></root>");
        VElement<Void> item = doc.root().get("from").child("item");
        VElement<VElement<VDocument>> to = doc.root().get("to");

        VElement<VElement<VElement<VDocument>>> added = to.add(item);

        assertSame(to, added.__);
        assertEquals("x", doc.root().get("to/item").text());
        assertFalse(doc.root().get("from/item").exist());
    }

    @Test
    void add_otherDocument_copiesElementAndKeepsSource() {
        VDocument source = doc("<src><item a='1'><sub>s</sub></item></src>");
        VDocument target = doc("<target/>");
        VElement<?> item = source.root().get("item");

        VElement<VElement<VDocument>> added = target.root().add(item);

        assertSame(target.root().getW3cElement(), added.__.getW3cElement());
        assertSame(target.getW3cDocument(), added.getW3cElement().getOwnerDocument());
        assertEquals("1", target.root().get("item").attr("a"));
        assertEquals("s", target.root().get("item/sub").text());
        assertTrue(source.root().get("item").exist());
    }

    @Test
    void add_missingSourceOrTarget_throwsIllegalState() {
        VDocument doc = doc("<root><a/></root>");
        assertThrows(IllegalStateException.class, () -> doc.root().add(doc.root().get("missing")));
        assertThrows(IllegalStateException.class, () -> doc.root().get("missing").add(doc.root().get("a")));
    }

    @Test
    void addSibling_insertsBefore() {
        VDocument doc = doc("<root><b/></root>");
        VElement<VDocument> root = doc.root();
        VElement<VElement<VDocument>> a = root.get("b").addSibling("a");
        assertEquals("a", a.tagName());
        assertSame(root, a.__);
        List<VElement<Void>> children = root.children();
        assertEquals("a", children.get(0).tagName());
        assertEquals("b", children.get(1).tagName());
    }

    @Test
    void remove_rootElement() {
        VDocument doc = doc("<root/>");
        doc.root().remove();
        assertNull(doc.getW3cDocument().getDocumentElement());
    }

    @Test
    void remove_detachedElement_doesNothing() {
        VDocument doc = doc("<root><a/></root>");
        VElement<?> a = doc.root().get("a");
        a.remove();
        a.remove();
        assertTrue(doc.root().children().isEmpty());
    }

    // ---------------------------------------------------------------- children / child

    @Test
    void children_ignoreTextAndComments() {
        VDocument doc = doc("<root>text<!-- c --><a/>more<b/></root>");
        assertEquals(2, doc.root().children().size());
    }

    @Test
    void children_areUnmodifiable() {
        List<VElement<Void>> children = doc("<root><a/></root>").root().children();
        assertThrows(UnsupportedOperationException.class, children::clear);
    }

    @Test
    void childrenAndChild_withPredicate() {
        VElement<VDocument> root = doc("<root><a id='1'/><a id='2'/><b id='2'/></root>").root();
        List<VElement<Void>> matching = root.children("a", el -> "2".equals(el.attr("id")));
        assertEquals(1, matching.size());
        assertEquals("a", matching.get(0).tagName());
        assertEquals("2", root.child("a", el -> "2".equals(el.attr("id"))).attr("id"));
        assertNull(root.child("a", el -> "3".equals(el.attr("id"))));
        assertNull(root.child("c"));
    }

    // ---------------------------------------------------------------- misc

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedXPath_relativeToElement() {
        VElement<VDocument> root = doc("<root><a><b>1</b><b>2</b></a><b>3</b></root>").root();
        List<VElement<Void>> bs = root.get("a").xPath("b");
        assertEquals(2, bs.size());
        assertEquals("1", bs.get(0).text());
        assertTrue(root.get("a").xPath("b/text()").isEmpty());
        assertTrue(root.get("missing").xPath("b").isEmpty());
        assertThrows(IllegalStateException.class,
                () -> root.xPath(VXPath.compile("unknownFn(.)")));
    }

    @Test
    void apply_runsConsumerAndReturnsThis() {
        VElement<VDocument> root = doc("<root/>").root();
        assertSame(root, root.apply(el -> el.add("a")));
        assertTrue(root.get("a").exist());
    }

    @Test
    void of_wrapsW3cElement() {
        VDocument doc = doc("<root/>");
        VElement<Void> el = VElement.of(doc.getW3cDocument().getDocumentElement());
        assertNull(el.__);
        assertEquals("root", el.tagName());
        VElement<?> withParent = VElement.of("parent", doc.getW3cDocument().getDocumentElement());
        assertEquals("parent", withParent.__);
    }

    @Test
    void toString_showsPath() {
        VElement<?> missing = doc("<root><a/></root>").root().get("a").get("b");
        assertEquals("root/a/b", missing.toString());
        assertEquals("root", doc("<root/>").root().toString());
    }
}
