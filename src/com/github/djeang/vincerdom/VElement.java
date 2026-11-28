package com.github.djeang.vincerdom;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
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
     * Adds the specified attribute name/value on the underlying element, or replaces its value. <p>
     * In a namespace-aware document, a prefixed name such as {@code "xsi:schemaLocation"} creates the attribute
     * in the namespace bound to its prefix, so that XPath expressions match it. An unprefixed name has no
     * namespace, as XML Namespaces defines. {@code "xmlns"} and {@code "xmlns:x"} declare namespaces,
     * which elements created afterward can use.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     * @throws IllegalArgumentException if, in a namespace-aware document, the prefix of the name is not bound.
     */
    public VElement<P> attr(String name, String value) {
        assertExist();
        if (w3cElement.getLocalName() == null) {   // not namespace-aware: names are plain strings
            w3cElement.setAttribute(name, value);
        } else {
            w3cElement.setAttributeNS(attributeNamespace(w3cElement, name), name, value);
        }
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
     * Returns an unmodifiable snapshot of the attributes of this element, as name/value pairs, in their
     * qualified form (e.g. {@code "xsi:schemaLocation"}). Namespace declarations ({@code xmlns} and
     * {@code xmlns:*}) are not attributes in the XML Namespaces sense and are left out; {@link #attr(String)}
     * still reads them. Returns an empty map if the underlying element does not exist.
     */
    public Map<String, String> attrs() {
        if (!exists()) {
            return Collections.emptyMap();
        }
        NamedNodeMap attributes = w3cElement.getAttributes();
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attr = (Attr) attributes.item(i);
            if (!isNamespaceDeclaration(attr.getName())) {
                result.put(attr.getName(), attr.getValue());
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * Returns <code>true</code> if this element has an attribute of the specified name, even an empty one.
     * Returns <code>false</code> if the underlying element does not exist.
     */
    public boolean hasAttr(String name) {
        return exists() && w3cElement.hasAttribute(name);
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
     * Returns the tag name of the underlying element, as written in the document, with its prefix if any.
     * If the element does not exist, this method returns {@code null}.
     */
    public String tagName() {
        if (!exists()) {
            return null;
        }
        return w3cElement.getTagName();
    }

    /**
     * Returns the tag name of the underlying element without its prefix: {@code "a"} for {@code <x:a>}.
     * If the element does not exist, this method returns {@code null}.
     */
    public String localName() {
        if (!exists()) {
            return null;
        }
        if (w3cElement.getLocalName() != null) {
            return w3cElement.getLocalName();
        }
        String tagName = w3cElement.getTagName();
        return tagName.substring(tagName.indexOf(':') + 1);
    }

    /**
     * Returns the namespace URI of the underlying element. Returns {@code null} if the element has no namespace,
     * does not exist, or belongs to a document that was not parsed namespace-aware
     * (see {@link VDocument#secureDocumentBuilder(boolean)}).
     */
    public String namespaceUri() {
        if (!exists()) {
            return null;
        }
        return w3cElement.getNamespaceURI();
    }

    /**
     * Returns the text of the underlying element: the concatenation of all its descendant texts and CDATA
     * sections, in document order, without comments. For {@code <a>x<b>y</b></a>}, returns {@code "xy"}.
     * Returns <code>null</code> if the underlying element does not exist.
     */
    public String text() {
        if (!exists()) {
            return null;
        }
        return w3cElement.getTextContent();
    }

    /**
     * Adds a child element of the specified name on the underlying element. This methods returns the
     * newly created element. <p>
     * In a namespace-aware document, the new element takes the namespace in scope: the default namespace
     * for an unprefixed name such as {@code "dependency"}, or the namespace bound to the prefix of a name such as
     * {@code "x:item"}. This applies to all the methods creating elements.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     * @throws IllegalArgumentException if, in a namespace-aware document, the prefix of the name is not bound.
     */
    public VElement<VElement<P>> add(String name) {
        assertExist();
        Element newElement = createElement(w3cElement, name);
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
     * Inserts a child element of the specified name at the specified position, and returns it.
     * The position counts child elements only, ignoring texts and comments: {@code 0} inserts before the first
     * child element, and the number of child elements appends at the end.
     *
     * @throws IndexOutOfBoundsException if index is negative or greater than the number of child elements.
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<VElement<P>> add(String name, int index) {
        assertExist();
        List<Element> elements = childElements();
        if (index < 0 || index > elements.size()) {
            throw new IndexOutOfBoundsException("Index " + index + " is out of [0, " + elements.size()
                    + "] for the child elements of " + this);
        }
        Element newElement = createElement(w3cElement, name);
        if (index == elements.size()) {
            w3cElement.appendChild(newElement);
        } else {
            w3cElement.insertBefore(newElement, elements.get(index));
        }
        return new VElement<>(this, newElement);
    }

    /**
     * Inserts a child element of the specified name before the first child element, and returns it.
     * Same as {@code add(name, 0)}.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<VElement<P>> addFirst(String name) {
        return add(name, 0);
    }

    /**
     * Appends a comment to the children of this element.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> addComment(String comment) {
        assertExist();
        w3cElement.appendChild(w3cElement.getOwnerDocument().createComment(comment));
        return this;
    }

    /**
     * Appends a CDATA section to the children of this element. Its content is written as is, without escaping.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> addCData(String data) {
        assertExist();
        w3cElement.appendChild(w3cElement.getOwnerDocument().createCDATASection(data));
        return this;
    }

    /**
     * Removes all the content of this element: child elements, texts, comments... Attributes are kept.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> removeChildren() {
        assertExist();
        while (w3cElement.getFirstChild() != null) {
            w3cElement.removeChild(w3cElement.getFirstChild());
        }
        return this;
    }

    /**
     * Removes the child elements of the specified name.
     *
     * @throws IllegalStateException if the underlying element does not exist.
     */
    public VElement<P> removeChildren(String name) {
        assertExist();
        for (Element child : childElements()) {
            if (name.equals(child.getTagName())) {
                w3cElement.removeChild(child);
            }
        }
        return this;
    }

    /**
     * Returns the parent element of this one, out of the chain (its {@link #__} is {@code null}).
     * Unlike {@link #__}, this works on any element, including those returned by {@link #children()} or
     * {@link #xPath(String)}. Returns {@code null} for the root element, a removed element, or an element
     * that does not exist.
     */
    public VElement<Void> parent() {
        if (!exists() || !(w3cElement.getParentNode() instanceof Element)) {
            return null;
        }
        return VElement.of((Element) w3cElement.getParentNode());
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
     * Same as {@link #xPath(XPathExpression)}, compiling the specified expression. In a namespace-aware document,
     * the expression can use the prefixes of the document: see {@link VDocument#bindNamespace(String, String)}.
     *
     * @throws VDomException if the expression is invalid or uses an unbound prefix.
     */
    public List<VElement<Void>> xPath(String xPathExpression) {
        return xPath(xPathExpression, new Object[0]);
    }

    /**
     * Same as {@link #xPath(String)}, formatting the expression with {@link String#format(String, Object...)}
     * and the specified items.
     *
     * @throws VDomException if the expression is invalid or uses an unbound prefix.
     */
    public List<VElement<Void>> xPath(String xPathExpression, Object... items) {
        NamespaceContext namespaceContext = exists() ? VDocument.namespaceContext(w3cElement.getOwnerDocument()) : null;
        return xPath(VXPath.compile(namespaceContext, xPathExpression, items));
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
        Element newElement = createElement((Element) w3cElement.getParentNode(), name);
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

    // Creates an element to be inserted in the specified parent, in the namespace in scope there.
    private static Element createElement(Element parent, String qualifiedName) {
        Document document = parent.getOwnerDocument();
        if (parent.getLocalName() == null) {   // not namespace-aware (DOM level 1): names are plain strings
            return document.createElement(qualifiedName);
        }
        int colon = qualifiedName.indexOf(':');
        String namespaceUri = colon < 0
                ? parent.lookupNamespaceURI(null)    // unprefixed elements take the default namespace
                : prefixNamespace(parent, qualifiedName.substring(0, colon), qualifiedName);
        return document.createElementNS(namespaceUri, qualifiedName);
    }

    private static String attributeNamespace(Element element, String qualifiedName) {
        if (isNamespaceDeclaration(qualifiedName)) {
            return XMLConstants.XMLNS_ATTRIBUTE_NS_URI;
        }
        int colon = qualifiedName.indexOf(':');
        if (colon < 0) {
            return null;    // unprefixed attributes have no namespace, whatever the default namespace
        }
        return prefixNamespace(element, qualifiedName.substring(0, colon), qualifiedName);
    }

    private static String prefixNamespace(Element element, String prefix, String qualifiedName) {
        if (XMLConstants.XML_NS_PREFIX.equals(prefix)) {
            return XMLConstants.XML_NS_URI;
        }
        String namespaceUri = element.lookupNamespaceURI(prefix);
        if (namespaceUri == null) {
            throw new IllegalArgumentException("Prefix '" + prefix + "' of '" + qualifiedName
                    + "' is not bound to a namespace in " + path(element));
        }
        return namespaceUri;
    }

    private static boolean isNamespaceDeclaration(String attributeName) {
        return attributeName.equals(XMLConstants.XMLNS_ATTRIBUTE)
                || attributeName.startsWith(XMLConstants.XMLNS_ATTRIBUTE + ":");
    }

    private List<Element> childElements() {
        List<Element> result = new ArrayList<>();
        for (Node node = w3cElement.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                result.add((Element) node);
            }
        }
        return result;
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
