package com.safelang.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Character-by-character scanner that turns Safe-Lang source text into {@link Token}s.
 */
public final class Lexer {

    private final String input;
    private int pos;
    private char currChar;

    public Lexer(String input) {
        this.input = input;
        currChar = input.length() > 0 ? input.charAt(0) : '\0';
    }

    private void advance() {
        pos++;
        currChar = input.length() > pos ? input.charAt(pos) : '\0';
    }

    private char peek() {
        int nextPos = pos + 1;
        return input.length() > nextPos ? input.charAt(nextPos) : '\0';
    }

    private void skipWhiteSpace() {
        while (Character.isWhitespace(currChar)) {
            advance();
        }
    }

    private void skipComment() {
        // Skip from // to end of line
        while (currChar != '\n' && currChar != '\0') {
            advance();
        }
    }

    private String number() {
        StringBuilder sb = new StringBuilder();
        while (Character.isDigit(currChar)) {
            sb.append(currChar);
            advance();
        }
        return sb.toString();
    }

    private String identifier() {
        StringBuilder sb = new StringBuilder();
        while (Character.isLetterOrDigit(currChar) || currChar == '_') {
            sb.append(currChar);
            advance();
        }
        return sb.toString();
    }

    /**
     * Scans the whole input and returns the token list, always terminated by {@link TokenType#EOF}.
     */
    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();

        while (currChar != '\0') {
            // Skip whitespace
            if (Character.isWhitespace(currChar)) {
                skipWhiteSpace();
                continue;
            }

            // Skip comments: // until end of line
            if (currChar == '/' && peek() == '/') {
                skipComment();
                continue;
            }

            // Numbers
            if (Character.isDigit(currChar)) {
                tokens.add(new Token(TokenType.NUMBER, number()));
                continue;
            }

            // Strings
            if (currChar == '"') {
                advance();
                StringBuilder str = new StringBuilder();
                while (currChar != '"' && currChar != '\0') {
                    str.append(currChar);
                    advance();
                }
                if (currChar == '"') {
                    advance();
                }
                tokens.add(new Token(TokenType.STRING, str.toString()));
                continue;
            }

            // Identifiers and keywords
            if (Character.isLetter(currChar) || currChar == '_') {
                String id = identifier();
                switch (id) {
                    case "Safelet":
                        tokens.add(new Token(TokenType.SAFELET, id));
                        break;
                    case "Safeprint":
                        tokens.add(new Token(TokenType.SAFEPRINT, id));
                        break;
                    case "Safeif":
                        tokens.add(new Token(TokenType.SAFEIF, id));
                        break;
                    case "Safeelse":
                        tokens.add(new Token(TokenType.SAFEELSE, id));
                        break;
                    case "Safewhile":
                        tokens.add(new Token(TokenType.SAFEWHILE, id));
                        break;
                    case "safeinput":
                        tokens.add(new Token(TokenType.SAFEINPUT, id));
                        break;
                    case "int":
                        tokens.add(new Token(TokenType.TYPE_INT, id));
                        break;
                    case "str":
                        tokens.add(new Token(TokenType.TYPE_STR, id));
                        break;
                    default:
                        tokens.add(new Token(TokenType.ID, id));
                        break;
                }
                continue;
            }

            // Two-character operators (check before single-char)
            if (currChar == '>' && peek() == '=') {
                tokens.add(new Token(TokenType.GTE, ">="));
                advance();
                advance();
                continue;
            }
            if (currChar == '<' && peek() == '=') {
                tokens.add(new Token(TokenType.LTE, "<="));
                advance();
                advance();
                continue;
            }
            if (currChar == '=' && peek() == '=') {
                tokens.add(new Token(TokenType.EQ, "=="));
                advance();
                advance();
                continue;
            }
            if (currChar == '!' && peek() == '=') {
                tokens.add(new Token(TokenType.NEQ, "!="));
                advance();
                advance();
                continue;
            }

            // Single-character tokens
            switch (currChar) {
                case '+':
                    tokens.add(new Token(TokenType.PLUS, "+"));
                    break;
                case '-':
                    tokens.add(new Token(TokenType.MINUS, "-"));
                    break;
                case '*':
                    tokens.add(new Token(TokenType.MUL, "*"));
                    break;
                case '/':
                    tokens.add(new Token(TokenType.DIV, "/"));
                    break;
                case '=':
                    tokens.add(new Token(TokenType.ASSIGN, "="));
                    break;
                case '>':
                    tokens.add(new Token(TokenType.GT, ">"));
                    break;
                case '<':
                    tokens.add(new Token(TokenType.LT, "<"));
                    break;
                case '(':
                    tokens.add(new Token(TokenType.LPAREN, "("));
                    break;
                case ')':
                    tokens.add(new Token(TokenType.RPAREN, ")"));
                    break;
                case '{':
                    tokens.add(new Token(TokenType.LBRACE, "{"));
                    break;
                case '}':
                    tokens.add(new Token(TokenType.RBRACE, "}"));
                    break;
                default:
                    throw new RuntimeException("Invalid Character: " + currChar);
            }
            advance();
        }

        tokens.add(new Token(TokenType.EOF, ""));
        return tokens;
    }
}
