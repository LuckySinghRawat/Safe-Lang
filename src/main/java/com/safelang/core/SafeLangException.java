package com.safelang.core;

/**
 * Every expected failure in the Safe-Lang pipeline: lexical, syntax, type, name,
 * arithmetic or sandbox limit. Messages carry 1-indexed source coordinates.
 */
public final class SafeLangException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum ErrorCode {
        LEXICAL,
        SYNTAX,
        TYPE,
        NAME,
        ARITHMETIC,
        LIMIT
    }

    private final ErrorCode code;
    private final int line;
    private final int column;

    private SafeLangException(ErrorCode code, String message, int line, int column) {
        super("[" + code + "] line " + line + ":" + column + ": " + message);
        this.code = code;
        this.line = line;
        this.column = column;
    }

    public static SafeLangException at(ErrorCode code, String message, Token token) {
        return new SafeLangException(code, message, token.line(), token.column());
    }

    public static SafeLangException lexical(String message, int line, int column) {
        return new SafeLangException(ErrorCode.LEXICAL, message, line, column);
    }

    public ErrorCode code() {
        return code;
    }

    public int line() {
        return line;
    }

    public int column() {
        return column;
    }
}
