package com.safelang;

import com.safelang.core.Lexer;
import com.safelang.core.Parser;
import com.safelang.core.Token;
import com.safelang.core.TokenType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Phase 1 smoke test: the lexer and parser must be constructible and usable
 * through their public API without changing language behaviour.
 */
class SmokeTest {

    @Test
    void lexerInstantiatesAndTokenizes() {
        Lexer lexer = assertDoesNotThrow(() -> new Lexer("Safelet x = 10"));
        List<Token> tokens = assertDoesNotThrow(lexer::tokenize);

        assertNotNull(tokens);
        assertEquals(5, tokens.size(), "SAFELET, ID, ASSIGN, NUMBER, EOF");
        assertEquals(TokenType.SAFELET, tokens.get(0).getType());
        assertEquals("Safelet", tokens.get(0).getValue());
        assertEquals("KEYWORD", tokens.get(0).getCategory());
        assertEquals(TokenType.EOF, tokens.get(tokens.size() - 1).getType());
    }

    @Test
    void parserInstantiatesAndExecutes() {
        List<Token> tokens = new Lexer("Safeprint 1 + 2").tokenize();
        Parser parser = assertDoesNotThrow(() -> new Parser(tokens));

        assertDoesNotThrow(parser::parse);
        assertEquals("3\n", parser.getOutput());
    }
}
