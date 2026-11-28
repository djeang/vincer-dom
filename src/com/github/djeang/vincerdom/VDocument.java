package com.github.djeang.vincerdom;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Wrapper for {@link org.w3c.dom.Document} offering a Parent-Chaining fluent interface.
 *
 * @author Jerome Angibaud
 */
public final class VDocument {

    private final Document w3cDocument;

    private final Path fileHolder;

    private VDocument(Document w3cDocument, Path fileHolder) {
        this.w3cDocument = w3cDocument;
        this.fileHolder = fileHolder;
    }

    /**
     * Creates a {@link VDocument} wrapping the specified w3c document.
     */
    public static VDocument of(Document w3cDocument) {
        return new VDocument(w3cDocument, null);
    }

    /**
     * Creates a document with a root element of the specified name.
     */
    public static VDocument of(String rootName) {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        final DocumentBuilder builder;
        try {
            builder = dbf.newDocumentBuilder();
        } catch (ParserConfigurationException e) {
            throw new VDomException("Can't create a DocumentBuilder", e);
        }
        Document doc = builder.newDocument();
        Element element = doc.createElement(rootName);
        doc.appendChild(element);
        return new VDocument(doc, null);
    }

    /**
     * Creates a namespace-aware document with a root element of the specified namespace and qualified name,
     * such as {@code "project"} (default namespace) or {@code "x:root"} (prefixed). The root element declares
     * the namespace. Elements added afterward inherit the namespaces in scope: see {@link VElement#add(String)}.
     */
    public static VDocument of(String namespaceUri, String rootQualifiedName) {
        Document doc = secureDocumentBuilder(true).newDocument();
        Element root = doc.createElementNS(namespaceUri, rootQualifiedName);
        String prefix = root.getPrefix();
        root.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI,
                prefix == null ? XMLConstants.XMLNS_ATTRIBUTE : XMLConstants.XMLNS_ATTRIBUTE + ":" + prefix,
                namespaceUri);
        doc.appendChild(root);
        return new VDocument(doc, null);
    }

    /**
     * Creates a {@link VDocument} by parsing the content of specified input stream.
     * The stream content is parsed with the specified documentBuilder. <p>
     * Unlike the other <code>parse</code> methods, no protection against external entities is applied:
     * the specified builder is used as is. Use this method to parse trusted documents relying on external
     * entities or DTDs. The stream is not closed.
     *
     * @throws VDomException if the content is not well-formed XML.
     * @throws UncheckedIOException if the stream can't be read.
     */
    public static VDocument parse(InputStream inputStream, DocumentBuilder documentBuilder) {
        return new VDocument(parseW3c(inputStream, documentBuilder, null), null);
    }

    /**
     * Same as {@link #parse(InputStream, DocumentBuilder)}, parsing the specified string.
     */
    public static VDocument parse(String xml, DocumentBuilder documentBuilder) {
        return parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), documentBuilder);
    }

    /**
     * Same as {@link #parse(InputStream, DocumentBuilder)}, parsing the specified file.
     * {@link #save(OpenOption...)} writes back to this file.
     */
    public static VDocument parse(Path xmlFile, DocumentBuilder documentBuilder) {
        try (InputStream inputStream = Files.newInputStream(xmlFile)) {
            return new VDocument(parseW3c(inputStream, documentBuilder, xmlFile), xmlFile);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Document parseW3c(InputStream inputStream, DocumentBuilder documentBuilder, Path source) {
        try {
            return documentBuilder.parse(inputStream);
        } catch (SAXException e) {
            throw new VDomException("Can't parse " + (source == null ? "XML" : source.toString())
                    + ": " + e.getMessage(), e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Creates a {@link VDocument} by parsing the content of specified string.
     * See {@link #parse(InputStream)} for the parser settings.
     */
    public static VDocument parse(String xml) {
        return parse(xml, secureDocumentBuilder(false));
    }

    /**
     * Same as {@link #parse(InputStream, DocumentBuilder)} but using a default {@link DocumentBuilder}
     * that is safe for untrusted documents: external entities and external DTDs are not loaded,
     * and the JAXP secure processing limits apply. Internal entities still work. The stream is not closed.
     */
    public static VDocument parse(InputStream inputStream) {
        return parse(inputStream, secureDocumentBuilder(false));
    }

    /**
     * Creates a {@link VDocument} by parsing the content of the specified path.
     * See {@link #parse(InputStream)} for the parser settings.
     */
    public static VDocument parse(Path xmlFile) {
        return parse(xmlFile, secureDocumentBuilder(false));
    }

    /**
     * Returns a new {@link DocumentBuilder} that is safe for untrusted documents, as used by the <code>parse</code>
     * methods without builder argument: external entities and external DTDs are not loaded, and the JAXP secure
     * processing limits apply. <p>
     * Pass {@code true} to parse namespace-aware, which namespace-prefixed XPath expressions need:
     * {@code VDocument.parse(path, VDocument.secureDocumentBuilder(true)).bindNamespace("pom", uri)}.
     * In a namespace-aware document, unprefixed XPath names only match elements without namespace, so
     * {@code /project} no longer matches a root element declaring a default namespace: use a bound prefix instead.
     *
     * @throws VDomException if the parser can't disable external entities.
     */
    // See https://cheatsheetseries.owasp.org/cheatsheets/XML_External_Entity_Prevention_Cheat_Sheet.html#java
    public static DocumentBuilder secureDocumentBuilder(boolean namespaceAware) {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(namespaceAware);
        try {
            // Supported by every compliant parser: failing to set them must not go unnoticed.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        } catch (ParserConfigurationException e) {
            throw new VDomException("The XML parser " + factory.getClass().getName()
                    + " can't disable external entities.", e);
        }
        trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        trySetAttribute(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
        trySetAttribute(factory, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        try {
            return factory.newDocumentBuilder();
        } catch (ParserConfigurationException e) {
            throw new VDomException("Can't create a DocumentBuilder", e);
        }
    }

    // Additional protections, specific to some parsers (including the JDK's).
    private static void trySetFeature(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (ParserConfigurationException e) {
            // not supported by this parser
        }
    }

    private static void trySetAttribute(DocumentBuilderFactory factory, String attribute, String value) {
        try {
            factory.setAttribute(attribute, value);
        } catch (IllegalArgumentException e) {
            // not supported by this parser
        }
    }

    /**
     * Binds the specified prefix to the specified namespace URI, for the XPath expressions evaluated with
     * {@link #xPath(String, Object...)} and {@link VElement#xPath(String, Object...)} on this document.
     * Prefixes declared on the root element are bound automatically; this method overrides them.
     * Bind a prefix to the default namespace to query it: XPath has no syntax for the default namespace.
     *
     * @throws IllegalStateException if this document was not parsed namespace-aware.
     */
    public VDocument bindNamespace(String prefix, String namespaceUri) {
        if (!isNamespaceAware(w3cDocument)) {
            throw new IllegalStateException("This document is not namespace-aware: XPath can't match namespaces in it. "
                    + "Parse it with VDocument.parse(.., VDocument.secureDocumentBuilder(true)).");
        }
        namespaceBindings(w3cDocument, true).put(prefix, namespaceUri);
        return this;
    }

    private static final String NAMESPACES_KEY = VDocument.class.getName() + ".namespaces";

    @SuppressWarnings("unchecked")
    private static Map<String, String> namespaceBindings(Document document, boolean create) {
        Map<String, String> bindings = (Map<String, String>) document.getUserData(NAMESPACES_KEY);
        if (bindings == null && create) {
            bindings = new HashMap<>();
            document.setUserData(NAMESPACES_KEY, bindings, null);
        }
        return bindings;
    }

    // Nodes created by a parser or a document that are not namespace-aware (DOM level 1) have no local name.
    private static boolean isNamespaceAware(Document document) {
        Element root = document.getDocumentElement();
        return root != null && root.getLocalName() != null;
    }

    /**
     * Returns the namespace context of the specified document for XPath: explicit bindings, then the prefixes
     * declared on the root element. Returns {@code null} if the document is not namespace-aware.
     */
    static NamespaceContext namespaceContext(Document document) {
        if (!isNamespaceAware(document)) {
            return null;
        }
        Element root = document.getDocumentElement();
        Map<String, String> bindings = namespaceBindings(document, false);
        return new NamespaceContext() {

            @Override
            public String getNamespaceURI(String prefix) {
                if (prefix == null) {
                    throw new IllegalArgumentException("prefix can't be null");
                }
                if (bindings != null && bindings.containsKey(prefix)) {
                    return bindings.get(prefix);
                }
                if (XMLConstants.XML_NS_PREFIX.equals(prefix)) {
                    return XMLConstants.XML_NS_URI;
                }
                if (prefix.isEmpty()) {
                    return XMLConstants.NULL_NS_URI;   // unprefixed XPath names have no namespace
                }
                String uri = root.lookupNamespaceURI(prefix);
                return uri == null ? XMLConstants.NULL_NS_URI : uri;
            }

            @Override
            public String getPrefix(String namespaceUri) {
                if (bindings != null) {
                    for (Map.Entry<String, String> entry : bindings.entrySet()) {
                        if (entry.getValue().equals(namespaceUri)) {
                            return entry.getKey();
                        }
                    }
                }
                return root.lookupPrefix(namespaceUri);
            }

            @Override
            public Iterator<String> getPrefixes(String namespaceUri) {
                String prefix = getPrefix(namespaceUri);
                return prefix == null ? Collections.<String>emptyIterator()
                        : Collections.singletonList(prefix).iterator();
            }
        };
    }

    /**
     * Returns the underlying w3c {@link Document}.
     */
    public Document getW3cDocument() {
        return w3cDocument;
    }

    /**
     * Returns the root element of this document.
     */
    public VElement<VDocument> root() {
        Element root = w3cDocument.getDocumentElement();
        return VElement.of(this, root);
    }

    /**
     * Converts the current document into a string representation of its XML content.
     * This method generates the XML content as UTF-8 encoded text.
     */
    public String printAsString() {
        return printAsString(transformerConfigurer -> {});
    }

    /**
     * Same as {@link #printAsString()} but caller can modify the default XML transformer using the
     * specified {@link Consumer}. The XML declaration states the configured encoding.
     */
    public String printAsString(Consumer<Transformer> transformerConfigurer) {
        StringWriter writer = new StringWriter();
        transform(new StreamResult(writer), transformerConfigurer);
        return writer.toString();
    }

    /**
     * Outputs xml in the specified stream, encoded in UTF-8 and indented with 4 spaces.
     * Whitespace-only text nodes spanning several lines (typically, the indentation of a parsed document)
     * are replaced by the new indentation. The document itself is not modified. The stream is not closed.
     */
    public void print(OutputStream out) {
        print(out, configurer -> {});
    }

    /**
     * Same as {@link #print(OutputStream)} but caller can modify the default XML transformer using the
     * specified {@link Consumer}. The output is encoded with the configured {@link OutputKeys#ENCODING}.
     * When {@link OutputKeys#INDENT} is set to <code>no</code>, the original formatting is kept.
     */
    public void print(OutputStream out, Consumer<Transformer> transformerConfigurer) {
        transform(new StreamResult(out), transformerConfigurer);
    }

    /**
     * Same as {@link #print(OutputStream)}, writing characters to the specified writer. The writer is not closed.
     */
    public void print(Writer writer) {
        print(writer, configurer -> {});
    }

    /**
     * Same as {@link #print(OutputStream, Consumer)}, writing characters to the specified writer: the configured
     * encoding only appears in the XML declaration. The writer is not closed.
     */
    public void print(Writer writer, Consumer<Transformer> transformerConfigurer) {
        transform(new StreamResult(writer), transformerConfigurer);
    }

    /**
     * Returns the XML content of this document, as {@link #printAsString()} does.
     */
    @Override
    public String toString() {
        return printAsString();
    }

    private void transform(StreamResult result, Consumer<Transformer> transformerConfigurer) {
        TransformerFactory tf = TransformerFactory.newInstance();
        final Transformer transformer;
        try {
            transformer = tf.newTransformer();
        } catch (TransformerConfigurationException e) {
            throw new VDomException("Can't create an XML transformer", e);
        }
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.setOutputProperty(OutputKeys.METHOD, "xml");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        transformerConfigurer.accept(transformer);
        Node source = w3cDocument;
        if ("yes".equals(transformer.getOutputProperty(OutputKeys.INDENT))) {
            // The transformer adds its indentation to the existing one: remove the existing one from a copy.
            source = w3cDocument.cloneNode(true);
            removeIndentation(source);
        }
        try {
            transformer.transform(new DOMSource(source), result);
        } catch (TransformerException e) {
            throw new VDomException("Can't output the document: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            // JDK transformers fail with unchecked exceptions on some invalid settings (e.g. an unknown METHOD).
            throw new VDomException("Can't output the document, check the transformer settings: " + e, e);
        }
    }

    private static void removeIndentation(Node node) {
        if (node instanceof Element && "preserve".equals(((Element) node).getAttribute("xml:space"))) {
            return;
        }
        Node child = node.getFirstChild();
        while (child != null) {
            Node next = child.getNextSibling();
            if (child.getNodeType() == Node.TEXT_NODE) {
                String text = ((Text) child).getData();
                if (text.trim().isEmpty() && text.indexOf('\n') >= 0) {
                    node.removeChild(child);
                }
            } else {
                removeIndentation(child);
            }
            child = next;
        }
    }

    /**
     * Saves the current document to the specified output file.
     *
     * @param outputFile the path to the file where the document will be saved.
     * @param openOptions options specifying how the file is opened or created. These are the same options
     *                    supported by {@link Files#newOutputStream}.
     * @throws UncheckedIOException if an I/O error occurs while writing to the file.
     */
    public void save(Path outputFile, OpenOption... openOptions) {
        try (OutputStream out = Files.newOutputStream(outputFile, openOptions)) {
            print(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Saves the current document to the file it was initially loaded from.
     *
     * @param openOptions options specifying how the file is opened or created.
     *                    These are the same options supported by {@link Files#newOutputStream}.
     * @throws IllegalStateException if the document has not been created from an existing file.
     */
    public void save(OpenOption... openOptions) {
        if (fileHolder == null) {
            throw new IllegalStateException("This document has not been created from an existing file. " +
                    "Use `#save(Path)` method instead.");
        }
        save(fileHolder, openOptions);
    }

    /**
     * Returns an unmodifiable list of elements matching the specified xPath expression.
     * Matching nodes that are not elements (attributes, texts...) are ignored.
     * The returned elements are out of the chain: their {@code __} is {@code null}.
     */
    public List<VElement<Void>> xPath(XPathExpression xPathExpression) {
        List<VElement<Void>> result = new LinkedList<>();
        final NodeList nodeList;
        try {
            nodeList = (NodeList) xPathExpression.evaluate(this.w3cDocument, XPathConstants.NODESET);
        } catch (XPathExpressionException e) {
            throw new VDomException("Error when evaluating xPath expression " + xPathExpression, e);
        }
        for (int i = 0; i < nodeList.getLength(); i++) {
            Node node = nodeList.item(i);
            if (node instanceof Element) {
                result.add(VElement.of((Element) node));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Returns an unmodifiable list of elements matching the specified xPath expression, after formatting it
     * with {@link String#format(String, Object...)} and the specified items. In a namespace-aware document, the
     * expression can use the prefixes declared on the root element or bound with {@link #bindNamespace(String, String)}.
     *
     * @throws VDomException if the expression is invalid, uses an unbound prefix, or isn't a node set.
     */
    public List<VElement<Void>> xPath(String xPathExpression, Object... items) {
        return xPath(VXPath.compile(namespaceContext(w3cDocument), xPathExpression, items));
    }

}
