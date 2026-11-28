package com.github.djeang.vincerdom;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

/**
 * Utility class to create {@link javax.xml.xpath.XPathExpression} avoiding checked exceptions.
 */
public final class VXPath {

    // XPath instances are not thread-safe.
    private static final ThreadLocal<XPath> XPATH =
            ThreadLocal.withInitial(() -> XPathFactory.newInstance().newXPath());

    private VXPath() {
    }

    /**
     * Compiles a string to a {@link XPathExpression}. If items are specified, the expression is first
     * formatted with {@link String#format(String, Object...)}.
     *
     * @throws VDomException if the expression is invalid.
     */
    public static XPathExpression compile(String expression, Object ...items) {
        String formatted = items.length == 0 ? expression : String.format(expression, items);
        try {
            return XPATH.get().compile(formatted);
        } catch (XPathExpressionException e) {
            throw new VDomException("Error when compiling xPath expression " + formatted, e);
        }
    }

}
