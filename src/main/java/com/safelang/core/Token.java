package com.safelang.core;

import java.util.Objects;

/**
 * A single lexical unit produced by {@link Lexer}.
 *
 * @param line   1-indexed line of the token's first character
 * @param column 1-indexed column of the token's first character
 */
public record Token(TokenType type, String value, int line, int column) {

    public Token {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
        if (line < 1 || column < 1) {
            throw new IllegalArgumentException("line and column are 1-indexed");
        }
    }

    /**
     * Human-readable category used by the CLI token dump and the IDE token table.
     */
    public String category() {
        return switch (type) {
            case SAFELET, SAFEPRINT, SAFEIF, SAFEELSE, SAFEWHILE, SAFEINPUT, TYPE_INT, TYPE_STR -> "KEYWORD";
            case PLUS, MINUS, MUL, DIV, ASSIGN -> "OPERATOR";
            case GT, LT, GTE, LTE, EQ, NEQ -> "COMPARISON";
            case LPAREN, RPAREN, LBRACE, RBRACE -> "GROUPING";
            case ID -> "IDENTIFIER";
            case NUMBER, STRING -> "LITERAL";
            case EOF -> "EOF";
        };
    }

    @Override
    public String toString() {
        return type + ": " + value + " @" + line + ":" + column;
    }
}
