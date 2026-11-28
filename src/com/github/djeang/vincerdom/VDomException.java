package com.github.djeang.vincerdom;

/**
 * Thrown when XML can't be processed: malformed document, invalid XPath expression, or a failure of the
 * underlying JAXP parser, XPath engine or transformer. The JAXP exception is available as the cause. <p>
 * I/O failures throw {@link java.io.UncheckedIOException} instead, and misuses of the API, such as modifying
 * an element that does not exist, throw {@link IllegalStateException}.
 */
public class VDomException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public VDomException(String message, Throwable cause) {
        super(message, cause);
    }
}
