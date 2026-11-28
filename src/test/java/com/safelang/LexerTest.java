package com.safelang;

import com.safelang.core.Lexer;
import com.safelang.core.SafeLangException;
import com.safelang.core.Token;
import com.safelang.core.TokenType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Phase 2: tokens carry 1-indexed source coordinates and lexical failures are typed.
 */
class LexerTest {

    @Test
    void tracksOneIndexedCoordinatesOnOneLine() {
        List<Token> tokens = new Lexer("Safelet x = 10").tokenize();

        assertAll(
                () -> assertAt(tokens.get(0), TokenType.SAFELET, "Safelet", 1, 1),
                () -> assertAt(tokens.get(1), TokenType.ID, "x", 1, 9),
                () -> assertAt(tokens.get(2), TokenType.ASSIGN, "=", 1, 11),
                () -> assertAt(tokens.get(3), TokenType.NUMBER, "10", 1, 13),
                () -> assertAt(tokens.get(4), TokenType.EOF, "", 1, 15)
        );
    }

    @Test
    void tracksCoordinatesAcrossLfAndCrLf() {
        List<Token> tokens = new Lexer("Safelet a = 1\r\nSafelet b = 2\nSafeprint b").tokenize();

        assertAll(
                () -> assertAt(tokens.get(0), TokenType.SAFELET, "Safelet", 1, 1),
                () -> assertAt(tokens.get(4), TokenType.SAFELET, "Safelet", 2, 1),
                () -> assertAt(tokens.get(8), TokenType.SAFEPRINT, "Safeprint", 3, 1),
                () -> assertAt(tokens.get(9), TokenType.ID, "b", 3, 11)
        );
    }

    @Test
    void skipsCommentsWithoutConsumingCoordinates() {
        List<Token> leading = new Lexer("// header\nSafelet x = 1").tokenize();
        List<Token> inline = new Lexer("Safelet x = 1 // trailing\nSafeprint x").tokenize();

        assertAll(
                () -> assertAt(leading.get(0), TokenType.SAFELET, "Safelet", 2, 1),
                () -> assertAt(inline.get(0), TokenType.SAFELET, "Safelet", 1, 1),
                () -> assertAt(inline.get(4), TokenType.SAFEPRINT, "Safeprint", 2, 1)
        );
    }

    @Test
    void recordsStringLiteralStartCoordinates() {
        List<Token> tokens = new Lexer("Safelet s = \"hi\"").tokenize();

        assertAt(tokens.get(3), TokenType.STRING, "hi", 1, 13);
    }

    @Test
    void unicodeIdentifiersAreLexedAsIds() {
        List<Token> tokens = new Lexer("Safelet caf\u00e9 = 1\nSafeprint 2147483647 + 1").tokenize();

        assertAll(
                () -> assertAt(tokens.get(1), TokenType.ID, "caf\u00e9", 1, 9),
                () -> assertAt(tokens.get(4), TokenType.SAFEPRINT, "Safeprint", 2, 1)
        );
    }

    @Test
    void stripsLeadingUtf8Bom() {
        List<Token> tokens = new Lexer("\uFEFFSafelet x = 1").tokenize();

        assertAll(
                () -> assertAt(tokens.get(0), TokenType.SAFELET, "Safelet", 1, 1),
                () -> assertAt(tokens.get(1), TokenType.ID, "x", 1, 9)
        );
    }

    @Test
    void unterminatedStringFailsAtItsOpeningQuote() {
        SafeLangException error = assertThrows(SafeLangException.class,
                () -> new Lexer("Safelet s = \"hi").tokenize());

        assertAll(
                () -> assertEquals(SafeLangException.ErrorCode.LEXICAL, error.code()),
                () -> assertEquals(1, error.line()),
                () -> assertEquals(13, error.column())
        );
    }

    @Test
    void invalidCharacterFailsWithItsCoordinates() {
        SafeLangException error = assertThrows(SafeLangException.class,
                () -> new Lexer("Safelet x = 1\n@").tokenize());

        assertAll(
                () -> assertEquals(SafeLangException.ErrorCode.LEXICAL, error.code()),
                () -> assertEquals(2, error.line()),
                () -> assertEquals(1, error.column())
        );
    }

    private static void assertAt(Token token, TokenType type, String value, int line, int column) {
        assertAll(
                () -> assertEquals(type, token.type()),
                () -> assertEquals(value, token.value()),
                () -> assertEquals(line, token.line()),
                () -> assertEquals(column, token.column())
        );
    }
}
