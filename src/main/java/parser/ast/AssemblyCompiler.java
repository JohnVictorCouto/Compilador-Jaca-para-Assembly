package parser.ast;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;
import parser.ast.compiler.AssemblyContext;
import parser.ast.expression.BinaryOpNode;
import parser.ast.expression.NumberNode;
import parser.ast.expression.UnaryMinusNode;
import parser.ast.expression.VariableNode;
import parser.ast.statement.AssignNode;
import parser.ast.statement.BlockNode;
import parser.ast.statement.IfNode;
import parser.ast.statement.PrintNode;
import parser.ast.statement.ReadNode;
import parser.ast.statement.WhileNode;
import parser.sym;

/** Compiles Jaca AST nodes to x86-64 NASM assembly for Linux. */
public final class AssemblyCompiler implements ASTVisitor<String> {
    private AssemblyContext context;

    public String compile(ASTNode root) {
        Objects.requireNonNull(root, "A raiz da AST nao pode ser nula.");
        context = new AssemblyContext();
        return context.assemble(root.accept(this));
    }

    @Override
    public String visit(BlockNode node) {
        StringBuilder code = new StringBuilder();
        for (ASTNode statement : node.statements) {
            if (statement != null) {
                code.append(statement.accept(this));
            }
        }
        return code.toString();
    }

    @Override
    public String visit(AssignNode node) {
        return node.expression.accept(this)
                + "\tmov [rel " + context.variable(node.id) + "], rax ; atribui " + node.id + "\n";
    }

    @Override
    public String visit(IfNode node) {
        String elseLabel = context.label();
        String endLabel = context.label();
        StringBuilder code = new StringBuilder(node.condition.accept(this));
        code.append("\ttest rax, rax\n");
        code.append("\tjz ").append(elseLabel).append('\n');
        code.append(node.thenBlock.accept(this));
        if (node.elseBlock != null) {
            code.append("\tjmp ").append(endLabel).append('\n');
        }
        code.append(elseLabel).append(":\n");
        if (node.elseBlock != null) {
            code.append(node.elseBlock.accept(this));
        }
        code.append(endLabel).append(":\n");
        return code.toString();
    }

    @Override
    public String visit(WhileNode node) {
        String startLabel = context.label();
        String endLabel = context.label();
        StringBuilder code = new StringBuilder(startLabel).append(":\n");
        code.append(node.condition.accept(this));
        code.append("\ttest rax, rax\n");
        code.append("\tjz ").append(endLabel).append('\n');
        code.append(node.block.accept(this));
        code.append("\tjmp ").append(startLabel).append('\n');
        code.append(endLabel).append(":\n");
        return code.toString();
    }

    @Override
    public String visit(PrintNode node) {
        context.requirePrintRoutine();
        return node.expr.accept(this)
                + "\tcall jaca_print_int\n";
    }

    @Override
    public String visit(ReadNode node) {
        String variable = context.variable(node.id);
        context.requireReadRoutine();
        context.requireInputErrorHandler();
        return "\tcall jaca_read_int\n"
                + "\tmov [rel " + variable + "], rax\n";
    }

    @Override
    public String visit(NumberNode node) {
        long value = truncateLiteral(node.literal);
        return "\tmov rax, " + value + " ; literal\n";
    }

    @Override
    public String visit(VariableNode node) {
        return "\tmov rax, [rel " + context.variable(node.name) + "] ; le " + node.name + "\n";
    }

    @Override
    public String visit(BinaryOpNode node) {
        if (node.op == sym.PLUS || node.op == sym.MINUS || node.op == sym.TIMES) {
            return translateArithmetic(node);
        }
        if (node.op == sym.DIV || node.op == sym.MOD) {
            return translateDivision(node);
        }
        if (node.op == sym.EQ || node.op == sym.NEQ || node.op == sym.GT || node.op == sym.LT
                || node.op == sym.GEQ || node.op == sym.LEQ) {
            return translateComparison(node);
        }
        throw new IllegalArgumentException("Operador Jaca desconhecido na AST: " + node.op);
    }

