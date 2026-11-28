package com.safelang.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Character-by-character scanner that turns Safe-Lang source text into {@link Token}s.
 *
 * <p>All state is per-instance, so concurrent lexers never share anything.</p>
 */
public final class Lexer {

    private final String input;
    private int pos;
    private int line = 1;
    private int column = 1;
    private char currChar;

    public Lexer(String input) {
        String source = Objects.requireNonNull(input, "input");
        this.input = source.startsWith("\uFEFF") ? source.substring(1) : source;
        currChar = this.input.isEmpty() ? '\0' : this.input.charAt(0);
    }

    private void advance() {
        char consumed = currChar;
        if (consumed == '\0') {
            return;
        }
        if (consumed == '\n') {
            line++;
            column = 1;
        } else if (consumed == '\r') {
            line++;
            column = 1;
            // Treat \r\n as one newline.
            if (pos + 1 < input.length() && input.charAt(pos + 1) == '\n') {
                pos++;
            }
        } else {
            column++;
        }
        pos++;
        currChar = pos < input.length() ? input.charAt(pos) : '\0';
    }

    private char peek() {
        int nextPos = pos + 1;
        return nextPos < input.length() ? input.charAt(nextPos) : '\0';
    }

    private void skipWhiteSpace() {
        while (Character.isWhitespace(currChar)) {
            advance();
        }
    }

    private void skipComment() {
        while (currChar != '\n' && currChar != '\r' && currChar != '\0') {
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

    private Token identifier(int startLine, int startColumn) {
        StringBuilder sb = new StringBuilder();
        while (Character.isLetterOrDigit(currChar) || currChar == '_') {
            sb.append(currChar);
            advance();
        }
        String id = sb.toString();
        TokenType type = switch (id) {
            case "Safelet" -> TokenType.SAFELET;
            case "Safeprint" -> TokenType.SAFEPRINT;
            case "Safeif" -> TokenType.SAFEIF;
            case "Safeelse" -> TokenType.SAFEELSE;
            case "Safewhile" -> TokenType.SAFEWHILE;
            case "safeinput" -> TokenType.SAFEINPUT;
            case "int" -> TokenType.TYPE_INT;
            case "str" -> TokenType.TYPE_STR;
            default -> TokenType.ID;
        };
        return new Token(type, id, startLine, startColumn);
    }

    /**
     * Scans the whole input and returns the token list, always terminated by {@link TokenType#EOF}.
     */
    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();

        while (currChar != '\0') {
            if (Character.isWhitespace(currChar)) {
                skipWhiteSpace();
                continue;
            }
            if (currChar == '/' && peek() == '/') {
                skipComment();
                continue;
            }

            int startLine = line;
            int startColumn = column;

            if (Character.isDigit(currChar)) {
                tokens.add(new Token(TokenType.NUMBER, number(), startLine, startColumn));
                continue;
            }

            if (currChar == '"') {
                advance();
                StringBuilder str = new StringBuilder();
                while (currChar != '"' && currChar != '\0') {
                    str.append(currChar);
                    advance();
                }
                if (currChar == '\0') {
                    throw SafeLangException.lexical("Unterminated string literal", startLine, startColumn);
                }
                advance();
                tokens.add(new Token(TokenType.STRING, str.toString(), startLine, startColumn));
                continue;
            }

            if (Character.isLetter(currChar) || currChar == '_') {
                tokens.add(identifier(startLine, startColumn));
                continue;
            }

            if (currChar == '>' && peek() == '=') {
                advance();
                advance();
                tokens.add(new Token(TokenType.GTE, ">=", startLine, startColumn));
                continue;
            }
            if (currChar == '<' && peek() == '=') {
                advance();
                advance();
                tokens.add(new Token(TokenType.LTE, "<=", startLine, startColumn));
                continue;
            }
            if (currChar == '=' && peek() == '=') {
                advance();
                advance();
                tokens.add(new Token(TokenType.EQ, "==", startLine, startColumn));
                continue;
            }
            if (currChar == '!' && peek() == '=') {
                advance();
                advance();
                tokens.add(new Token(TokenType.NEQ, "!=", startLine, startColumn));
                continue;
            }

            TokenType type = switch (currChar) {
                case '+' -> TokenType.PLUS;
                case '-' -> TokenType.MINUS;
                case '*' -> TokenType.MUL;
                case '/' -> TokenType.DIV;
                case '=' -> TokenType.ASSIGN;
                case '>' -> TokenType.GT;
                case '<' -> TokenType.LT;
                case '(' -> TokenType.LPAREN;
                case ')' -> TokenType.RPAREN;
                case '{' -> TokenType.LBRACE;
                case '}' -> TokenType.RBRACE;
                default -> throw SafeLangException.lexical("Invalid character: '" + currChar + "'", line, column);
            };
            tokens.add(new Token(type, String.valueOf(currChar), startLine, startColumn));
            advance();
        }

        tokens.add(new Token(TokenType.EOF, "", line, column));
        return tokens;
    }
}
