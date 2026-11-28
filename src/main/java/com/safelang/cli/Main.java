package com.safelang.cli;

import com.safelang.core.Lexer;
import com.safelang.core.Parser;
import com.safelang.core.SafeLangException;
import com.safelang.core.Token;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * Command-line runner: reads a Safe-Lang program, prints the token stream and executes it.
 */
public final class Main {

    private static final String DEFAULT_PROGRAM = "examples/demo.sl";

    private Main() {
    }

    public static void main(String[] args) {
        String filePath = args.length > 0 ? args[0] : DEFAULT_PROGRAM;
        String sourceCode;

        try {
            sourceCode = Files.readString(Path.of(filePath), StandardCharsets.UTF_8);
        } catch (IOException | InvalidPathException e) {
            System.out.println("Error reading file: " + e.getMessage());
            return;
        }

        try {
            List<Token> tokens = new Lexer(sourceCode).tokenize();

            System.out.println("------------Tokens----------------");
            for (Token t : tokens) {
                System.out.println(t.category() + ": " + t.value());
            }
            System.out.println("------------Execution-------------");
            Parser parser = new Parser(tokens);
            parser.parse();
            System.out.print(parser.getOutput());
        } catch (SafeLangException e) {
            System.out.println(e.getMessage());
        }
    }
}
