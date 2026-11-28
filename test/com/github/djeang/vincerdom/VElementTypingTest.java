package com.github.djeang.vincerdom;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Generic types of the API match what the elements hold. Most of these tests are compile-time checks:
 * they would not compile, or would throw ClassCastException, if a signature regressed.
 */
class VElementTypingTest {

    private static final String XML = "<root><a id='1'><b>x</b></a><a id='2'/></root>";

    // ------------------------------------------------------------------ elements out of the chain have no parent

    @Test
    void children_haveNoChainParent() {
        VDocument doc = VDocument.parse(XML);
        for (VElement<Void> a : doc.root().children("a")) {
            Void parent = a.__;    // was a VElement: ClassCastException
            assertNull(parent);
        }
        for (VElement<Void> el : doc.root().children()) {
            assertNull(el.__);
        }
    }

    @Test
    void child_hasNoChainParent() {
        VElement<Void> a = VDocument.parse(XML).root().child("a");
        Void parent = a.__;
        assertNull(parent);
    }

    @Test
    void documentXPath_resultsHaveNoChainParent() {
        List<VElement<Void>> as = VDocument.parse(XML).xPath("/root/a");
        assertEquals(2, as.size());
        Void parent = as.get(0).__;    // was the VDocument: ClassCastException
        assertNull(parent);
    }

    @Test
    @SuppressWarnings("deprecation")
    void elementXPath_resultsHaveNoChainParent() {
        List<VElement<Void>> bs = VDocument.parse(XML).root().xPath("a/b");
        assertEquals(1, bs.size());
        Void parent = bs.get(0).__;
        assertNull(parent);
    }

    @Test
    void elementsOutOfChain_canStillBeChainedDownward() {
        VDocument doc = VDocument.parse(XML);
        VElement<Void> a = doc.root().child("a");
        VElement<Void> back = a.add("c").text("new").__;
        assertSame(a, back);
        assertEquals("new", doc.root().get("a/c").text());

        VElement<Void> sibling = a.addSibling("first");
        assertNull(sibling.__);
        assertEquals("first", doc.root().children().get(0).tagName());
    }

    @Test
    void toString_showsDocumentPath_forElementsOutOfChain() {
        VDocument doc = VDocument.parse(XML);
        assertEquals("root/a", doc.root().child("a").toString());
        assertEquals("root/a/b", doc.xPath("/root/a/b").get(0).toString());
        assertEquals("root/a/b/missing", doc.xPath("/root/a/b").get(0).get("missing").toString());
    }

    // ------------------------------------------------------------------ no raw types

    @Test
    void of_withParent_isTyped() {
        Element w3c = VDocument.parse(XML).getW3cDocument().getDocumentElement();
        VElement<String> el = VElement.of("parent", w3c);
        String parent = el.__;
        assertEquals("parent", parent);
    }

    @Test
    void apply_receivesTypedElement() {
        VDocument doc = VDocument.parse(XML);
        doc.root().apply(root -> {
            VDocument parent = root.__;    // was VElement<?>: '__' was an Object
            assertSame(doc, parent);
        });
    }

    @Test
    void apply_stillAcceptsWildcardConsumers() {
        Consumer<VElement<?>> addMarker = el -> el.add("marker");
        VDocument doc = VDocument.parse(XML);
        doc.root().apply(addMarker).apply(this::addOther);
        assertTrue(doc.root().get("marker").exist());
        assertTrue(doc.root().get("other").exist());
    }

    private void addOther(VElement<?> el) {
        el.add("other");
    }

    @Test
    void predicates_acceptSupertypes() {
        Predicate<VElement<?>> hasId2 = el -> "2".equals(el.attr("id"));
        Predicate<Object> any = o -> true;
        VElement<VDocument> root = VDocument.parse(XML).root();
        assertEquals(1, root.children("a", hasId2).size());
        assertEquals("2", root.child("a", hasId2).attr("id"));
        assertEquals(2, root.children("a", any).size());
    }
}
