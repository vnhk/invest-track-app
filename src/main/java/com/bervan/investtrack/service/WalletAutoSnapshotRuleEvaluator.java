package com.bervan.investtrack.service;

import com.bervan.investtrack.api.AutoSnapshotRulesRequest;
import com.bervan.investtrack.model.WalletSnapshot;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class WalletAutoSnapshotRuleEvaluator {
    private static final MathContext MATH_CONTEXT = MathContext.DECIMAL128;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Set<String> CURRENT_VARIABLES = Set.of("portfolioValue", "earnings", "deposit", "withdrawal");
    private static final Set<String> PREVIOUS_VARIABLES = Set.of("prevPortfolioValue", "prevEarnings", "prevDeposit", "prevWithdrawal");

    public Evaluation evaluate(AutoSnapshotRulesRequest rules, WalletSnapshot previous) {
        EvaluationContext context = new EvaluationContext(rules, previous);
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        for (String field : CURRENT_VARIABLES) {
            try {
                values.put(field, context.resolveCurrent(field).setScale(2, RoundingMode.HALF_UP));
            } catch (IllegalArgumentException e) {
                errors.put(field, e.getMessage());
            }
        }
        return new Evaluation(values, errors, rules.getNotes() == null ? "" : rules.getNotes());
    }

    private static final class EvaluationContext {
        private final AutoSnapshotRulesRequest rules;
        private final WalletSnapshot previous;
        private final Map<String, BigDecimal> resolved = new HashMap<>();
        private final Map<String, String> errors = new HashMap<>();
        private final Set<String> resolving = new HashSet<>();

        private EvaluationContext(AutoSnapshotRulesRequest rules, WalletSnapshot previous) {
            this.rules = rules == null ? new AutoSnapshotRulesRequest() : rules;
            this.previous = previous;
        }

        private BigDecimal resolve(String variable) {
            if (PREVIOUS_VARIABLES.contains(variable)) return resolvePrevious(variable);
            if (CURRENT_VARIABLES.contains(variable)) return resolveCurrent(variable);
            throw new IllegalArgumentException("Unknown variable ${" + variable + "}.");
        }

        private BigDecimal resolvePrevious(String variable) {
            if (previous == null) {
                throw new IllegalArgumentException("A previous wallet snapshot is required for ${" + variable + "}.");
            }
            return switch (variable) {
                case "prevPortfolioValue" -> valueOrZero(previous.getPortfolioValue());
                case "prevEarnings" -> valueOrZero(previous.getMonthlyEarnings());
                case "prevDeposit" -> valueOrZero(previous.getMonthlyDeposit());
                case "prevWithdrawal" -> valueOrZero(previous.getMonthlyWithdrawal());
                default -> throw new IllegalArgumentException("Unknown variable ${" + variable + "}.");
            };
        }

        private BigDecimal resolveCurrent(String variable) {
            if (resolved.containsKey(variable)) return resolved.get(variable);
            if (errors.containsKey(variable)) throw new IllegalArgumentException(errors.get(variable));
            if (!resolving.add(variable)) {
                throw new IllegalArgumentException("Circular dependency detected for ${" + variable + "}.");
            }
            try {
                String rule = ruleFor(variable);
                BigDecimal value;
                if (rule == null || rule.isBlank()) {
                    value = defaultValue(variable);
                } else {
                    value = new ArithmeticParser(rule, this::resolve).parse();
                }
                resolved.put(variable, value);
                return value;
            } catch (IllegalArgumentException e) {
                errors.put(variable, e.getMessage());
                throw e;
            } finally {
                resolving.remove(variable);
            }
        }

        private String ruleFor(String variable) {
            return switch (variable) {
                case "portfolioValue" -> rules.getPortfolioValue();
                case "earnings" -> rules.getEarnings();
                case "deposit" -> rules.getDeposit();
                case "withdrawal" -> rules.getWithdrawal();
                default -> null;
            };
        }

        private BigDecimal defaultValue(String variable) {
            return switch (variable) {
                case "portfolioValue" -> {
                    if (previous == null) {
                        throw new IllegalArgumentException("A previous wallet snapshot is required for the default Portfolio Value rule.");
                    }
                    yield valueOrZero(previous.getPortfolioValue())
                            .add(resolveCurrent("earnings"), MATH_CONTEXT)
                            .add(resolveCurrent("deposit"), MATH_CONTEXT)
                            .subtract(resolveCurrent("withdrawal"), MATH_CONTEXT);
                }
                case "earnings", "deposit", "withdrawal" -> ZERO;
                default -> throw new IllegalArgumentException("Unknown snapshot field " + variable + ".");
            };
        }
    }

    private static BigDecimal valueOrZero(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    public record Evaluation(Map<String, BigDecimal> values, Map<String, String> errors, String notes) {
        public boolean isValid() {
            return errors.isEmpty() && values.size() == CURRENT_VARIABLES.size();
        }
    }

    @FunctionalInterface
    private interface VariableResolver {
        BigDecimal resolve(String name);
    }

    private static final class ArithmeticParser {
        private final String input;
        private final VariableResolver resolver;
        private int index;

        private ArithmeticParser(String input, VariableResolver resolver) {
            this.input = input;
            this.resolver = resolver;
        }

        private BigDecimal parse() {
            BigDecimal result = expression();
            skipWhitespace();
            if (index != input.length()) fail("Unexpected character '" + input.charAt(index) + "'");
            return result;
        }

        private BigDecimal expression() {
            BigDecimal result = term();
            while (true) {
                skipWhitespace();
                if (take('+')) result = result.add(term(), MATH_CONTEXT);
                else if (take('-')) result = result.subtract(term(), MATH_CONTEXT);
                else return result;
            }
        }

        private BigDecimal term() {
            BigDecimal result = unary();
            while (true) {
                skipWhitespace();
                if (take('*')) result = result.multiply(unary(), MATH_CONTEXT);
                else if (take('/')) {
                    BigDecimal divisor = unary();
                    if (divisor.compareTo(ZERO) == 0) fail("Division by zero is not allowed.");
                    result = result.divide(divisor, MATH_CONTEXT);
                } else return result;
            }
        }

        private BigDecimal unary() {
            skipWhitespace();
            if (take('+')) return unary();
            if (take('-')) return unary().negate(MATH_CONTEXT);
            return factor();
        }

        private BigDecimal factor() {
            skipWhitespace();
            BigDecimal value;
            if (take('(')) {
                value = expression();
                skipWhitespace();
                if (!take(')')) fail("Missing closing parenthesis.");
            } else if (peek("${")) {
                value = variable();
            } else {
                value = number();
            }
            skipWhitespace();
            while (take('%')) value = value.divide(BigDecimal.valueOf(100), MATH_CONTEXT);
            return value;
        }

        private BigDecimal variable() {
            index += 2;
            int start = index;
            while (index < input.length() && input.charAt(index) != '}') index++;
            if (index == input.length()) fail("Variable reference is missing a closing brace.");
            String name = input.substring(start, index++);
            if (name.isBlank()) fail("Variable name cannot be blank.");
            return resolver.resolve(name);
        }

        private BigDecimal number() {
            skipWhitespace();
            int start = index;
            boolean hasDigit = false;
            while (index < input.length() && Character.isDigit(input.charAt(index))) {
                index++;
                hasDigit = true;
            }
            if (index < input.length() && input.charAt(index) == '.') {
                index++;
                while (index < input.length() && Character.isDigit(input.charAt(index))) {
                    index++;
                    hasDigit = true;
                }
            }
            if (!hasDigit) fail("Expected a number, variable, or parenthesized expression.");
            if (index < input.length() && (input.charAt(index) == 'e' || input.charAt(index) == 'E')) {
                int exponent = index++;
                if (index < input.length() && (input.charAt(index) == '+' || input.charAt(index) == '-')) index++;
                int exponentDigits = index;
                while (index < input.length() && Character.isDigit(input.charAt(index))) index++;
                if (exponentDigits == index) index = exponent;
            }
            try {
                return new BigDecimal(input.substring(start, index), MATH_CONTEXT);
            } catch (NumberFormatException e) {
                fail("Invalid number.");
                return ZERO;
            }
        }

        private boolean peek(String token) {
            return input.startsWith(token, index);
        }

        private boolean take(char expected) {
            if (index < input.length() && input.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (index < input.length() && Character.isWhitespace(input.charAt(index))) index++;
        }

        private void fail(String message) {
            throw new IllegalArgumentException(message + " At position " + index + ".");
        }
    }
}
