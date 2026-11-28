package com.safelang.core;

import java.util.Objects;

/**
 * A single lexical unit produced by {@link Lexer}.
 */
public final class Token {

    private final TokenType type;
    private final String value;

    public Token(TokenType type, String value) {
        this.type = Objects.requireNonNull(type, "type");
        this.value = Objects.requireNonNull(value, "value");
    }

    public TokenType getType() {
        return type;
    }

    public String getValue() {
        return value;
    }

    /**
     * Human-readable category used by the CLI token dump and the IDE token table.
     */
    public String getCategory() {
        switch (type) {
            case SAFELET:
            case SAFEPRINT:
            case SAFEIF:
            case SAFEELSE:
            case SAFEWHILE:
            case SAFEINPUT:
            case TYPE_INT:
            case TYPE_STR:
                return "KEYWORD";

            case PLUS:
            case MINUS:
            case MUL:
            case DIV:
            case ASSIGN:
                return "OPERATOR";

            case GT:
            case LT:
            case GTE:
            case LTE:
            case EQ:
            case NEQ:
                return "COMPARISON";

            case LPAREN:
            case RPAREN:
            case LBRACE:
            case RBRACE:
                return "GROUPING";

            case ID:
                return "IDENTIFIER";

            case NUMBER:
            case STRING:
                return "LITERAL";

            case EOF:
                return "EOF";

            default:
                return "UNKNOWN";
        }
    }

    @Override
    public String toString() {
        return type + ": " + value;
    }
}