    @Override
    public String visit(UnaryMinusNode node) {
        if (node.expr instanceof NumberNode number
                && truncatedMagnitude(number.literal).equals(BigInteger.ONE.shiftLeft(63))) {
            return "\tmov rax, -9223372036854775808 ; minimo signed de 64 bits\n";
        }
        return node.expr.accept(this) + "\tneg rax\n";
    }

    private String translateArithmetic(BinaryOpNode node) {
        String leftOperand = context.temporary();
        StringBuilder code = new StringBuilder(node.left.accept(this));
        code.append("\tmov [rel ").append(leftOperand).append("], rax\n");
        code.append(node.right.accept(this));
        if (node.op == sym.PLUS) {
            code.append("\tadd rax, [rel ").append(leftOperand).append("]\n");
        } else if (node.op == sym.MINUS) {
            code.append("\tmov rcx, rax\n");
            code.append("\tmov rax, [rel ").append(leftOperand).append("]\n");
            code.append("\tsub rax, rcx\n");
        } else {
            code.append("\timul rax, [rel ").append(leftOperand).append("]\n");
        }
        return code.toString();
    }

    private String translateDivision(BinaryOpNode node) {
        context.requireDivisionErrorHandler();
        String divisor = context.temporary();
        String minimumValue = context.label();
        String normalDivision = context.label();
        String end = context.label();
        StringBuilder code = new StringBuilder(node.right.accept(this));
        code.append("\tmov [rel ").append(divisor).append("], rax\n");
        code.append("\ttest rax, rax\n");
        code.append("\tjz ").append(AssemblyContext.DIVISION_ERROR_LABEL).append('\n');
        code.append(node.left.accept(this));
        code.append("\tmov rcx, 0x8000000000000000\n");
        code.append("\tcmp rax, rcx\n");
        code.append("\tje ").append(minimumValue).append('\n');
        code.append(normalDivision).append(":\n");
        code.append("\tcqo\n");
        code.append("\tidiv qword [rel ").append(divisor).append("]\n");
        if (node.op == sym.MOD) {
            code.append("\tmov rax, rdx\n");
        }
        code.append("\tjmp ").append(end).append('\n');
        code.append(minimumValue).append(":\n");
        code.append("\tcmp qword [rel ").append(divisor).append("], -1\n");
        code.append("\tjne ").append(normalDivision).append('\n');
        if (node.op == sym.DIV) {
            code.append("\tmov rax, -9223372036854775808\n");
        } else {
            code.append("\txor eax, eax\n");
        }
        code.append(end).append(":\n");
        return code.toString();
    }

    private String translateComparison(BinaryOpNode node) {
        String right = context.temporary();
        String condition = switch (node.op) {
            case sym.EQ -> "e";
            case sym.NEQ -> "ne";
            case sym.GT -> "g";
            case sym.LT -> "l";
            case sym.GEQ -> "ge";
            case sym.LEQ -> "le";
            default -> throw new IllegalArgumentException("Comparacao Jaca desconhecida: " + node.op);
        };
        return node.left.accept(this)
                + "\tmov [rel " + right + "], rax\n"
                + node.right.accept(this)
                + "\tmov rcx, rax\n"
                + "\tmov rax, [rel " + right + "]\n"
                + "\tcmp rax, rcx\n"
                + "\tset" + condition + " al\n"
                + "\tmovzx rax, al\n";
    }

    private long truncateLiteral(String literal) {
        BigInteger truncated = truncatedMagnitude(literal);
        try {
            return truncated.longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Literal " + literal
                    + " fora do intervalo signed de 64 bits ou nao finito.", exception);
        }
    }

    private BigInteger truncatedMagnitude(String literal) {
        try {
            BigDecimal value = new BigDecimal(literal);
            if (!Double.isFinite(Double.parseDouble(literal))) {
                throw new NumberFormatException("Literal nao finito.");
            }
            return value.setScale(0, RoundingMode.DOWN).toBigIntegerExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException("Literal " + literal
                    + " fora do intervalo signed de 64 bits ou nao finito.", exception);
        }
    }
}
