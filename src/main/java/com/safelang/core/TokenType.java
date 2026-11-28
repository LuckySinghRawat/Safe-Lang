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
}
