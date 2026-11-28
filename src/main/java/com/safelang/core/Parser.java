package com.safelang.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Recursive-descent parser that evaluates a token stream directly.
 *
 * <p>Each instance owns all of its state, so parser runs are isolated and thread-safe.
 * Execution is bounded by {@link ExecutionConfig}: steps, nesting depth, wall time and
 * an optional cancellation signal.</p>
 */
public final class Parser {

    private final List<Token> tokens;
    private final ExecutionConfig config;
    private final long timeoutNanos;
    private long startNanos;
    private long elapsedNanos;

    private int pos;
    private Token currentToken;

    private final Map<String, Object> memory = new HashMap<>();
    private final Map<String, String> varTypes = new HashMap<>();   // "int" or "str"
    private final Map<String, Integer> varLimits = new HashMap<>();  // buffer size limit
    private final StringBuilder output = new StringBuilder();

    private long stepsExecuted;
    private int depth;
    private int peakNestingDepth;
    private int variablesAllocated;

    public Parser(List<Token> tokens) {
        this(tokens, ExecutionConfig.DEFAULT);
    }

    public Parser(List<Token> tokens, ExecutionConfig config) {
        Objects.requireNonNull(tokens, "tokens");
        if (tokens.isEmpty()) {
            throw new IllegalArgumentException("token list must contain EOF");
        }
        this.tokens = List.copyOf(tokens);
        this.config = Objects.requireNonNull(config, "config");
        this.timeoutNanos = TimeUnit.MILLISECONDS.toNanos(config.timeoutMillis());
        currentToken = tokens.get(0);
    }

