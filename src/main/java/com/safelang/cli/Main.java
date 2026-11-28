package com.safelang.cli;

import com.safelang.core.Lexer;
import com.safelang.core.Parser;
import com.safelang.core.Token;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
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
        StringBuilder program = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
            String line;

            while ((line = reader.readLine()) != null) {
                program.append(line).append("\n");
            }
        } catch (IOException e) {
            System.out.println("Error reading file: " + e.getMessage());
            return;
        }

        String sourceCode = program.toString();

        Lexer lexer = new Lexer(sourceCode);

        System.out.println("------------Tokens----------------");
        List<Token> tokens = lexer.tokenize();
        for (Token t : tokens) {
            System.out.println(t.getCategory() + ": " + t.getValue());
        }
        System.out.println("------------Execution-------------");
        Parser parser = new Parser(tokens);
        parser.parse();
    }
}
