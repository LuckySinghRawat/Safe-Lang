package com.safelang.core;

/**
 * Every lexical category produced by {@link Lexer}.
 */
public enum TokenType {

    // Keywords
    SAFELET,
    SAFEPRINT,
    SAFEIF,
    SAFEELSE,
    SAFEWHILE,
    SAFEINPUT,
    TYPE_INT,
    TYPE_STR,

    // Literals
    ID,
    NUMBER,
    STRING,

    // Operators
    PLUS,
    MUL,
    DIV,
    MINUS,
    ASSIGN,

    // Comparison
    GT,
    LT,
    GTE,
    LTE,
    EQ,
    NEQ,

    // Grouping
    LPAREN,
    RPAREN,
    LBRACE,
    RBRACE,

    // Special
    EOF;

    /**
     * Maps a source spelling to its token type.
     *
     * @param value raw token text
     * @return the matching type, or {@link #EOF} when the text is not recognised
     */
    public static TokenType fromValue(String value) {
        switch (value) {
            case "Safelet":
                return SAFELET;
            case "Safeprint":
                return SAFEPRINT;
            case "Safeif":
                return SAFEIF;
            case "Safeelse":
                return SAFEELSE;
            case "Safewhile":
                return SAFEWHILE;
            case "safeinput":
                return SAFEINPUT;
            case "int":
                return TYPE_INT;
            case "str":
                return TYPE_STR;
            case "+":
                return PLUS;
            case "-":
                return MINUS;
            case "*":
                return MUL;
            case "/":
                return DIV;
            case "=":
                return ASSIGN;
            case "==":
                return EQ;
            case "!=":
                return NEQ;
            case "<":
                return LT;
            case ">":
                return GT;
            case "<=":
                return LTE;
            case ">=":
                return GTE;
            case "(":
                return LPAREN;
            case ")":
                return RPAREN;
            case "{":
                return LBRACE;
            case "}":
                return RBRACE;
            default:
                if (value.matches("\\d+")) {
                    return NUMBER;
                }
                if (value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                    return ID;
                }
                return EOF;
        }
    }
}
