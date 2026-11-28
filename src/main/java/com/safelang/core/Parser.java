package com.safelang.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Recursive-descent parser that evaluates a token stream directly.
 *
 * <p>The grammar and evaluation order are unchanged from the original implementation:
 * there is no AST and no separate semantic-analysis pass.</p>
 */
public final class Parser {

    private final List<Token> tokens;
    private int pos;
    private Token currentToken;

    private final Map<String, Object> memory = new HashMap<>();
    private final Map<String, String> varTypes = new HashMap<>();   // "int" or "str"
    private final Map<String, Integer> varLimits = new HashMap<>();  // buffer size limit
    private final StringBuilder output = new StringBuilder();

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
        currentToken = tokens.get(pos);
    }

    private void eat(TokenType type) {
        if (currentToken.getType() == type) {
            pos++;
            if (pos < tokens.size()) {
                currentToken = tokens.get(pos);
            }
        } else {
            throw new RuntimeException("Unexpected token: " + currentToken.getType() + ", expected: " + type);
        }
    }

    private Token peek() {
        if (pos + 1 < tokens.size()) {
            return tokens.get(pos + 1);
        }
        return new Token(TokenType.EOF, "");
    }

    // factor -> NUMBER | ID | LPAREN expr RPAREN | MINUS factor
    private int factor() {
        Token t = currentToken;

        if (t.getType() == TokenType.NUMBER) {
            eat(TokenType.NUMBER);
            return Integer.parseInt(t.getValue());
        }

        if (t.getType() == TokenType.ID) {
            eat(TokenType.ID);
            if (!memory.containsKey(t.getValue())) {
                throw new RuntimeException("Undefined variable: " + t.getValue());
            }
            Object val = memory.get(t.getValue());
            if (!(val instanceof Integer)) {
                throw new RuntimeException("Type mismatch: Expected integer but got string for variable " + t.getValue());
            }
            return (Integer) val;
        }

        // Parenthesized expression
        if (t.getType() == TokenType.LPAREN) {
            eat(TokenType.LPAREN);
            int result = expr();
            eat(TokenType.RPAREN);
            return result;
        }

        // Unary minus
        if (t.getType() == TokenType.MINUS) {
            eat(TokenType.MINUS);
            return -factor();
        }

        throw new RuntimeException("Invalid factor: " + t.getType());
    }

    // term -> factor ((*|/) factor)*
    private int term() {
        int result = factor();

        while (currentToken.getType() == TokenType.MUL
                || currentToken.getType() == TokenType.DIV) {

            if (currentToken.getType() == TokenType.MUL) {
                eat(TokenType.MUL);
                result *= factor();
            } else {
                eat(TokenType.DIV);
                int divisor = factor();
                if (divisor == 0) {
                    throw new RuntimeException("Division by zero error");
                }
                result /= divisor;
            }
        }
        return result;
    }

    // expr -> term ((+|-) term)*
    private int expr() {
        int result = term();

        while (currentToken.getType() == TokenType.PLUS
                || currentToken.getType() == TokenType.MINUS) {

            if (currentToken.getType() == TokenType.PLUS) {
                eat(TokenType.PLUS);
                result += term();
            } else {
                eat(TokenType.MINUS);
                result -= term();
            }
        }
        return result;
    }

    // condition -> expr ((> | < | >= | <= | == | !=) expr)?
    private boolean condition() {
        int left = expr();

        if (currentToken.getType() == TokenType.GT) {
            eat(TokenType.GT);
            return left > expr();
        } else if (currentToken.getType() == TokenType.LT) {
            eat(TokenType.LT);
            return left < expr();
        } else if (currentToken.getType() == TokenType.GTE) {
            eat(TokenType.GTE);
            return left >= expr();
        } else if (currentToken.getType() == TokenType.LTE) {
            eat(TokenType.LTE);
            return left <= expr();
        } else if (currentToken.getType() == TokenType.EQ) {
            eat(TokenType.EQ);
            return left == expr();
        } else if (currentToken.getType() == TokenType.NEQ) {
            eat(TokenType.NEQ);
            return left != expr();
        }

        // No comparison operator - treat non-zero as true
        return left != 0;
    }

    // block -> LBRACE statement* RBRACE
    private void block() {
        eat(TokenType.LBRACE);
        while (currentToken.getType() != TokenType.RBRACE && currentToken.getType() != TokenType.EOF) {
            statement();
        }
        eat(TokenType.RBRACE);
    }

    // Skip a block without executing (for false branches)
    private void skipBlock() {
        eat(TokenType.LBRACE);
        int depth = 1;
        while (depth > 0 && currentToken.getType() != TokenType.EOF) {
            if (currentToken.getType() == TokenType.LBRACE) {
                depth++;
            }
            if (currentToken.getType() == TokenType.RBRACE) {
                depth--;
            }
            if (depth > 0) {
                pos++;
                currentToken = tokens.get(pos);
            }
        }
        eat(TokenType.RBRACE);
    }

    // statement
    private void statement() {
        // Safelet x = expr | (int/str) safeinput(...)
        if (currentToken.getType() == TokenType.SAFELET) {
            eat(TokenType.SAFELET);
            String varName = currentToken.getValue();
            eat(TokenType.ID);
            eat(TokenType.ASSIGN);

            // Check for typed safeinput: (int/str) safeinput(...)
            if (currentToken.getType() == TokenType.LPAREN
                    && (peek().getType() == TokenType.TYPE_INT || peek().getType() == TokenType.TYPE_STR)) {

                eat(TokenType.LPAREN);
                TokenType type = currentToken.getType();
                eat(type); // TYPE_INT or TYPE_STR
                eat(TokenType.RPAREN);

                if (currentToken.getType() != TokenType.SAFEINPUT) {
                    throw new RuntimeException("Syntax Error: expected safeinput after type cast");
                }
                eat(TokenType.SAFEINPUT);
                eat(TokenType.LPAREN);

                if (type == TokenType.TYPE_STR) {
                    if (currentToken.getType() == TokenType.NUMBER) {
                        // (str) safeinput(5) -> declare with buffer limit, no value yet
                        int limit = Integer.parseInt(currentToken.getValue());
                        eat(TokenType.NUMBER);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "str");
                        varLimits.put(varName, limit);
                        memory.put(varName, ""); // empty until assigned

                    } else if (currentToken.getType() == TokenType.STRING) {
                        // (str) safeinput("Delhi") -> assign default string directly
                        String defStr = currentToken.getValue();
                        eat(TokenType.STRING);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "str");
                        varLimits.put(varName, defStr.length()); // limit = length of default
                        memory.put(varName, defStr);
                        output.append("Input accepted: ").append(defStr).append("\n");

                    } else {
                        throw new RuntimeException("Syntax Error: str safeinput expects number limit or default string");
                    }

                } else if (type == TokenType.TYPE_INT) {
                    if (currentToken.getType() == TokenType.NUMBER) {
                        // (int) safeinput(3) -> declare with digit limit, no value yet
                        int limit = Integer.parseInt(currentToken.getValue());
                        eat(TokenType.NUMBER);
                        eat(TokenType.RPAREN);

                        varTypes.put(varName, "int");
                        varLimits.put(varName, limit);
                        memory.put(varName, 0); // default until assigned

                    } else {
                        throw new RuntimeException("Syntax Error: int safeinput expects a number limit");
                    }
                } else {
                    throw new RuntimeException("Type not specified");
                }

            } else {
                // Normal: Safelet x = expr
                int value = expr();
                memory.put(varName, value);
                varTypes.put(varName, "int");
            }
        }

        // Safeprint expr | string_var
        else if (currentToken.getType() == TokenType.SAFEPRINT) {
            eat(TokenType.SAFEPRINT);

            // Check if printing a string variable
            if (currentToken.getType() == TokenType.ID && memory.containsKey(currentToken.getValue())
                    && memory.get(currentToken.getValue()) instanceof String) {
                String varName = currentToken.getValue();
                eat(TokenType.ID);
                output.append(memory.get(varName)).append("\n");
            } else {
                int value = expr();
                output.append(value).append("\n");
            }
        }

        // Safeif condition { ... } Safeelse { ... }
        else if (currentToken.getType() == TokenType.SAFEIF) {
            eat(TokenType.SAFEIF);
            boolean cond = condition();

            if (cond) {
                block();
                // Skip else block if present
                if (currentToken.getType() == TokenType.SAFEELSE) {
                    eat(TokenType.SAFEELSE);
                    skipBlock();
                }
            } else {
                skipBlock();
                // Execute else block if present
                if (currentToken.getType() == TokenType.SAFEELSE) {
                    eat(TokenType.SAFEELSE);
                    block();
                }
            }
        }

        // Safewhile condition { ... }
        else if (currentToken.getType() == TokenType.SAFEWHILE) {
            eat(TokenType.SAFEWHILE);
            int condStart = pos; // Save position to loop back to

            while (true) {
                // Reset to condition start
                pos = condStart;
                currentToken = tokens.get(pos);

                boolean cond = condition();
                if (!cond) {
                    skipBlock();
                    break;
                }
                block();
            }
        }

        // Variable reassignment: x = expr  OR  x = "string"
        else if (currentToken.getType() == TokenType.ID) {
            String varName = currentToken.getValue();
            eat(TokenType.ID);
            eat(TokenType.ASSIGN);

            if (!memory.containsKey(varName)) {
                throw new RuntimeException("Undefined variable: " + varName + ". Use 'Safelet' to declare first.");
            }

            // String assignment: x = "value"
            if (currentToken.getType() == TokenType.STRING) {
                String strVal = currentToken.getValue();
                eat(TokenType.STRING);

                // Check type compatibility
                String declaredType = varTypes.get(varName);
                if (declaredType != null && declaredType.equals("int")) {
                    throw new RuntimeException("Type mismatch: cannot assign string to int variable " + varName);
                }

                // Check buffer overflow
                if (varLimits.containsKey(varName)) {
                    int limit = varLimits.get(varName);
                    if (strVal.length() > limit) {
                        throw new RuntimeException("Error: characters are more than " + limit + ", buffer overflow protected");
                    }
                }

                memory.put(varName, strVal);
                output.append("Input accepted: ").append(strVal).append("\n");

            } else {
                // Integer expression assignment
                int value = expr();

                // Check type compatibility
                String declaredType = varTypes.get(varName);
                if (declaredType != null && declaredType.equals("str")) {
                    throw new RuntimeException("Type mismatch: cannot assign integer to str variable " + varName);
                }

                // Check digit limit for int safeinput variables
                if (varLimits.containsKey(varName) && declaredType != null && declaredType.equals("int")) {
                    int limit = varLimits.get(varName);
                    if (String.valueOf(Math.abs(value)).length() > limit) {
                        throw new RuntimeException("Error: invalid integer or size exceeded");
                    }
                }

                memory.put(varName, value);
            }
        }

        else {
            throw new RuntimeException("Invalid statement starting with: " + currentToken.getType()
                    + " (" + currentToken.getValue() + ")");
        }
    }

    // program
    public void parse() {
        while (currentToken.getType() != TokenType.EOF) {
            statement();
        }
    }

    public String getOutput() {
        return output.toString();
    }
}
