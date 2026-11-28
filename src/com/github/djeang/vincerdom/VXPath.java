package com.github.djeang.vincerdom;

import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

/**
 * Utility class to create {@link javax.xml.xpath.XPathExpression} avoiding checked exceptions.
 */
public final class VXPath {

    // XPath and XPathFactory instances are not thread-safe.
    private static final ThreadLocal<XPathFactory> XPATH_FACTORY = ThreadLocal.withInitial(XPathFactory::newInstance);

    // Never gets a namespace context: JDK XPath instances keep resolving the prefixes of a former context,
    // even after reset().
    private static final ThreadLocal<XPath> XPATH_WITHOUT_NAMESPACES =
            ThreadLocal.withInitial(() -> XPATH_FACTORY.get().newXPath());

    private VXPath() {
    }

    /**
     * Compiles a string to a {@link XPathExpression}. If items are specified, the expression is first
     * formatted with {@link String#format(String, Object...)}. The expression can't use namespace prefixes:
     * see {@link #compile(NamespaceContext, String, Object...)}.
     *
     * @throws VDomException if the expression is invalid.
     */
    public static XPathExpression compile(String expression, Object ...items) {
        return compile(null, expression, items);
    }

    /**
     * Same as {@link #compile(String, Object...)}, resolving the namespace prefixes of the expression with the
     * specified context. The prefixes are resolved at compile time. A {@code null} context means no prefixes. <p>
     * The expression only matches namespaced elements of documents parsed namespace-aware: see
     * {@link VDocument#secureDocumentBuilder(boolean)}. {@link VDocument#xPath(String, Object...)} and
     * {@link VElement#xPath(String, Object...)} use the prefixes bound to the document.
     *
     * @throws VDomException if the expression is invalid or uses an unbound prefix.
     */
    public static XPathExpression compile(NamespaceContext namespaceContext, String expression, Object ...items) {
        String formatted = items.length == 0 ? expression : String.format(expression, items);
        XPath xPath;
        if (namespaceContext == null) {
            xPath = XPATH_WITHOUT_NAMESPACES.get();
        } else {
            xPath = XPATH_FACTORY.get().newXPath();
            xPath.setNamespaceContext(namespaceContext);
        }
        try {
            return xPath.compile(formatted);
        } catch (XPathExpressionException e) {
            throw new VDomException("Error when compiling xPath expression " + formatted, e);
        }
    }

}
