package com.github.djeang.vincerdom;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Wrapper for {@link org.w3c.dom.Element} offering a Parent-Chaining fluent interface. <p>
 * The underlying element may exist or not. If the underlying element does not exist,
 * a proxy element is used in place but write methods are disabled. The concrete w3c element
 * can be created afterward using the {@link #make()} method. <p>
 * The type parameter is the type of {@link #__}, the element or document to go back to in a chain.
 * Elements obtained out of a chain, by {@link #children()}, {@link #child(String)}, {@link VDocument#xPath(String, Object...)}
 * or {@link #of(Element)}, are typed {@code VElement<Void>} and their {@code __} is {@code null}.
 *
 * @author Jerome Angibaud
 */
public final class VElement<P> {

    /**
     * The element or document this element was reached from in a chain, or {@code null} for elements
     * obtained out of a chain (typed {@code VElement<Void>}).
     */
    public final P __;

    private Element w3cElement;

    private ElementProxy proxyElement;  // only used for non-existing element, so we can create it afterward.

    VElement(P parent, Element element) {
        this.__ = parent;
        this.w3cElement = element;
    }

    private VElement(P __, VElement parent, String name) {
        this.__ = __;
        this.proxyElement = ElementProxy.of(parent, name);
    }

    /**
     * Creates a VElement wrapping the specified element.
     */
    public static VElement<Void> of(Element element) {
        return new VElement<>(null, element);
    }

    /**
     * Creates a VElement wrapping the specified parent and element.
     */
    public static <P> VElement<P> of(P parent, Element element) {
        return new VElement<>(parent, element);
    }

    /**
     * Returns the underlying w3cElement. This element can be null if this VElement does not exist.
     */
    public Element getW3cElement() {
        return w3cElement;
    }

    /**
     * Adds the specified attribute name/value on the underlying element.
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> attr(String name, String value) {
        assertExist();
        w3cElement.setAttribute(name, value);
        return this;
    }

    /**
     * Returns the value of the specified attribute on this element. Returns <code>null</code> if no such
     * attribute exists or if the underlying element does not exist.
     */
    public String attr(String name) {
        if (!exists() || !w3cElement.hasAttribute(name)) {
            return null;
        }
        return w3cElement.getAttribute(name);
    }

    /**
     * Removes the specified attribute of the specified name from the underlying element.
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> removeAttr(String name) {
        assertExist();
        w3cElement.removeAttribute(name);
        return this;
    }

    /**
     * Sets the specified text on the underlying element.
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> text(String text) {
        assertExist();
        w3cElement.setTextContent(text);
        return this;
    }

    /**
     * Returns the tag name of the underlying element.
     * If the element does not exist, this method returns {@code null}.
     *
     */
    public String tagName() {
        if (!exists()) {
            return null;
        }
        return w3cElement.getTagName();
    }

    /**
     * Returns the text pof the underlying element. <code>null</code> if the underlying element does not exist.
     */
    public String text() {
        if (!exists()) {
            return null;
        }
        return w3cElement.getTextContent();
    }

    /**
     * Adds a child element of the specified name on the underlying element. This methods returns the
     * newly created element.
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<VElement<P>> add(String name) {
        assertExist();
        Element newElement = w3cElement.getOwnerDocument().createElement(name);
        w3cElement.appendChild(newElement);
        return new VElement<>(this, newElement);
    }

    /**
     * Adds the specified {@code VElement} as a child to the current element.
     * If the source element comes from a different document, it is copied into the current document
     * before being added as a child, and the source is left unchanged. Otherwise, the source element is moved.
     *
     * @param source the {@code VElement} to be added as a child to the current element
     * @return the newly added {@code VElement} wrapped in its updated parent context
     */
    public VElement<VElement<P>> add(VElement<?> source) {
        assertExist();
        source.assertExist();
        Element element = source.w3cElement;
        if (element.getOwnerDocument() != this.w3cElement.getOwnerDocument()) {
            element = (Element) w3cElement.getOwnerDocument().importNode(element, true);
        }
        w3cElement.appendChild(element);
        return new VElement<>(this, element);
    }

    /**
     * Returns the first child element of the underlying element having the specified name, as part of the chain:
     * its {@link #__} returns this element. <p>
     * The name can be a path of slash-separated names (e.g. {@code "build/plugins/plugin"}). <p>
     * This method never returns {@code null}: if no such element exists, it returns a placeholder,
     * on which read methods return {@code null} or empty lists, and that {@link #make()} creates.
     * This method never modifies the document. Use {@link #child(String)} to get {@code null} instead.
     */
    public VElement<VElement<P>> get(String name) {
        if (name.contains("/")) {
            String firstSegment = name.substring(0, name.indexOf('/'));
            String lastSegment = name.substring(name.indexOf('/') + 1);
            VElement<?> target = get(firstSegment).get(lastSegment);

            // Re-parent the target, so that '__' returns this element and not the intermediate one.
            if (target.exists()) {
                return new VElement<>(this, target.w3cElement);
            }
            return new VElement<>(this, target.proxyElement.parent, target.proxyElement.name);
        }
        if (exists()) {
            Element child = firstChildElement(name);
            if (child != null) {
                return new VElement<>(this, child);
            }
        }
        return new VElement<>(this, this, name);
    }

    /**
     * Returns an unmodifiable list of the child elements having the specified name and verifying the specified predicate.
     * The name can be a path of slash-separated names: {@code children("build/plugins/plugin", ..)} returns
     * the matching {@code plugin} elements of the first {@code build/plugins} element.
     * Returns an empty list if the underlying element, or an element of the path, does not exist.
     * The returned elements are out of the chain: their {@link #__} is {@code null}.
     */
    public List<VElement<Void>> children(String name, Predicate<? super VElement<Void>> predicate) {
        int lastSlash = name.lastIndexOf('/');
        if (lastSlash >= 0) {
            return get(name.substring(0, lastSlash)).children(name.substring(lastSlash + 1), predicate);
        }
        return children().stream()
                .filter(element -> name.equals(element.tagName()))
                .filter(predicate)
                .collect(Collectors.toList());
    }

    /**
     * Returns an unmodifiable list of the child elements having the specified name, which can be a path.
     * See {@link #children(String, Predicate)}.
     */
    public List<VElement<Void>> children(String name) {
        return children(name, el -> true);
    }

    /**
     * Returns an unmodifiable list of the child elements of this element.
     * If the element does not exist, this method returns an empty list.
     * The returned elements are out of the chain: their {@link #__} is {@code null}.
     */
    public List<VElement<Void>> children() {
        if (!exists()) {
            return Collections.emptyList();
        }
        List<VElement<Void>> result = new LinkedList<>();
        NodeList nodeList = w3cElement.getChildNodes();
        for (int i = 0; i < nodeList.getLength(); i++) {
            Node node = nodeList.item(i);
            if (node instanceof Element) {
                result.add(new VElement<>(null, (Element) node));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Returns the first child element having the specified name and verifying the specified predicate.
     * The name can be a path of slash-separated names, as for {@link #children(String, Predicate)}. <p>
     * Unlike {@link #get(String)}, this method returns {@code null} if no such element exists.
     * The returned element is out of the chain: its {@link #__} is {@code null}.
     */
    public VElement<Void> child(String name, Predicate<? super VElement<Void>> predicate) {
        return children(name, predicate).stream().findFirst().orElse(null);
    }

    /**
     * Returns the first child element having the specified name, which can be a path, or {@code null} if no such
     * element exists. See {@link #child(String, Predicate)}.
     */
    public VElement<Void> child(String name) {
        return child(name, vElement -> true);
    }



    /**
     * Returns an unmodifiable list of elements matching the specified xPath expression, evaluated with this element
     * as context node: relative expressions such as {@code "plugins/plugin"} start from this element.
     * Matching nodes that are not elements (attributes, texts...) are ignored.
     * Returns an empty list if this element does not exist.
     * The returned elements are out of the chain: their {@link #__} is {@code null}.
     *
     * @throws VDomException if the expression can't be evaluated as a node set.
     */
    public List<VElement<Void>> xPath(XPathExpression xPathExpression) {
        if (!exists()) {
            return Collections.emptyList();
        }
        List<VElement<Void>> result = new LinkedList<>();
        final NodeList nodeList;
        try {
            nodeList = (NodeList) xPathExpression.evaluate(w3cElement, XPathConstants.NODESET);
        } catch (XPathExpressionException e) {
            throw new VDomException("Error when evaluating xPath expression " + xPathExpression, e);
        }
        for (int i = 0; i < nodeList.getLength(); i++) {
            Node node = nodeList.item(i);
            if (node instanceof Element) {
                result.add(new VElement<>(null, (Element) node));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Same as {@link #xPath(XPathExpression)}, compiling the specified expression.
     *
     * @throws VDomException if the expression is invalid.
     */
    public List<VElement<Void>> xPath(String xPathExpression) {
        return xPath(VXPath.compile(xPathExpression));
    }

    /**
     * Same as {@link #xPath(XPathExpression)}, compiling the specified expression after formatting it
     * with {@link String#format(String, Object...)} and the specified items.
     *
     * @throws VDomException if the expression is invalid.
     */
    public List<VElement<Void>> xPath(String xPathExpression, Object... items) {
        return xPath(VXPath.compile(xPathExpression, items));
    }



    /**
     * Adds a sibling element of the specified name just before this one, and returns it.
     * The new element has the same {@link #__} as this one.
     *
     * @throws IllegalStateException if this element does not exist, or has no parent element.
     */
    public VElement<P> addSiblingBefore(String name) {
        return insertSibling(name, w3cElement);
    }

    /**
     * Adds a sibling element of the specified name just after this one, and returns it.
     * The new element has the same {@link #__} as this one.
     *
     * @throws IllegalStateException if this element does not exist, or has no parent element.
     */
    public VElement<P> addSiblingAfter(String name) {
        assertExist();
        return insertSibling(name, w3cElement.getNextSibling());
    }

    /**
     * Adds a sibling element of the specified name just before this one, and returns it.
     *
     * @deprecated Use {@link #addSiblingBefore(String)}, which does the same, or {@link #addSiblingAfter(String)}.
     */
    @Deprecated
    public VElement<P> addSibling(String name) {
        return addSiblingBefore(name);
    }

    private VElement<P> insertSibling(String name, Node before) {
        assertExist();
        if (!(w3cElement.getParentNode() instanceof Element)) {
            throw new IllegalStateException("Element " + this + " has no parent element: it can't have siblings.");
        }
        Element newElement = w3cElement.getOwnerDocument().createElement(name);
        w3cElement.getParentNode().insertBefore(newElement, before);
        return VElement.of(this.__, newElement);
    }

    /**
     * Removes the underlying element from its parent children.
     */
    public VElement<P> remove() {
        assertExist();
        Node parent = w3cElement.getParentNode();
        if (parent != null) {
            parent.removeChild(w3cElement);
        }
        return this;
    }

    /**
     * Runs the specified consumer with this element as argument.
     */
    public VElement<P> apply(Consumer<? super VElement<P>> consumer) {
        assertExist();
        consumer.accept(this);
        return this;
    }

    /**
     * Returns <code>true</code> if the underlying element exists, <code>false</code> if this is a placeholder
     * for a missing element.
     */
    public boolean exists() {
        return w3cElement != null;
    }

    /**
     * Same as {@link #exists()}.
     *
     * @deprecated Use {@link #exists()}.
     */
    @Deprecated
    public boolean exist() {
        return exists();
    }

    /**
     * Creates the underlying element and its non-existing parents.
     * Does nothing if the underlying element already exists.
     */
    public VElement<P> make() {
        if (!exists()) {
            if (proxyElement == null) {
                throw new IllegalStateException("Element " + this + " cannot be created as it has no parent.");
            }
            this.w3cElement = proxyElement.create().w3cElement;
            this.proxyElement = null;
        }
        return this;
    }

    private Element firstChildElement(String name) {
        NodeList nodeList = w3cElement.getChildNodes();
        for (int i = 0; i < nodeList.getLength(); i++) {
            Node node = nodeList.item(i);
            if (node instanceof Element && name.equals(((Element) node).getTagName())) {
                return (Element) node;
            }
        }
        return null;
    }

    private void assertExist() {
        if (w3cElement == null) {
            throw new IllegalStateException("Element " + this + " does not exist. " +
                    "Please, invoke #make() prior trying to modify it.");
        }
    }

    /**
     * Returns the path of this element from the document root, as <code>root/parent/element</code>.
     */
    @Override
    public String toString() {
        if (exists()) {
            return path(w3cElement);
        }
        if (proxyElement == null) {
            return "<none>";
        }
        return proxyElement.parent + "/" + proxyElement.name;
    }

    private static String path(Node node) {
        Node parent = node.getParentNode();
        String name = node.getNodeName();
        return parent instanceof Element ? path(parent) + "/" + name : name;
    }

    private static class ElementProxy {

        private final VElement parent;

        private final String name;

        private ElementProxy(VElement parent, String name) {
            this.name = name;
            this.parent = parent;
        }

        static ElementProxy of(VElement parent, String name) {
            return new ElementProxy(parent, name);
        }

        VElement create() {
            parent.make();
            VElement existing = parent.get(name);  // may have been created by another proxy meanwhile
            if (existing.exists()) {
                return existing;
            }
            return parent.add(name);
        }

    }


}