    private void eat(TokenType type) {
        if (currentToken.type() != type) {
            throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX,
                    "Unexpected token " + currentToken.type() + ", expected " + type, currentToken);
        }
        pos++;
        if (pos < tokens.size()) {
            currentToken = tokens.get(pos);
        }
    }

    private Token peek() {
        return pos + 1 < tokens.size()
                ? tokens.get(pos + 1)
                : new Token(TokenType.EOF, "", currentToken.line(), currentToken.column());
    }

    /** Counts one step and enforces the step budget, cancellation and wall-clock limit. */
    private void poll(Token at) {
        stepsExecuted++;
        if (stepsExecuted > config.maxSteps()) {
            throw limit("Step limit exceeded (" + config.maxSteps() + ")", at);
        }
        if (config.cancelSignal().getAsBoolean()) {
            throw limit("Execution cancelled", at);
        }
        if (System.nanoTime() - startNanos > timeoutNanos) {
            throw limit("Execution timed out (" + config.timeoutMillis() + " ms)", at);
        }
    }

    private void enterNesting() {
        if (++depth > config.maxNestingDepth()) {
            depth--;
            throw limit("Nesting depth limit exceeded (" + config.maxNestingDepth() + ")", currentToken);
        }
        peakNestingDepth = Math.max(peakNestingDepth, depth);
    }

    private void exitNesting() {
        depth--;
    }

    // factor -> NUMBER | ID | LPAREN expr RPAREN | MINUS factor
    private int factor() {
        enterNesting();
        try {
            Token t = currentToken;

            if (t.type() == TokenType.NUMBER) {
                eat(TokenType.NUMBER);
                return parseInt(t);
            }

            if (t.type() == TokenType.ID) {
                eat(TokenType.ID);
                if (!memory.containsKey(t.value())) {
                    throw SafeLangException.at(SafeLangException.ErrorCode.NAME,
                            "Undefined variable: " + t.value(), t);
                }
                Object val = memory.get(t.value());
                if (!(val instanceof Integer)) {
                    throw SafeLangException.at(SafeLangException.ErrorCode.TYPE,
                            "Type mismatch: expected integer but got string for variable " + t.value(), t);
                }
                return (Integer) val;
            }

            if (t.type() == TokenType.LPAREN) {
                eat(TokenType.LPAREN);
                int result = expr();
                eat(TokenType.RPAREN);
                return result;
            }

            if (t.type() == TokenType.MINUS) {
                eat(TokenType.MINUS);
                return negate(factor(), t);
            }

            throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX, "Invalid factor: " + t.type(), t);
        } finally {
            exitNesting();
        }
    }

    // term -> factor ((*|/) factor)*
    private int term() {
        int result = factor();

        while (currentToken.type() == TokenType.MUL || currentToken.type() == TokenType.DIV) {
            Token op = currentToken;
            poll(op);
            eat(op.type());
            int right = factor();
            result = op.type() == TokenType.MUL
                    ? multiply(result, right, op)
                    : divide(result, right, op);
        }
        return result;
    }

    // expr -> term ((+|-) term)*
    private int expr() {
        int result = term();

        while (currentToken.type() == TokenType.PLUS || currentToken.type() == TokenType.MINUS) {
            Token op = currentToken;
            poll(op);
            eat(op.type());
            int right = term();
            result = op.type() == TokenType.PLUS
                    ? add(result, right, op)
                    : subtract(result, right, op);
        }
        return result;
    }

    // condition -> expr ((> | < | >= | <= | == | !=) expr)?
    private boolean condition() {
        int left = expr();
        Token op = currentToken;
        return switch (op.type()) {
            case GT -> {
                eat(TokenType.GT);
                yield left > expr();
            }
            case LT -> {
                eat(TokenType.LT);
                yield left < expr();
            }
            case GTE -> {
                eat(TokenType.GTE);
                yield left >= expr();
            }
            case LTE -> {
                eat(TokenType.LTE);
                yield left <= expr();
            }
            case EQ -> {
                eat(TokenType.EQ);
                yield left == expr();
            }
            case NEQ -> {
                eat(TokenType.NEQ);
                yield left != expr();
            }
            default -> left != 0;
        };
    }

    // block -> LBRACE statement* RBRACE
    private void block() {
        eat(TokenType.LBRACE);
        enterNesting();
        try {
            while (currentToken.type() != TokenType.RBRACE && currentToken.type() != TokenType.EOF) {
                statement();
            }
            eat(TokenType.RBRACE);
        } finally {
            exitNesting();
        }
    }

    // Skip a block without executing (for false branches)
    private void skipBlock() {
        eat(TokenType.LBRACE);
        int nesting = 1;
        while (nesting > 0 && currentToken.type() != TokenType.EOF) {
            poll(currentToken);
            if (currentToken.type() == TokenType.LBRACE) {
                nesting++;
            }
            if (currentToken.type() == TokenType.RBRACE) {
                nesting--;
            }
            if (nesting > 0) {
                pos++;
                currentToken = tokens.get(pos);
            }
        }
        eat(TokenType.RBRACE);
    }

    // statement
    private void statement() {
        poll(currentToken);

        // Safelet x = expr | (int/str) safeinput(...)
        if (currentToken.type() == TokenType.SAFELET) {
            eat(TokenType.SAFELET);
            Token nameToken = currentToken;
            String varName = nameToken.value();
            eat(TokenType.ID);
            eat(TokenType.ASSIGN);

            // Check for typed safeinput: (int/str) safeinput(...)
            if (currentToken.type() == TokenType.LPAREN
                    && (peek().type() == TokenType.TYPE_INT || peek().type() == TokenType.TYPE_STR)) {

                eat(TokenType.LPAREN);
                TokenType type = currentToken.type();
                eat(type); // TYPE_INT or TYPE_STR
                eat(TokenType.RPAREN);

                if (currentToken.type() != TokenType.SAFEINPUT) {
                    throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX,
                            "Expected safeinput after type cast", currentToken);
                }
                eat(TokenType.SAFEINPUT);
                eat(TokenType.LPAREN);

                if (type == TokenType.TYPE_STR) {
                    if (currentToken.type() == TokenType.NUMBER) {
                        // (str) safeinput(5) -> declare with buffer limit, no value yet
                        int limit = parseInt(currentToken);
                        eat(TokenType.NUMBER);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "str");
                        varLimits.put(varName, limit);
                        memory.put(varName, ""); // empty until assigned

                    } else if (currentToken.type() == TokenType.STRING) {
                        // (str) safeinput("Delhi") -> assign default string directly
                        String defStr = currentToken.value();
                        eat(TokenType.STRING);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "str");
                        varLimits.put(varName, defStr.length()); // limit = length of default
                        memory.put(varName, defStr);
                        output.append("Input accepted: ").append(defStr).append("\n");

                    } else {
                        throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX,
                                "str safeinput expects number limit or default string", currentToken);
                    }

                } else if (type == TokenType.TYPE_INT) {
                    if (currentToken.type() == TokenType.NUMBER) {
                        // (int) safeinput(3) -> declare with digit limit, no value yet
                        int limit = parseInt(currentToken);
                        eat(TokenType.NUMBER);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "int");
                        varLimits.put(varName, limit);
                        memory.put(varName, 0); // default until assigned

                    } else {
                        throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX,
                                "int safeinput expects a number limit", currentToken);
                    }
                } else {
                    throw SafeLangException.at(SafeLangException.ErrorCode.TYPE, "Type not specified", currentToken);
                }

            } else {
                // Normal: Safelet x = expr
                int value = expr();
                memory.put(varName, value);
                varTypes.put(varName, "int");
            }
            variablesAllocated++;

        }

        // Safeprint expr | string_var
        else if (currentToken.type() == TokenType.SAFEPRINT) {
            eat(TokenType.SAFEPRINT);

            // Check if printing a string variable
            if (currentToken.type() == TokenType.ID && memory.get(currentToken.value()) instanceof String) {
                String varName = currentToken.value();
                eat(TokenType.ID);
                output.append(memory.get(varName)).append("\n");
            } else {
                int value = expr();
                output.append(value).append("\n");
            }
        }

        // Safeif condition { ... } Safeelse { ... }
        else if (currentToken.type() == TokenType.SAFEIF) {
            eat(TokenType.SAFEIF);
            boolean cond = condition();

            if (cond) {
                block();
                // Skip else block if present
                if (currentToken.type() == TokenType.SAFEELSE) {
                    eat(TokenType.SAFEELSE);
                    skipBlock();
                }
            } else {
                skipBlock();
                // Execute else block if present
                if (currentToken.type() == TokenType.SAFEELSE) {
                    eat(TokenType.SAFEELSE);
                    block();
                }
            }
        }

        // Safewhile condition { ... }
        else if (currentToken.type() == TokenType.SAFEWHILE) {
            eat(TokenType.SAFEWHILE);
            int condStart = pos; // Save position to loop back to

            while (true) {
                // Reset to condition start
                pos = condStart;
                currentToken = tokens.get(pos);
                poll(currentToken);

                boolean cond = condition();
                if (!cond) {
                    skipBlock();
                    break;
                }
                block();
            }
        }

        // Variable reassignment: x = expr  OR  x = "string"
        else if (currentToken.type() == TokenType.ID) {
            Token nameToken = currentToken;
            String varName = nameToken.value();
            eat(TokenType.ID);
            eat(TokenType.ASSIGN);

            if (!memory.containsKey(varName)) {
                throw SafeLangException.at(SafeLangException.ErrorCode.NAME,
                        "Undefined variable: " + varName + ". Use 'Safelet' to declare first.", nameToken);
            }

            // String assignment: x = "value"
            if (currentToken.type() == TokenType.STRING) {
                Token valueToken = currentToken;
                String strVal = valueToken.value();
                eat(TokenType.STRING);

                // Check type compatibility
                String declaredType = varTypes.get(varName);
                if ("int".equals(declaredType)) {
                    throw SafeLangException.at(SafeLangException.ErrorCode.TYPE,
                            "Type mismatch: cannot assign string to int variable " + varName, valueToken);
                }

                // Check buffer overflow
                if (varLimits.containsKey(varName)) {
                    int limit = varLimits.get(varName);
                    if (strVal.length() > limit) {
                        throw SafeLangException.at(SafeLangException.ErrorCode.TYPE,
                                "Error: characters are more than " + limit + ", buffer overflow protected", valueToken);
                    }
                }

                memory.put(varName, strVal);
                output.append("Input accepted: ").append(strVal).append("\n");

            } else {
                // Integer expression assignment
                int value = expr();

                // Check type compatibility
                String declaredType = varTypes.get(varName);
                if ("str".equals(declaredType)) {
                    throw SafeLangException.at(SafeLangException.ErrorCode.TYPE,
                            "Type mismatch: cannot assign integer to str variable " + varName, nameToken);
                }

                // Check digit limit for int safeinput variables
                if (varLimits.containsKey(varName) && "int".equals(declaredType)) {
                    int limit = varLimits.get(varName);
                    if (String.valueOf(Math.abs((long) value)).length() > limit) {
                        throw SafeLangException.at(SafeLangException.ErrorCode.TYPE,
                                "Error: invalid integer or size exceeded", nameToken);
                    }
                }

                memory.put(varName, value);
            }
        }

        else {
            throw SafeLangException.at(SafeLangException.ErrorCode.SYNTAX,
                    "Invalid statement starting with: " + currentToken.type() + " (" + currentToken.value() + ")",
                    currentToken);
        }
    }

    // program
    public void parse() {
        startNanos = System.nanoTime();
        try {
            while (currentToken.type() != TokenType.EOF) {
                statement();
            }
        } finally {
            elapsedNanos = System.nanoTime() - startNanos;
        }
    }

    public String getOutput() {
        return output.toString();
    }

    public ExecutionStats getStats() {
        return new ExecutionStats(stepsExecuted, peakNestingDepth, variablesAllocated, elapsedNanos / 1_000_000);
    }

    private static int parseInt(Token token) {
        try {
            return Integer.parseInt(token.value());
        } catch (NumberFormatException e) {
            throw SafeLangException.at(SafeLangException.ErrorCode.ARITHMETIC,
                    "Integer literal out of 32-bit signed range: " + token.value(), token);
        }
    }

    private static int add(int a, int b, Token op) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException e) {
            throw overflow(op);
        }
    }

    private static int subtract(int a, int b, Token op) {
        try {
            return Math.subtractExact(a, b);
        } catch (ArithmeticException e) {
            throw overflow(op);
        }
    }

    private static int multiply(int a, int b, Token op) {
        try {
            return Math.multiplyExact(a, b);
        } catch (ArithmeticException e) {
            throw overflow(op);
        }
    }

    private static int negate(int a, Token op) {
        try {
            return Math.negateExact(a);
        } catch (ArithmeticException e) {
            throw overflow(op);
        }
    }

    private static int divide(int dividend, int divisor, Token op) {
        if (divisor == 0) {
            throw SafeLangException.at(SafeLangException.ErrorCode.ARITHMETIC, "Division by zero", op);
        }
        if (dividend == Integer.MIN_VALUE && divisor == -1) {
            throw overflow(op);
        }
        return dividend / divisor;
    }

    private static SafeLangException overflow(Token op) {
        return SafeLangException.at(SafeLangException.ErrorCode.ARITHMETIC,
                "Integer overflow in '" + op.value() + "'", op);
    }

    private static SafeLangException limit(String message, Token at) {
        return SafeLangException.at(SafeLangException.ErrorCode.LIMIT, message, at);
    }
}
